require("dotenv").config();
const http = require("http");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const zlib = require("zlib");
const express = require("express");
const cors = require("cors");
const { Server } = require("socket.io");

const app = express();
app.set("trust proxy", 1);
app.use((_req, res, next) => {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");
  next();
});
const allowedCorsOrigin = process.env.CORS_ORIGIN ? process.env.CORS_ORIGIN.split(",").map((s) => s.trim()) : "*";
app.use(cors({ origin: allowedCorsOrigin }));
app.use(express.json({ limit: "2mb" }));

// Security headers + Server-Timing + Gzip compression for JSON responses
app.use((req, res, next) => {
  const startedAt = process.hrtime.bigint();
  res.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");

  const origJson = res.json.bind(res);
  res.json = (body) => {
    const durationMs = Number(process.hrtime.bigint() - startedAt) / 1e6;
    res.setHeader("Server-Timing", `app;dur=${durationMs.toFixed(2)}`);
    const raw = JSON.stringify(body);
    const acceptEnc = String(req.headers["accept-encoding"] || "");
    if (acceptEnc.includes("br") && raw.length > 512 && typeof zlib.brotliCompressSync === "function") {
      res.setHeader("Content-Type", "application/json; charset=utf-8");
      res.setHeader("Content-Encoding", "br");
      res.setHeader("Vary", "Accept-Encoding");
      return res.send(zlib.brotliCompressSync(raw));
    }
    if (acceptEnc.includes("gzip") && raw.length > 512) {
      res.setHeader("Content-Type", "application/json; charset=utf-8");
      res.setHeader("Content-Encoding", "gzip");
      res.setHeader("Vary", "Accept-Encoding");
      return res.send(zlib.gzipSync(raw));
    }
    return origJson(body);
  };
  next();
});

// Lightweight sliding-window Rate Limiter for REST endpoints (60 req/min per IP)
const restRateMap = new Map();
app.use((req, res, next) => {
  if (req.path === "/health") return next();
  const ip = req.ip || req.socket.remoteAddress || "unknown";
  const now = Date.now();
  const entry = restRateMap.get(ip) || { count: 0, resetAt: now + 60_000 };
  if (now > entry.resetAt) {
    entry.count = 0;
    entry.resetAt = now + 60_000;
  }
  entry.count += 1;
  restRateMap.set(ip, entry);
  if (entry.count > 60) {
    return res.status(429).json({ ok: false, error: "Too many requests" });
  }
  next();
});
setInterval(() => {
  const now = Date.now();
  for (const [ip, entry] of restRateMap.entries()) {
    if (now > entry.resetAt) restRateMap.delete(ip);
  }
}, 120_000).unref();

const ENFORCE_JWT = Boolean(process.env.JWT_SECRET);
const ZERO_LOG_MODE = process.env.ZERO_LOG_MODE !== "false";
const JWT_SECRET = process.env.JWT_SECRET || crypto.randomBytes(32).toString("hex");
const DATA_DIR = path.join(__dirname, "data");
const STORE_PATH = path.join(DATA_DIR, "store.json");
const blindDeadDropQueue = new Map(); // recipientId -> Array<{ id, sealedEnvelope, timestamp }> (RAM-only Pop-and-Delete)
const opaqueQrTokens = new Map(); // token -> { userId, createdAt } (Zero-PII QR tokens)
const userToQrToken = new Map(); // userId -> token
// Blind Dual-Bridge DTN: RAM-only map of online mules' recently seen nearby 8-byte recipient hashes
const userNearbyHashes = new Map(); // muleUserId -> { hashes: Set<string>, updatedAt: number }
const downlinkDispatched = new Set(); // `${envelopeId}:${muleUserId}`
const proximityAuthFails = new Map(); // ip -> { count, lockedUntil }
const PROXIMITY_MASTER_HASH = (process.env.PROXIMITY_GRAPH_PASS_HASH || "").trim().toLowerCase();

function computeMeshRecipientHash(phoneOrId) {
  const clean = String(phoneOrId || "").trim().toLowerCase();
  if (!clean || clean === "broadcast") return "BROADCAST";
  const digits = clean.replace(/\D/g, "");
  const isPhone = digits.length >= 7 && /^[0-9+\-\s()]+$/.test(clean);
  const canonical = isPhone ? (digits.length > 9 ? digits.slice(-9) : digits) : clean;
  return crypto.createHash("sha256").update(`WASL_MESH_TO:${canonical}`).digest("hex").slice(0, 16);
}

function dispatchDownlinkToNearbyMules(resolvedTarget, envelope) {
  const targetHash = computeMeshRecipientHash(resolvedTarget);
  if (!targetHash || targetHash === "BROADCAST") return 0;
  const now = Date.now();
  let sent = 0;
  for (const [muleUserId, info] of userNearbyHashes.entries()) {
    if (sent >= 2) break;
    if (muleUserId === resolvedTarget) continue;
    if (now - info.updatedAt > 3600000) continue;
    if (!info.hashes.has(targetHash)) continue;
    const mule = connectedUsers.get(muleUserId);
    if (!mule) continue;
    const key = `${envelope.id}:${muleUserId}`;
    if (downlinkDispatched.has(key)) continue;
    downlinkDispatched.add(key);
    if (downlinkDispatched.size > 5000) downlinkDispatched.clear();
    io.to(mule.socketId).emit("mesh-downlink-envelope", {
      id: envelope.id,
      recipientHash: targetHash,
      toUserId: resolvedTarget,
      sealedEnvelope: envelope.sealedEnvelope,
      timestamp: envelope.timestamp,
    });
    sent++;
  }
  return sent;
}

if (ZERO_LOG_MODE) {
  try {
    if (fs.existsSync(STORE_PATH)) fs.unlinkSync(STORE_PATH);
  } catch (_) {}
}

// Lightweight zero-dependency HS256 JWT helpers
function base64UrlEncode(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

function signJwt(payload, expiresInSeconds = 86400 * 7) {
  const header = base64UrlEncode(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const body = base64UrlEncode(
    JSON.stringify({ ...payload, iat: Math.floor(Date.now() / 1000), exp: Math.floor(Date.now() / 1000) + expiresInSeconds })
  );
  const sig = crypto
    .createHmac("sha256", JWT_SECRET)
    .update(`${header}.${body}`)
    .digest("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
  return `${header}.${body}.${sig}`;
}

function verifyJwt(token) {
  if (!token || typeof token !== "string") return { valid: false };
  const parts = token.split(".");
  if (parts.length !== 3) return { valid: false };
  const [header, body, sig] = parts;
  const expected = crypto
    .createHmac("sha256", JWT_SECRET)
    .update(`${header}.${body}`)
    .digest("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
  const sigBuf = Buffer.from(sig, "utf8");
  const expBuf = Buffer.from(expected, "utf8");
  if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
    return { valid: false };
  }
  try {
    const payload = JSON.parse(Buffer.from(body, "base64").toString("utf8"));
    if (payload.exp && payload.exp < Math.floor(Date.now() / 1000)) {
      return { valid: false };
    }
    return { valid: true, payload };
  } catch {
    return { valid: false };
  }
}

function generateCoturnCredentials(userId = "guest") {
  const ttl = Number(process.env.TURN_TTL_SECONDS || 3600);
  const unixExpiry = Math.floor(Date.now() / 1000) + ttl;
  const username = `${unixExpiry}:${userId}`;
  const credential = crypto
    .createHmac("sha1", process.env.TURN_SECRET)
    .update(username)
    .digest("base64");
  return { username, credential, ttl };
}

// Persistent JSON store for FCM tokens and server-side call logs
function loadStore() {
  try {
    if (fs.existsSync(STORE_PATH)) {
      return JSON.parse(fs.readFileSync(STORE_PATH, "utf8"));
    }
  } catch (e) {
    console.warn("[Store] Could not load store.json:", e.message);
  }
  return { fcmTokens: {}, callLogs: [], userProfiles: {}, publicKeys: {}, blockedUsers: {}, rooms: {} };
}

let saveTimer = null;
let isSaving = false;
let pendingSave = false;

function saveStore() {
  if (ZERO_LOG_MODE) return; // Zero-Log RAM-Only Blind Relay: never write user metadata to disk
  if (saveTimer) return;
  saveTimer = setTimeout(flushStoreAsync, 1500);
}

async function flushStoreAsync() {
  saveTimer = null;
  if (isSaving) {
    pendingSave = true;
    return;
  }
  isSaving = true;
  try {
    await fs.promises.mkdir(DATA_DIR, { recursive: true });
    // Zero-Retention E2EE Relay: NEVER persist direct chat messages to disk!
    const payload = {
      fcmTokens: Object.fromEntries(fcmTokens.entries()),
      callLogs: callLogs.slice(0, 200),
      userProfiles: Object.fromEntries(userProfiles.entries()),
      publicKeys: Object.fromEntries(publicKeys.entries()),
      recoveryKeyHashes: Object.fromEntries(recoveryKeyHashes.entries()),
      blockedUsers: Object.fromEntries(
        Array.from(blockedUsers.entries()).map(([k, set]) => [k, Array.from(set)])
      ),
      rooms: Object.fromEntries(rooms.entries()),
    };
    const tmpPath = `${STORE_PATH}.tmp`;
    await fs.promises.writeFile(tmpPath, JSON.stringify(payload));
    await fs.promises.rename(tmpPath, STORE_PATH);
  } catch (e) {
    console.warn("[Store] Could not persist store.json:", e.message);
  } finally {
    isSaving = false;
    if (pendingSave) {
      pendingSave = false;
      saveStore();
    }
  }
}

// Optional Firebase Admin initialization for terminated-state wake-up notifications
let firebaseAdmin = null;
try {
  let serviceAccount = null;
  if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON);
  } else if (
    process.env.FIREBASE_SERVICE_ACCOUNT_PATH &&
    fs.existsSync(process.env.FIREBASE_SERVICE_ACCOUNT_PATH)
  ) {
    serviceAccount = JSON.parse(fs.readFileSync(process.env.FIREBASE_SERVICE_ACCOUNT_PATH, "utf8"));
  }
  if (serviceAccount) {
    const admin = require("firebase-admin");
    admin.initializeApp({
      credential: admin.credential.cert(serviceAccount),
    });
    firebaseAdmin = admin;
    console.log("[FCM] Firebase Admin initialized for terminated-state wake-ups.");
  } else {
    console.log("[FCM] Running without Firebase Admin (set FIREBASE_SERVICE_ACCOUNT_PATH or FIREBASE_SERVICE_ACCOUNT_JSON to enable terminated-state push).");
  }
} catch (err) {
  console.error("[FCM] Failed to initialize Firebase Admin:", err.message);
}

const persisted = loadStore();
const connectedUsers = new Map(); // phone -> { socketId, name, inCall }
const fcmTokens = new Map(Object.entries(persisted.fcmTokens || {}));
const activeCalls = new Map(); // callId -> { callerId, calleeId, callType, startedAt, connectedAt }
const callLogs = Array.isArray(persisted.callLogs) ? persisted.callLogs : [];
// Ephemeral RAM-only relay queue (auto-purged on delivery or after 24h; NEVER written to disk)
const offlineMessages = new Map(); // phone -> [encrypted envelopes]
const activeStories = new Map(); // phone -> [{ id, userId, userName, caption, imageBase64, createdAt, expiresAt }]
const roomSlowModeLastPost = new Map(); // `${roomId}:${userId}` -> timestampMs
const userProfiles = new Map(Object.entries(persisted.userProfiles || {})); // phone -> { name, lastSeen }
const publicKeys = new Map(Object.entries(persisted.publicKeys || {})); // phone -> ecdhPublicKeyBase64
const recoveryKeyHashes = new Map(Object.entries(persisted.recoveryKeyHashes || {})); // phone -> sha256(recoveryKey)
const pendingAuthChallenges = new Map(); // socketId -> { nonce, expiresAt }
const pendingDeviceApprovals = new Map(); // requestId -> { userId, newSocketId, newPublicKey, newName, newFcmToken, newRecoveryHash, expiresAt }
const authFailedAttempts = new Map(); // `${ip}:${userId}` -> { count, lockedUntil }
const userFavorites = new Map(); // phone -> Set<favoritePhone>

function verifyEcdsaChallenge(spkiBase64, nonce, signatureBase64) {
  try {
    const keyDer = Buffer.from(String(spkiBase64), "base64");
    const sigBuf = Buffer.from(String(signatureBase64), "base64");
    const pubKeyObj = crypto.createPublicKey({ key: keyDer, format: "der", type: "spki" });
    return crypto.verify("sha256", Buffer.from(String(nonce), "utf8"), pubKeyObj, sigBuf);
  } catch {
    return false;
  }
}

function timingSafeHexEqual(a, b) {
  if (!a || !b) return false;
  const ba = Buffer.from(String(a), "utf8");
  const bb = Buffer.from(String(b), "utf8");
  return ba.length === bb.length && crypto.timingSafeEqual(ba, bb);
}
const blockedUsers = new Map(
  Object.entries(persisted.blockedUsers || {}).map(([k, arr]) => [k, new Set(Array.isArray(arr) ? arr : [])])
);
const rooms = new Map(Object.entries(persisted.rooms || {})); // roomId -> { id, name, description, isChannel, ownerPhone, admins, members, messages }
const groupCalls = new Map(); // roomId -> Map<userId, { socketId, name, isMuted, isCameraOn, callType }>
const userContactWatchers = new Map(); // userId -> Set<rawPhone>
const userContactCoreWatchers = new Map(); // userId -> Set<coreKey> (prefix-agnostic matching)
const userContactHashWatchers = new Map(); // userId -> Set<sha256(coreKey)> (zero-knowledge discovery)
const coreKeyToPhones = new Map(); // coreKey (last 9 digits) -> Set<registeredPhone>
const coreHashToPhones = new Map(); // sha256(coreKey) -> Set<registeredPhone>
const usernameToPhone = new Map(); // lower(username) -> registeredPhone

function sha256Hex(str) {
  return crypto.createHash("sha256").update(String(str)).digest("hex");
}

function toAsciiDigits(raw) {
  return String(raw || "")
    .replace(/[\u0660-\u0669]/g, (d) => String(d.charCodeAt(0) - 0x0660))
    .replace(/[\u06F0-\u06F9]/g, (d) => String(d.charCodeAt(0) - 0x06F0))
    .replace(/\D/g, "");
}

// Prefix-agnostic core key: strips country codes (+970/+972/00...) & leading zeros, compares last 9 digits
function phoneCoreKey(raw) {
  let digits = toAsciiDigits(raw);
  if (digits.startsWith("00")) digits = digits.slice(2);
  digits = digits.replace(/^0+/, "");
  if (digits.length > 9) return digits.slice(-9);
  return digits;
}

function indexRegisteredPhone(phone) {
  const core = phoneCoreKey(phone);
  if (core.length < 7) return;
  const set = coreKeyToPhones.get(core) || new Set();
  set.add(phone);
  coreKeyToPhones.set(core, set);
  const h = sha256Hex(core);
  const hSet = coreHashToPhones.get(h) || new Set();
  hSet.add(phone);
  coreHashToPhones.set(h, hSet);
}

for (const [phone, prof] of userProfiles.entries()) {
  indexRegisteredPhone(phone);
  if (prof && prof.username) {
    usernameToPhone.set(String(prof.username).toLowerCase(), phone);
  }
}

function resolveRegisteredPhone(rawPhone) {
  const clean = String(rawPhone || "").trim();
  if (!clean) return null;
  if (connectedUsers.has(clean) || userProfiles.has(clean)) return clean;
  const core = phoneCoreKey(clean);
  if (core.length < 7) return null;
  const candidates = coreKeyToPhones.get(core);
  if (!candidates || candidates.size === 0) return null;
  for (const candidate of candidates) {
    if (connectedUsers.has(candidate)) return candidate;
  }
  return candidates.values().next().value || null;
}

function canViewerSeeSetting(ownerPhone, viewerPhone, visibility) {
  if (ownerPhone === viewerPhone) return true;
  if (visibility === "nobody") return false;
  if (visibility === "contacts") {
    const ownerContacts = userContactWatchers.get(ownerPhone);
    if (ownerContacts && ownerContacts.has(viewerPhone)) return true;
    const ownerCores = userContactCoreWatchers.get(ownerPhone);
    const viewerCore = phoneCoreKey(viewerPhone);
    return Boolean(ownerCores && viewerCore.length >= 7 && ownerCores.has(viewerCore));
  }
  return true; // "everyone"
}

function buildContactPresence(phone, fallbackName, viewerPhone = null) {
  const onlineInfo = connectedUsers.get(phone);
  const profile = userProfiles.get(phone);
  if (!onlineInfo && !profile) return null; // Not registered on Wasl!

  const photoVis = profile?.photoVisibility || "everyone";
  const lastSeenVis = profile?.lastSeenVisibility || "everyone";
  const viewerProfile = viewerPhone ? userProfiles.get(viewerPhone) : null;
  const viewerHidesLastSeen = viewerProfile?.lastSeenVisibility === "nobody";
  const showPhoto = viewerPhone ? canViewerSeeSetting(phone, viewerPhone, photoVis) : photoVis === "everyone";
  const showLastSeen = viewerPhone ? canViewerSeeSetting(phone, viewerPhone, lastSeenVis) : lastSeenVis === "everyone";

  // Reciprocal Last Seen: if viewer hides their own last seen, they only see approximate (-1)
  const isActivelyOnline = Boolean(onlineInfo && !onlineInfo.isBackgrounded);
  const resolvedLastSeen = !showLastSeen
    ? -1
    : viewerHidesLastSeen && !isActivelyOnline
      ? -1
      : (isActivelyOnline ? Date.now() : (profile?.lastSeen || 0));

  return {
    userId: phone,
    name: fallbackName || onlineInfo?.name || profile?.name || phone,
    username: profile?.username || "",
    bio: profile?.bio || "",
    avatarBase64: showPhoto ? (profile?.activePhoto || null) : null,
    isOnline: showLastSeen && !viewerHidesLastSeen ? isActivelyOnline : false,
    inCall: Boolean(onlineInfo?.inCall),
    lastSeen: resolvedLastSeen,
    publicKey: publicKeys.get(phone) || null,
  };
}

function sendScopedContactsTo(userId, targetSocket) {
  const watched = userContactWatchers.get(userId);
  const watchedHashes = userContactHashWatchers.get(userId);
  if ((!watched || watched.size === 0) && (!watchedHashes || watchedHashes.size === 0)) {
    targetSocket.emit("contacts-presence", []);
    return;
  }
  const myCore = phoneCoreKey(userId);
  const seen = new Set();
  const matched = [];
  if (watched) {
    for (const rawPhone of watched) {
      const resolved = resolveRegisteredPhone(rawPhone);
      if (!resolved || resolved === userId || seen.has(resolved)) continue;
      if (myCore.length >= 7 && phoneCoreKey(resolved) === myCore) continue;
      seen.add(resolved);
      const item = buildContactPresence(resolved, null, userId);
      if (item) matched.push(item);
    }
  }
  if (watchedHashes) {
    for (const h of watchedHashes) {
      const candidates = coreHashToPhones.get(h);
      if (!candidates) continue;
      for (const resolved of candidates) {
        if (!resolved || resolved === userId || seen.has(resolved)) continue;
        if (myCore.length >= 7 && phoneCoreKey(resolved) === myCore) continue;
        seen.add(resolved);
        const item = buildContactPresence(resolved, null, userId);
        if (item) matched.push(item);
      }
    }
  }
  targetSocket.emit("contacts-presence", matched);
}

// Privacy-first presence broadcast: notifies ONLY users who have `changedUserId` in their contacts (exact, core, or SHA-256 hash)!
function notifyWatchersOfPresence(changedUserId, isBrandNewJoin = false) {
  const changedCore = phoneCoreKey(changedUserId);
  const changedHash = changedCore.length >= 7 ? sha256Hex(changedCore) : "";
  for (const [watcherId, watcherInfo] of connectedUsers.entries()) {
    if (watcherId === changedUserId) continue;
    const watched = userContactWatchers.get(watcherId);
    const watchedCores = userContactCoreWatchers.get(watcherId);
    const watchedHashes = userContactHashWatchers.get(watcherId);
    const matchesExact = Boolean(watched && watched.has(changedUserId));
    const matchesCore = Boolean(watchedCores && changedCore.length >= 7 && watchedCores.has(changedCore));
    const matchesHash = Boolean(watchedHashes && changedHash && watchedHashes.has(changedHash));
    if (matchesExact || matchesCore || matchesHash) {
      const presence = buildContactPresence(changedUserId, null, watcherId);
      if (presence) {
        io.to(watcherInfo.socketId).emit("presence-update", presence);
        if (isBrandNewJoin) {
          io.to(watcherInfo.socketId).emit("contact-joined", presence);
        }
      }
    }
  }
}

function emitUserRooms(userId, targetSocket) {
  const userRooms = Array.from(rooms.values())
    .filter((r) => r.members.includes(userId) || r.isChannel)
    .map((r) => ({
      id: r.id,
      name: r.name,
      description: r.description || "",
      isChannel: Boolean(r.isChannel),
      ownerPhone: r.ownerPhone,
      admins: Array.isArray(r.admins) ? r.admins : [r.ownerPhone],
      members: Array.isArray(r.members) ? r.members : [],
      mutedMembers: Array.isArray(r.mutedMembers) ? r.mutedMembers : [],
      pendingRequests: Array.isArray(r.pendingRequests) ? r.pendingRequests : [],
      memberCount: r.members.length,
      slowModeSeconds: Number(r.slowModeSeconds || 0),
      protectContent: Boolean(r.protectContent),
      allowMemberMedia: r.allowMemberMedia !== false,
      allowMemberPolls: r.allowMemberPolls !== false,
      signChannelMessages: r.signChannelMessages !== false,
      requireJoinApproval: Boolean(r.requireJoinApproval),
      pinnedMessageId: r.pinnedMessageId || null,
      recentActions: Array.isArray(r.recentActions) ? r.recentActions.slice(0, 25) : [],
      inviteCode: r.inviteCode || r.id.slice(-6).toUpperCase(),
      topics: Array.isArray(r.topics) ? r.topics : ["عام"],
      messages: (r.messages || []).slice(-60),
    }));
  if (targetSocket) {
    targetSocket.emit("rooms-list", userRooms);
  }
}

function logRoomAction(room, actor, actionText) {
  if (!Array.isArray(room.recentActions)) room.recentActions = [];
  const actorName = connectedUsers.get(actor)?.name || userProfiles.get(actor)?.name || actor;
  room.recentActions.unshift(`${actorName}: ${actionText}`);
  if (room.recentActions.length > 30) room.recentActions.length = 30;
}

function isRoomAdmin(room, userId) {
  const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
  return room.ownerPhone === userId || admins.includes(userId);
}

function getVisibleStoriesFor(viewerPhone) {
  const now = Date.now();
  const watched = userContactWatchers.get(viewerPhone);
  const watchedCores = userContactCoreWatchers.get(viewerPhone);
  const viewerCore = phoneCoreKey(viewerPhone);
  const result = [];
  for (const [ownerPhone, list] of activeStories.entries()) {
    const fresh = list.filter((s) => s.expiresAt > now);
    if (fresh.length === 0) {
      activeStories.delete(ownerPhone);
      continue;
    }
    activeStories.set(ownerPhone, fresh);
    const ownerCore = phoneCoreKey(ownerPhone);
    const isSelf = ownerPhone === viewerPhone;
    const isContact = Boolean(
      (watched && watched.has(ownerPhone)) ||
      (watchedCores && ownerCore.length >= 7 && watchedCores.has(ownerCore))
    );
    const ownerFavs = userFavorites.get(ownerPhone);
    const isFavoriteOfOwner = Boolean(
      ownerFavs && (ownerFavs.has(viewerPhone) || (viewerCore.length >= 7 && Array.from(ownerFavs).some((f) => phoneCoreKey(f) === viewerCore)))
    );
    for (const st of fresh) {
      if (isSelf) {
        result.push(st);
      } else if (st.privacy === "favorites") {
        if (isFavoriteOfOwner) result.push(st);
      } else {
        if (isContact) result.push(st);
      }
    }
  }
  return result.sort((a, b) => b.createdAt - a.createdAt);
}

function broadcastRoomUpdate(room) {
  for (const [uid, info] of connectedUsers.entries()) {
    if (room.isChannel || room.members.includes(uid)) {
      const s = io.sockets.sockets.get(info.socketId);
      if (s) emitUserRooms(uid, s);
    }
  }
}

function isBlockedBy(targetId, senderId) {
  const set = blockedUsers.get(targetId);
  return Boolean(set && set.has(senderId));
}

function logCall(entry) {
  if (ZERO_LOG_MODE) return; // Zero-Log Blind Relay: never retain call metadata
  callLogs.unshift({ ...entry, loggedAt: Date.now() });
  if (callLogs.length > 200) callLogs.length = 200;
  saveStore();
}

app.get("/", (_req, res) => {
  res.json({
    service: "Wasl Blind Signaling Relay",
    status: "ok",
    blindRelay: true,
    zeroLogMode: ZERO_LOG_MODE,
    sealedSenderSupported: true,
    healthEndpoint: "/health",
  });
});

app.get("/health", (_req, res) => {
  res.json({
    status: "ok",
    onlineUsers: connectedUsers.size,
    activeCalls: activeCalls.size,
    fcmEnabled: Boolean(firebaseAdmin),
    turnEnabled: Boolean(process.env.TURN_URL),
    jwtRequired: ENFORCE_JWT,
    zeroLogMode: ZERO_LOG_MODE,
    blindRelay: true,
    sealedSenderSupported: true,
  });
});

const pendingHttpAuthChallenges = new Map(); // userId -> { nonce, expiresAt }
const mediaRateBuckets = new Map(); // ip -> { count, resetAt }

function mediaRateLimiter(req, res, next) {
  const ip = req.ip || req.socket?.remoteAddress || "unknown";
  const now = Date.now();
  let bucket = mediaRateBuckets.get(ip);
  if (!bucket || now > bucket.resetAt) {
    bucket = { count: 0, resetAt: now + 60_000 };
    mediaRateBuckets.set(ip, bucket);
  }
  bucket.count++;
  if (bucket.count > 60) {
    return res.status(429).json({ ok: false, error: "Too many media requests — slow down" });
  }
  next();
}

app.post("/api/auth/challenge", (req, res) => {
  const { userId } = req.body || {};
  if (!userId) return res.status(400).json({ error: "userId is required" });
  const nonce = crypto.randomBytes(24).toString("base64");
  pendingHttpAuthChallenges.set(String(userId), { nonce, expiresAt: Date.now() + 60_000 });
  res.json({ ok: true, nonce });
});

app.post("/api/auth/token", (req, res) => {
  const { userId, name, publicKey, challengeSignature } = req.body || {};
  if (!userId) return res.status(400).json({ error: "userId is required" });
  if (!JWT_SECRET) {
    return res.json({ token: null, authRequired: false });
  }
  const existingPubKey = publicKeys.get(String(userId));
  if (existingPubKey) {
    const ch = pendingHttpAuthChallenges.get(String(userId));
    if (!ch || Date.now() > ch.expiresAt || !challengeSignature || !verifyEcdsaChallenge(existingPubKey, ch.nonce, challengeSignature)) {
      return res.status(401).json({ ok: false, error: "Valid ECDSA challengeSignature is required" });
    }
    pendingHttpAuthChallenges.delete(String(userId));
  } else if (publicKey) {
    publicKeys.set(String(userId), String(publicKey));
  }
  const token = signJwt({ userId, name: name || userId });
  res.json({ token, authRequired: true });
});

// Express JWT middleware (enforced automatically when JWT_SECRET is set)
function requireJwtRest(req, res, next) {
  if (!JWT_SECRET) return next();
  const authHeader = String(req.headers.authorization || "");
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
  const check = verifyJwt(token);
  if (!check.valid) {
    return res.status(401).json({ ok: false, error: "Unauthorized" });
  }
  req.jwtPayload = check.payload;
  next();
}

app.get("/api/keys/:phone", requireJwtRest, (req, res) => {
  const rawPhone = decodeURIComponent(req.params.phone || "");
  const resolved = resolveRegisteredPhone(rawPhone) || rawPhone;
  const pubKey = publicKeys.get(resolved) || publicKeys.get(rawPhone) || null;
  if (!pubKey) return res.status(404).json({ ok: false, publicKey: null });
  res.json({ ok: true, phone: resolved, publicKey: pubKey });
});

app.get("/ice-servers", requireJwtRest, (req, res) => {
  const userId = req.query.userId || "guest";
  const iceServers = [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "stun:stun1.l.google.com:19302" },
  ];
  if (process.env.TURN_URL) {
    const turnUrls = process.env.TURN_URL.split(",")
      .map((u) => u.trim())
      .filter(Boolean);
    const creds = process.env.TURN_SECRET
      ? generateCoturnCredentials(String(userId))
      : {
          username: process.env.TURN_USERNAME || "",
          credential: process.env.TURN_PASSWORD || "",
        };

    for (const url of turnUrls) {
      iceServers.push({
        urls: url,
        username: creds.username,
        credential: creds.credential,
      });
    }
  }
  res.json({
    iceServers,
    turnEnabled: Boolean(process.env.TURN_URL),
    fcmEnabled: Boolean(firebaseAdmin),
  });
});

// Allows rejecting an incoming call from an Android notification even in terminated state
app.post("/api/calls/reject", requireJwtRest, (req, res) => {
  const { callId, callerId, calleeId, reason } = req.body || {};
  if (req.jwtPayload?.userId) {
    const authed = String(req.jwtPayload.userId);
    if (authed !== String(callerId || "") && authed !== String(calleeId || "")) {
      return res.status(403).json({ ok: false, error: "Forbidden: not a call participant" });
    }
  }
  if (callId) {
    const call = activeCalls.get(callId);
    // Verify caller/callee match the active call to prevent unauthorized call termination
    if (call && call.callerId === callerId && (!calleeId || call.calleeId === calleeId)) {
      logCall({ ...call, callId, status: reason || "declined", durationSec: 0 });
      activeCalls.delete(callId);
      const caller = callerId ? connectedUsers.get(callerId) : null;
      if (caller) {
        caller.inCall = false;
        io.to(caller.socketId).emit("call-rejected", {
          callId,
          calleeId: calleeId || "",
          reason: reason || "declined",
        });
        broadcastOnlineUsers();
      }
    }
  }
  res.json({ ok: true });
});

app.post("/api/fcm/test", requireJwtRest, async (req, res) => {
  const { userId, callerName = "اختبار النظام", callType = "audio" } = req.body || {};
  if (!firebaseAdmin) {
    return res.status(400).json({ ok: false, error: "Firebase Admin is not configured." });
  }
  if (!userId || !fcmTokens.has(userId)) {
    return res.status(404).json({ ok: false, error: "No FCM token registered for this userId." });
  }
  const sent = await sendIncomingCallPush(userId, {
    callId: `test-${Date.now()}`,
    callerId: "system_test",
    callerName,
    callType,
  });
  res.json({ ok: sent });
});

// Ephemeral 24h Encrypted Media Blob Relay (Zero-Knowledge: server only holds AES-256-GCM ciphertext up to 25MB)
const encryptedMediaBlobs = new Map(); // mediaId -> { buffer: Buffer, expiresAt: number }
const MAX_MEDIA_BYTES = 25 * 1024 * 1024;
setInterval(() => {
  const now = Date.now();
  for (const [id, entry] of encryptedMediaBlobs.entries()) {
    if (now > entry.expiresAt) encryptedMediaBlobs.delete(id);
  }
  for (const [uid, sess] of resumableMediaUploads.entries()) {
    if (now > sess.expiresAt) resumableMediaUploads.delete(uid);
  }
}, 15 * 60_000).unref();

const resumableMediaUploads = new Map(); // uploadId -> { chunks: Buffer[], offset: number, totalBytes: number, expiresAt: number }

app.post("/api/media/resumable/init", mediaRateLimiter, requireJwtRest, express.json(), (req, res) => {
  const totalBytes = Number(req.body?.totalBytes || 0);
  if (totalBytes <= 0 || totalBytes > MAX_MEDIA_BYTES) {
    return res.status(400).json({ ok: false, error: "Invalid totalBytes (max 25MB)" });
  }
  const uploadId = `up_${Date.now()}_${crypto.randomBytes(6).toString("hex")}`;
  // Cap total in-RAM resumable upload buffers to 100MB to protect server memory
  let resumableMem = 0;
  for (const [k, s] of resumableMediaUploads.entries()) {
    resumableMem += s.offset;
    if (resumableMem > 100 * 1024 * 1024) resumableMediaUploads.delete(k);
  }
  resumableMediaUploads.set(uploadId, {
    chunks: [],
    offset: 0,
    totalBytes,
    expiresAt: Date.now() + 2 * 60 * 60 * 1000,
  });
  res.json({ ok: true, uploadId, offset: 0 });
});

app.get("/api/media/resumable/:uploadId/status", mediaRateLimiter, requireJwtRest, (req, res) => {
  const sess = resumableMediaUploads.get(req.params.uploadId);
  if (!sess || Date.now() > sess.expiresAt) {
    return res.status(404).json({ ok: false, exists: false, offset: 0 });
  }
  res.json({ ok: true, exists: true, offset: sess.offset, totalBytes: sess.totalBytes });
});

app.patch("/api/media/resumable/:uploadId", mediaRateLimiter, requireJwtRest, (req, res) => {
  const sess = resumableMediaUploads.get(req.params.uploadId);
  if (!sess || Date.now() > sess.expiresAt) {
    return res.status(404).json({ ok: false, error: "Upload session expired" });
  }
  const clientOffset = Number(req.headers["x-upload-offset"] || 0);
  if (clientOffset !== sess.offset) {
    return res.status(409).json({ ok: false, error: "Offset mismatch", offset: sess.offset });
  }
  const partChunks = [];
  let partLen = 0;
  let aborted = false;
  req.on("data", (chunk) => {
    partLen += chunk.length;
    if (sess.offset + partLen > MAX_MEDIA_BYTES) {
      aborted = true;
      res.status(413).json({ ok: false, error: "File too large (max 25MB)" });
      req.destroy();
      return;
    }
    partChunks.push(chunk);
  });
  req.on("end", () => {
    if (aborted) return;
    const partBuf = Buffer.concat(partChunks);
    if (partBuf.length > 0) {
      sess.chunks.push(partBuf);
      sess.offset += partBuf.length;
      sess.expiresAt = Date.now() + 2 * 60 * 60 * 1000;
    }
    res.json({ ok: true, uploadId: req.params.uploadId, offset: sess.offset });
  });
});

app.post("/api/media/resumable/:uploadId/complete", mediaRateLimiter, requireJwtRest, (req, res) => {
  const sess = resumableMediaUploads.get(req.params.uploadId);
  if (!sess) return res.status(404).json({ ok: false, error: "Upload session not found" });
  const buffer = Buffer.concat(sess.chunks);
  resumableMediaUploads.delete(req.params.uploadId);
  if (buffer.length === 0) return res.status(400).json({ ok: false, error: "Empty upload" });
  const mediaId = `m_${Date.now()}_${crypto.randomBytes(6).toString("hex")}`;
  let memTotal = buffer.length;
  for (const [k, v] of encryptedMediaBlobs.entries()) {
    memTotal += v.buffer.length;
    if (memTotal > 120 * 1024 * 1024) encryptedMediaBlobs.delete(k);
  }
  encryptedMediaBlobs.set(mediaId, { buffer, expiresAt: Date.now() + 24 * 60 * 60 * 1000 });
  res.json({ ok: true, mediaId, sizeBytes: buffer.length });
});

app.post("/api/media/upload", mediaRateLimiter, requireJwtRest, (req, res) => {
  const chunks = [];
  let total = 0;
  let aborted = false;
  req.on("data", (chunk) => {
    total += chunk.length;
    if (total > MAX_MEDIA_BYTES) {
      aborted = true;
      res.status(413).json({ ok: false, error: "File too large (max 25MB)" });
      req.destroy();
      return;
    }
    chunks.push(chunk);
  });
  req.on("end", () => {
    if (aborted) return;
    const buffer = Buffer.concat(chunks);
    if (buffer.length === 0) return res.status(400).json({ ok: false, error: "Empty payload" });
    const mediaId = `m_${Date.now()}_${crypto.randomBytes(6).toString("hex")}`;
    // Cap total in-RAM blobs to 120MB to protect server memory
    let memTotal = buffer.length;
    for (const [k, v] of encryptedMediaBlobs.entries()) {
      memTotal += v.buffer.length;
      if (memTotal > 120 * 1024 * 1024) encryptedMediaBlobs.delete(k);
    }
    encryptedMediaBlobs.set(mediaId, { buffer, expiresAt: Date.now() + 24 * 60 * 60 * 1000 });
    res.json({ ok: true, mediaId, sizeBytes: buffer.length });
  });
});

app.get("/api/media/:mediaId", mediaRateLimiter, requireJwtRest, (req, res) => {
  const entry = encryptedMediaBlobs.get(req.params.mediaId);
  if (!entry || Date.now() > entry.expiresAt) {
    encryptedMediaBlobs.delete(req.params.mediaId);
    return res.status(404).json({ ok: false, error: "Media expired or not found" });
  }
  res.setHeader("Content-Type", "application/octet-stream");
  res.setHeader("Content-Length", String(entry.buffer.length));
  res.send(entry.buffer);
});

const server = http.createServer(app);
const io = new Server(server, {
  cors: { origin: "*" },
  maxHttpBufferSize: 8 * 1024 * 1024, // 8MB for E2EE voice notes, documents & videos
  perMessageDeflate: { threshold: 1024 }, // Only compress payloads > 1KB to keep ICE/typing ultra-low-latency
  pingTimeout: 5000,
  pingInterval: 4000,
});

// Optional JWT middleware when JWT_SECRET env var is configured
io.use((socket, next) => {
  if (!ENFORCE_JWT) return next();
  const token = socket.handshake.auth?.token || socket.handshake.headers?.authorization?.replace("Bearer ", "");
  const check = verifyJwt(token);
  if (!check.valid) return next(new Error("Unauthorized"));
  socket.data.jwt = check.payload;
  next();
});

function broadcastOnlineUsers() {
  // Deprecated global broadcast replaced by privacy-first per-contact presence updates
  for (const [uid, info] of connectedUsers.entries()) {
    const s = io.sockets.sockets.get(info.socketId);
    if (s) sendScopedContactsTo(uid, s);
  }
}

async function sendChatMessagePush(recipientId, msg) {
  const token = fcmTokens.get(recipientId);
  if (!firebaseAdmin || !token) return false;
  try {
    await firebaseAdmin.messaging().send({
      token,
      android: { priority: "high" },
      data: {
        type: "CHAT_MESSAGE",
        messageId: String(msg.id),
        fromUserId: String(msg.fromUserId),
        fromName: String(msg.fromName),
        text: String(msg.text),
        timestamp: String(msg.timestamp),
      },
    });
    return true;
  } catch (err) {
    console.error(`[FCM] Failed to send chat push to ${recipientId}:`, err.message);
    return false;
  }
}

async function sendIncomingCallPush(calleeId, payload) {
  const token = fcmTokens.get(calleeId);
  if (!firebaseAdmin || !token) return false;

  try {
    await firebaseAdmin.messaging().send({
      token,
      android: {
        priority: "high",
        ttl: 35 * 1000,
      },
      data: {
        type: "INCOMING_CALL",
        callId: String(payload.callId),
        callerId: String(payload.callerId),
        callerName: String(payload.callerName),
        callType: String(payload.callType),
      },
    });
    console.log(`[FCM] Sent high-priority incoming call data push to ${calleeId}`);
    return true;
  } catch (err) {
    console.error(`[FCM] Failed to send push to ${calleeId}:`, err.message);
    return false;
  }
}

io.on("connection", (socket) => {
  console.log(`[Socket] Connected: ${socket.id}`);

  // Per-socket sliding-window rate limiter to prevent Socket.IO DoS / RAM exhaustion
  const sockRate = { count: 0, resetAt: Date.now() + 10_000 };
  function allowSocketAction() {
    const now = Date.now();
    if (now > sockRate.resetAt) {
      sockRate.count = 0;
      sockRate.resetAt = now + 10_000;
    }
    sockRate.count += 1;
    return sockRate.count <= 25;
  }

  socket.on("ping-health", ({ sentAt } = {}) => {
    socket.emit("pong-health", { sentAt: sentAt || Date.now(), serverAt: Date.now() });
  });

  socket.on("request-auth-challenge", ({ userId } = {}) => {
    const nonce = crypto.randomBytes(24).toString("hex");
    pendingAuthChallenges.set(socket.id, { nonce, expiresAt: Date.now() + 60_000 });
    const isExisting = Boolean(userId && publicKeys.has(userId));
    socket.emit("auth-challenge", { nonce, isExistingAccount: isExisting });
  });

  function finalizeRegistration(targetSocket, { userId, name, fcmToken, publicKey, recoveryKeyHash }) {
    targetSocket.data.userId = userId;
    const displayName = name || userProfiles.get(userId)?.name || userId;
    connectedUsers.set(userId, {
      socketId: targetSocket.id,
      name: displayName,
      inCall: false,
    });
    const isBrandNewJoin = !userProfiles.has(userId);
    const prevProfile = userProfiles.get(userId) || {};
    userProfiles.set(userId, { ...prevProfile, name: displayName, lastSeen: Date.now() });
    indexRegisteredPhone(userId);
    if (fcmToken) {
      fcmTokens.set(userId, fcmToken);
    }
    if (publicKey) {
      publicKeys.set(userId, String(publicKey));
    }
    if (recoveryKeyHash) {
      recoveryKeyHashes.set(userId, String(recoveryKeyHash));
    }
    if (!ZERO_LOG_MODE) {
      saveStore();
      console.log(`[Register] ${userId} (${displayName}) [E2EE:${Boolean(publicKeys.get(userId))}]`);
    } else {
      console.log(`[BlindRelay] Client session connected [E2EE:${Boolean(publicKeys.get(userId))}]`);
    }
    targetSocket.emit("registered", {
      userId,
      name: displayName,
      token: signJwt({ userId, name: displayName }),
      verifiedDevice: true,
    });
    notifyWatchersOfPresence(userId, isBrandNewJoin);
    sendScopedContactsTo(userId, targetSocket);
    emitUserRooms(userId, targetSocket);
    targetSocket.emit("stories-list", getVisibleStoriesFor(userId));

    // Deliver any ephemeral RAM-queued encrypted envelopes immediately & wipe from RAM
    const queued = offlineMessages.get(userId);
    if (Array.isArray(queued) && queued.length > 0) {
      for (const msg of queued) {
        targetSocket.emit("chat-message", msg);
      }
      offlineMessages.delete(userId);
    }

    // Pop-and-Delete Blind Dead-Drop Sealed Envelopes (sender identity completely hidden from server)
    const sealedQueued = blindDeadDropQueue.get(userId);
    if (Array.isArray(sealedQueued) && sealedQueued.length > 0) {
      for (const env of sealedQueued) {
        targetSocket.emit("sealed-message", env);
      }
      blindDeadDropQueue.delete(userId);
    }
  }

  socket.on("register", ({ userId, name, fcmToken, publicKey, challengeSignature, recoveryKey, recoveryKeyHash }) => {
    if (!userId || !allowSocketAction()) return;
    const ip = socket.handshake.address || "unknown";
    const lockKey = `${ip}:${userId}`;
    const failEntry = authFailedAttempts.get(lockKey);
    if (failEntry && Date.now() < failEntry.lockedUntil) {
      const rem = Math.ceil((failEntry.lockedUntil - Date.now()) / 1000);
      socket.emit("auth-error", { reason: `تم حظر المحاولات مؤقتًا لحماية الحساب — انتظر ${rem} ثانية` });
      return;
    }

    const existingOnline = connectedUsers.get(userId);
    const existingPubKey = publicKeys.get(userId);
    const keyMismatch = Boolean(existingPubKey && (!publicKey || existingPubKey !== String(publicKey)));

    // Layer 1: MANDATORY Cryptographic ECDSA Challenge Verification for any registered account
    if (!keyMismatch && existingPubKey) {
      const ch = pendingAuthChallenges.get(socket.id);
      if (!challengeSignature || !ch || Date.now() > ch.expiresAt || !verifyEcdsaChallenge(existingPubKey, ch.nonce, challengeSignature)) {
        const curFails = (failEntry?.count || 0) + 1;
        const lockSec = curFails >= 5 ? Math.min(300, curFails * 30) : 0;
        authFailedAttempts.set(lockKey, { count: curFails, lockedUntil: lockSec > 0 ? Date.now() + lockSec * 1000 : 0 });
        console.warn(`[Security] Rejected unauthenticated/invalid ECDSA register for ${userId}`);
        socket.emit("auth-error", { reason: "فشل التحقق التشفيري من توقيع الجهاز" });
        return;
      }
      pendingAuthChallenges.delete(socket.id);
      authFailedAttempts.delete(lockKey);
    }

    // Layer 2: Anti-Impersonation Guard on Device Key Mismatch (works even when owner is OFFLINE!)
    if (keyMismatch) {
      const storedRecHash = recoveryKeyHashes.get(userId);
      const providedRecHash = recoveryKey
        ? sha256Hex(String(recoveryKey).trim().toUpperCase().replace(/\s+/g, ""))
        : "";

      // Path A: Zero-Knowledge Recovery Key match -> Transfer device binding safely
      if (storedRecHash && providedRecHash && timingSafeHexEqual(storedRecHash, providedRecHash)) {
        console.log(`[Security] Account ${userId} transferred safely via Recovery Key`);
        if (existingOnline && existingOnline.socketId !== socket.id) {
          io.to(existingOnline.socketId).emit("session-transferred", {
            reason: "تم نقل حسابك إلى جهاز جديد باستخدام رمز الاسترداد",
          });
        }
        authFailedAttempts.delete(lockKey);
        finalizeRegistration(socket, { userId, name, fcmToken, publicKey, recoveryKeyHash });
        return;
      }

      // Path B: Owner is currently online -> Send Live Device Login Approval Request
      if (existingOnline && existingOnline.socketId !== socket.id) {
        const requestId = `req_${Date.now()}_${crypto.randomBytes(4).toString("hex")}`;
        pendingDeviceApprovals.set(requestId, {
          userId,
          newSocketId: socket.id,
          newPublicKey: String(publicKey),
          newName: name || userProfiles.get(userId)?.name || userId,
          newFcmToken: fcmToken || null,
          newRecoveryHash: recoveryKeyHash || storedRecHash || null,
          expiresAt: Date.now() + 90_000,
        });
        io.to(existingOnline.socketId).emit("device-login-request", {
          requestId,
          userId,
          deviceLabel: name ? `جهاز جديد (${name})` : "جهاز جديد يحاول الدخول برقمك",
          timestamp: Date.now(),
        });
        socket.emit("auth-pending-approval", {
          requestId,
          message: "تم إرسال طلب موافقة فوري لجهازك الأصلي — أو أدخل رمز الاسترداد (Recovery Key)",
        });
        return;
      }

      // Path C: Owner offline & no valid recovery key -> Record failure + Block Impersonation
      const nextCount = (failEntry?.count || 0) + 1;
      const lockedUntil = nextCount >= 3 ? Date.now() + 5 * 60_000 : 0;
      authFailedAttempts.set(lockKey, { count: nextCount, lockedUntil });
      console.warn(`[Security] Blocked offline impersonation attempt for ${userId} (attempt ${nextCount})`);
      socket.emit("auth-error", {
        reason: "هذا الرقم محمي بمفتاح جهاز آخر. أدخل رمز الاسترداد (Recovery Key) أو افتح التطبيق على جهازك الأصلي للموافقة.",
      });
      return;
    }

    authFailedAttempts.delete(lockKey);
    finalizeRegistration(socket, { userId, name, fcmToken, publicKey, recoveryKeyHash });
  });

  socket.on("respond-device-approval", ({ requestId, approved }) => {
    const ownerId = socket.data.userId;
    const req = pendingDeviceApprovals.get(requestId);
    if (!ownerId || !req || req.userId !== ownerId) return;
    pendingDeviceApprovals.delete(requestId);
    const targetSocket = io.sockets.sockets.get(req.newSocketId);
    if (!targetSocket) return;
    if (approved && Date.now() <= req.expiresAt) {
      finalizeRegistration(targetSocket, {
        userId: req.userId,
        name: req.newName,
        fcmToken: req.newFcmToken,
        publicKey: req.newPublicKey,
        recoveryKeyHash: req.newRecoveryHash,
      });
      socket.emit("session-transferred", { reason: "تمت الموافقة ونقل الجلسة إلى جهازك الجديد بنجاح" });
    } else {
      targetSocket.emit("auth-error", { reason: "تم رفض محاولة الدخول من قِبل صاحب الحساب الأصلي 🛡️" });
    }
  });

  socket.on("update-recovery-hash", ({ recoveryKeyHash }) => {
    const userId = socket.data.userId;
    if (!userId || !recoveryKeyHash) return;
    recoveryKeyHashes.set(userId, String(recoveryKeyHash));
    saveStore();
  });

  socket.on("sync-favorites", ({ phones }) => {
    const userId = socket.data.userId;
    if (!userId || !Array.isArray(phones)) return;
    userFavorites.set(userId, new Set(phones.map((p) => String(p).trim()).filter(Boolean)));
  });

  // Real-time foreground/background presence push (<150ms across all contacts!)
  socket.on("client-presence-state", ({ online } = {}) => {
    const userId = socket.data.userId;
    if (!userId) return;
    const entry = connectedUsers.get(userId);
    const isOnlineNow = Boolean(online);
    if (entry) {
      entry.isBackgrounded = !isOnlineNow;
    }
    const prev = userProfiles.get(userId) || { name: userId };
    userProfiles.set(userId, { ...prev, lastSeen: Date.now() });
    notifyWatchersOfPresence(userId, false);
    if (isOnlineNow) {
      sendScopedContactsTo(userId, socket);
    }
  });

  socket.on("request-presence-refresh", () => {
    const userId = socket.data.userId;
    if (!userId) return;
    sendScopedContactsTo(userId, socket);
  });

  // 24h Ephemeral Stories (contacts-only, RAM-only, Telegram-style gradient/privacy/duration/viewers)
  socket.on("publish-story", ({ id, caption, imageBase64, bgColorIndex, privacy, durationHours }) => {
    const userId = socket.data.userId;
    if (!userId || !allowSocketAction()) return;
    if (!caption && !imageBase64) return;
    const now = Date.now();
    const hours = [6, 12, 24, 48].includes(Number(durationHours)) ? Number(durationHours) : 24;
    const story = {
      id: id || `st_${now}`,
      userId,
      userName: connectedUsers.get(userId)?.name || userProfiles.get(userId)?.name || userId,
      caption: String(caption || "").slice(0, 240),
      imageBase64: imageBase64 ? String(imageBase64).slice(0, 450000) : null,
      bgColorIndex: Number.isFinite(Number(bgColorIndex)) ? Number(bgColorIndex) : 0,
      privacy: ["everyone", "contacts", "favorites"].includes(String(privacy)) ? String(privacy) : "contacts",
      durationHours: hours,
      viewers: [],
      viewersCount: 0,
      createdAt: now,
      expiresAt: now + hours * 60 * 60 * 1000,
    };
    const list = (activeStories.get(userId) || []).filter((s) => s.expiresAt > now);
    list.unshift(story);
    activeStories.set(userId, list.slice(0, 10));
    socket.emit("stories-list", getVisibleStoriesFor(userId));

    const myCore = phoneCoreKey(userId);
    for (const [watcherId, info] of connectedUsers.entries()) {
      if (watcherId === userId) continue;
      const w = userContactWatchers.get(watcherId);
      const wc = userContactCoreWatchers.get(watcherId);
      if ((w && w.has(userId)) || (wc && myCore.length >= 7 && wc.has(myCore))) {
        io.to(info.socketId).emit("story-added", story);
      }
    }
  });

  socket.on("view-story", ({ storyId, ownerId }) => {
    const viewerId = socket.data.userId;
    if (!viewerId || !storyId || !ownerId || viewerId === ownerId) return;
    const list = activeStories.get(ownerId) || [];
    const target = list.find((s) => s.id === storyId);
    if (!target) return;
    if (!Array.isArray(target.viewers)) target.viewers = [];
    if (!target.viewers.includes(viewerId)) {
      target.viewers.push(viewerId);
      target.viewersCount = target.viewers.length;
      const ownerSock = connectedUsers.get(ownerId)?.socketId;
      if (ownerSock) {
        io.to(ownerSock).emit("stories-list", getVisibleStoriesFor(ownerId));
      }
    }
  });

  socket.on("delete-story", ({ storyId }) => {
    const userId = socket.data.userId;
    if (!userId || !storyId) return;
    const list = (activeStories.get(userId) || []).filter((s) => s.id !== storyId);
    if (list.length === 0) activeStories.delete(userId);
    else activeStories.set(userId, list);
    socket.emit("stories-list", getVisibleStoriesFor(userId));
    for (const [watcherId, info] of connectedUsers.entries()) {
      if (watcherId === userId) continue;
      io.to(info.socketId).emit("stories-list", getVisibleStoriesFor(watcherId));
    }
  });

  socket.on("get-stories", () => {
    const userId = socket.data.userId;
    if (!userId) return;
    socket.emit("stories-list", getVisibleStoriesFor(userId));
  });

  // Profile, Avatar & Privacy Settings Update (Telegram-style visibility controls)
  socket.on("update-profile", ({ name, username, bio, activePhoto, photoVisibility, lastSeenVisibility, callVisibility }) => {
    const userId = socket.data.userId;
    if (!userId || !allowSocketAction()) return;
    const prev = userProfiles.get(userId) || {};
    const updated = {
      ...prev,
      name: name ? String(name).trim().slice(0, 60) : (prev.name || userId),
      username: username !== undefined ? String(username).trim().replace(/^@/, "").slice(0, 32) : (prev.username || ""),
      bio: bio !== undefined ? String(bio).trim().slice(0, 140) : (prev.bio || ""),
      activePhoto: activePhoto !== undefined ? (activePhoto ? String(activePhoto).slice(0, 350000) : null) : (prev.activePhoto || null),
      photoVisibility: photoVisibility || prev.photoVisibility || "everyone",
      lastSeenVisibility: lastSeenVisibility || prev.lastSeenVisibility || "everyone",
      callVisibility: callVisibility || prev.callVisibility || "everyone",
      lastSeen: Date.now(),
    };
    userProfiles.set(userId, updated);
    if (prev.username && prev.username !== updated.username) {
      usernameToPhone.delete(String(prev.username).toLowerCase());
    }
    if (updated.username) {
      usernameToPhone.set(String(updated.username).toLowerCase(), userId);
    }
    const conn = connectedUsers.get(userId);
    if (conn) conn.name = updated.name;
    saveStore();
    notifyWatchersOfPresence(userId);
  });

  // Lookup user by @username without exposing phone numbers
  socket.on("lookup-username", ({ username }) => {
    const userId = socket.data.userId;
    const clean = String(username || "").trim().replace(/^@/, "").toLowerCase();
    if (!userId || !clean || !allowSocketAction()) return;
    const foundPhone = usernameToPhone.get(clean);
    if (!foundPhone) {
      socket.emit("username-lookup-result", { found: false, username: clean });
      return;
    }
    const presence = buildContactPresence(foundPhone, null, userId);
    if (presence) {
      const cleanSet = userContactWatchers.get(userId) || new Set();
      cleanSet.add(foundPhone);
      userContactWatchers.set(userId, cleanSet);
      socket.emit("username-lookup-result", { found: true, user: presence });
    } else {
      socket.emit("username-lookup-result", { found: false, username: clean });
    }
  });

  // Privacy-first Contact Sync: supports SHA-256 hashed core keys (zero-knowledge) AND prefix-agnostic phones
  socket.on("sync-contacts", ({ phones, phoneHashes }) => {
    const userId = socket.data.userId;
    if (!userId || !allowSocketAction()) return;
    const myCore = phoneCoreKey(userId);
    const myHash = myCore.length >= 7 ? sha256Hex(myCore) : "";
    const cleanSet = userContactWatchers.get(userId) || new Set();
    const coreSet = userContactCoreWatchers.get(userId) || new Set();
    const hashSet = userContactHashWatchers.get(userId) || new Set();

    if (Array.isArray(phones)) {
      for (const raw of phones.slice(0, 500)) {
        const p = String(raw || "").trim();
        const core = phoneCoreKey(p);
        if (p && p !== userId && !(myCore.length >= 7 && core === myCore)) {
          cleanSet.add(p);
          if (core.length >= 7) {
            coreSet.add(core);
            hashSet.add(sha256Hex(core));
          }
        }
      }
    }
    if (Array.isArray(phoneHashes)) {
      for (const rawH of phoneHashes.slice(0, 500)) {
        const h = String(rawH || "").trim().toLowerCase();
        if (h.length === 64 && h !== myHash) {
          hashSet.add(h);
        }
      }
    }
    userContactWatchers.set(userId, cleanSet);
    userContactCoreWatchers.set(userId, coreSet);
    userContactHashWatchers.set(userId, hashSet);
    sendScopedContactsTo(userId, socket);
  });

  socket.on("block-user", ({ targetUserId }) => {
    const me = socket.data.userId;
    if (!me || !targetUserId) return;
    const set = blockedUsers.get(me) || new Set();
    set.add(targetUserId);
    blockedUsers.set(me, set);
    saveStore();
  });

  socket.on("unblock-user", ({ targetUserId }) => {
    const me = socket.data.userId;
    if (!me || !targetUserId) return;
    const set = blockedUsers.get(me);
    if (set) {
      set.delete(targetUserId);
      saveStore();
    }
  });

  // Real-time 1-to-1 E2EE chat relay (server only relays opaque ciphertext)
  socket.on("send-message", async ({ id, toUserId, text, timestamp, kind, replyToId, replyToPreview, expiresAt, durationSec }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId || !text || !allowSocketAction()) return;
    const resolvedTo = resolveRegisteredPhone(toUserId) || toUserId;
    if (isBlockedBy(resolvedTo, fromUserId)) return;

    const fromName = connectedUsers.get(fromUserId)?.name || fromUserId;
    const msg = {
      id: id || `${fromUserId}-${Date.now()}`,
      fromUserId,
      fromName,
      senderPublicKey: publicKeys.get(fromUserId) || null,
      toUserId: resolvedTo,
      kind: kind || "text",
      text: String(text).slice(0, 1500000),
      replyToId: replyToId || null,
      replyToPreview: replyToPreview || null,
      expiresAt: expiresAt || null,
      durationSec: durationSec || 0,
      timestamp: timestamp || Date.now(),
    };

    const recipient = connectedUsers.get(resolvedTo);
    if (recipient) {
      io.to(recipient.socketId).emit("chat-message", msg);
      socket.emit("message-delivered", { id: msg.id, toUserId: resolvedTo });
    } else {
      // Ephemeral RAM-only relay until recipient reconnects (auto-deleted on delivery, never saved to disk)
      const queue = offlineMessages.get(resolvedTo) || [];
      queue.push(msg);
      if (queue.length > 100) queue.shift();
      offlineMessages.set(resolvedTo, queue);
      await sendChatMessagePush(resolvedTo, {
        ...msg,
        text: msg.text.startsWith("WASL_E2EE_V") ? "رسالة مشفّرة جديدة" : msg.text,
      });
    }
  });

  socket.on("edit-message", ({ toUserId, messageId, newText }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId || !messageId || !newText) return;
    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("message-edited", {
        fromUserId,
        messageId,
        newText: String(newText).slice(0, 8000),
      });
    }
  });

  socket.on("delete-message", ({ toUserId, messageId }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId || !messageId) return;
    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("message-deleted", { fromUserId, messageId });
    }
  });

  socket.on("react-message", ({ toUserId, messageId, emoji }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId || !messageId) return;
    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("message-reacted", {
        fromUserId,
        messageId,
        emoji: emoji || "",
      });
    }
  });

  // Re-hydrate rooms from client cache after ephemeral server restart (offline-first sync)
  socket.on("sync-rooms", ({ rooms: clientRooms }) => {
    const userId = socket.data.userId;
    if (!userId || !Array.isArray(clientRooms)) return;
    let changed = false;
    for (const r of clientRooms.slice(0, 30)) {
      if (!r || !r.id || !r.name || rooms.has(r.id)) continue;
      const members = Array.isArray(r.members) ? Array.from(new Set([userId, ...r.members.filter(Boolean)])) : [userId];
      if (!members.includes(userId) && r.ownerPhone !== userId) continue;
      const restored = {
        id: String(r.id),
        name: String(r.name).trim().slice(0, 60),
        description: String(r.description || "").slice(0, 180),
        isChannel: Boolean(r.isChannel),
        ownerPhone: r.ownerPhone || userId,
        admins: Array.isArray(r.admins) && r.admins.length > 0 ? r.admins : [r.ownerPhone || userId],
        members,
        mutedMembers: [],
        pendingRequests: [],
        slowModeSeconds: Number(r.slowModeSeconds || 0),
        protectContent: Boolean(r.protectContent),
        allowMemberMedia: r.allowMemberMedia !== false,
        allowMemberPolls: r.allowMemberPolls !== false,
        signChannelMessages: r.signChannelMessages !== false,
        requireJoinApproval: Boolean(r.requireJoinApproval),
        pinnedMessageId: null,
        recentActions: [`🔄 تمت استعادة ${r.isChannel ? "القناة" : "المجموعة"} تلقائيًا`],
        inviteCode: String(r.inviteCode || crypto.randomBytes(3).toString("hex").toUpperCase()),
        topics: Array.isArray(r.topics) && r.topics.length > 0 ? r.topics : ["عام"],
        messages: [],
      };
      rooms.set(restored.id, restored);
      changed = true;
    }
    if (changed) {
      saveStore();
      emitUserRooms(userId, socket);
    }
  });

  // --- Groups, Broadcast Channels & Polls (Admin/Member Management + Media Support) ---
  socket.on("create-room", ({ name, isChannel, members }) => {
    const owner = socket.data.userId;
    if (!owner || !name || !allowSocketAction()) return;
    const id = `room_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
    const memberSet = new Set([owner, ...(Array.isArray(members) ? members : [])].filter(Boolean));
    const room = {
      id,
      name: String(name).trim().slice(0, 60),
      description: "",
      isChannel: Boolean(isChannel),
      ownerPhone: owner,
      admins: [owner],
      members: Array.from(memberSet),
      slowModeSeconds: 0,
      protectContent: false,
      inviteCode: crypto.randomBytes(3).toString("hex").toUpperCase(),
      topics: ["عام"],
      messages: [],
    };
    rooms.set(id, room);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("add-room-member", ({ roomId, memberPhone }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !memberPhone) return;
    const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
    if (room.ownerPhone !== actor && !admins.includes(actor)) return;
    const resolved = resolveRegisteredPhone(memberPhone) || String(memberPhone).trim();
    if (!room.members.includes(resolved)) {
      room.members.push(resolved);
      saveStore();
      broadcastRoomUpdate(room);
    }
  });

  socket.on("remove-room-member", ({ roomId, memberPhone }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !memberPhone) return;
    const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
    if (room.ownerPhone !== actor && !admins.includes(actor)) return;
    if (memberPhone === room.ownerPhone) return;
    room.members = room.members.filter((m) => m !== memberPhone);
    room.admins = admins.filter((a) => a !== memberPhone);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("toggle-room-admin", ({ roomId, memberPhone }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !memberPhone || room.ownerPhone !== actor) return;
    const admins = new Set(Array.isArray(room.admins) ? room.admins : [room.ownerPhone]);
    if (memberPhone === room.ownerPhone) return;
    if (admins.has(memberPhone)) admins.delete(memberPhone);
    else admins.add(memberPhone);
    room.admins = Array.from(admins);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("update-room-info", ({ roomId, name, description }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room) return;
    const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
    if (room.ownerPhone !== actor && !admins.includes(actor)) return;
    if (name && String(name).trim()) room.name = String(name).trim().slice(0, 60);
    if (description !== undefined) room.description = String(description).trim().slice(0, 180);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("update-room-settings", ({ roomId, slowModeSeconds, protectContent }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room) return;
    const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
    if (room.ownerPhone !== actor && !admins.includes(actor)) return;
    if (slowModeSeconds !== undefined) room.slowModeSeconds = Math.max(0, Math.min(3600, Number(slowModeSeconds) || 0));
    if (protectContent !== undefined) room.protectContent = Boolean(protectContent);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("add-room-topic", ({ roomId, topicName }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    const clean = String(topicName || "").trim().slice(0, 32);
    if (!actor || !room || !clean) return;
    const admins = Array.isArray(room.admins) ? room.admins : [room.ownerPhone];
    if (room.ownerPhone !== actor && !admins.includes(actor)) return;
    const topics = Array.isArray(room.topics) ? room.topics : ["عام"];
    if (!topics.includes(clean)) {
      topics.push(clean);
      room.topics = topics.slice(0, 12);
      saveStore();
      broadcastRoomUpdate(room);
    }
  });

  socket.on("join-room-by-code", ({ inviteCode }) => {
    const userId = socket.data.userId;
    const code = String(inviteCode || "").trim().toUpperCase();
    if (!userId || !code) return;
    for (const room of rooms.values()) {
      const roomCode = (room.inviteCode || room.id.slice(-6)).toUpperCase();
      if (roomCode === code) {
        if (room.members.includes(userId)) {
          broadcastRoomUpdate(room);
          return;
        }
        if (room.requireJoinApproval) {
          if (!Array.isArray(room.pendingRequests)) room.pendingRequests = [];
          if (!room.pendingRequests.includes(userId)) {
            room.pendingRequests.push(userId);
            logRoomAction(room, userId, "طلب الانضمام عبر رمز الدعوة");
            saveStore();
            broadcastRoomUpdate(room);
          }
          return;
        }
        room.members.push(userId);
        logRoomAction(room, userId, "انضم عبر رمز الدعوة");
        saveStore();
        broadcastRoomUpdate(room);
        return;
      }
    }
  });

  socket.on("update-room-permissions", ({ roomId, allowMemberMedia, allowMemberPolls, signChannelMessages, requireJoinApproval }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !isRoomAdmin(room, actor)) return;
    if (allowMemberMedia !== undefined) room.allowMemberMedia = Boolean(allowMemberMedia);
    if (allowMemberPolls !== undefined) room.allowMemberPolls = Boolean(allowMemberPolls);
    if (signChannelMessages !== undefined) room.signChannelMessages = Boolean(signChannelMessages);
    if (requireJoinApproval !== undefined) room.requireJoinApproval = Boolean(requireJoinApproval);
    logRoomAction(room, actor, "حدّث صلاحيات المجموعة/القناة");
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("toggle-mute-member", ({ roomId, memberPhone }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !memberPhone || !isRoomAdmin(room, actor) || memberPhone === room.ownerPhone) return;
    const set = new Set(Array.isArray(room.mutedMembers) ? room.mutedMembers : []);
    const willMute = !set.has(memberPhone);
    if (willMute) set.add(memberPhone); else set.delete(memberPhone);
    room.mutedMembers = Array.from(set);
    logRoomAction(room, actor, willMute ? `كتم العضو ${memberPhone}` : `فك كتم ${memberPhone}`);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("revoke-room-invite", ({ roomId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !isRoomAdmin(room, actor)) return;
    room.inviteCode = crypto.randomBytes(3).toString("hex").toUpperCase();
    logRoomAction(room, actor, "جدّد رمز الدعوة وألغى الرمز القديم");
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("handle-join-request", ({ roomId, targetPhone, approve }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !targetPhone || !isRoomAdmin(room, actor)) return;
    room.pendingRequests = (Array.isArray(room.pendingRequests) ? room.pendingRequests : []).filter((p) => p !== targetPhone);
    if (approve && !room.members.includes(targetPhone)) {
      room.members.push(targetPhone);
      logRoomAction(room, actor, `وافق على انضمام ${targetPhone}`);
    } else {
      logRoomAction(room, actor, `رفض طلب انضمام ${targetPhone}`);
    }
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("pin-room-message", ({ roomId, messageId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !isRoomAdmin(room, actor)) return;
    room.pinnedMessageId = messageId || null;
    logRoomAction(room, actor, messageId ? "ثبّت رسالة في الأعلى" : "ألغى تثبيت الرسالة");
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("delete-room-message", ({ roomId, messageId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !messageId) return;
    const msg = (room.messages || []).find((m) => m.id === messageId);
    if (!msg) return;
    if (msg.senderPhone !== actor && !isRoomAdmin(room, actor)) return;
    room.messages = room.messages.filter((m) => m.id !== messageId);
    if (room.pinnedMessageId === messageId) room.pinnedMessageId = null;
    logRoomAction(room, actor, "حذف رسالة من المجموعة");
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("react-room-message", ({ roomId, messageId, emoji }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room || !messageId || !emoji) return;
    const msg = (room.messages || []).find((m) => m.id === messageId);
    if (!msg) return;
    if (!msg.reactions || typeof msg.reactions !== "object") msg.reactions = {};
    const cur = new Set(Array.isArray(msg.reactions[emoji]) ? msg.reactions[emoji] : []);
    if (cur.has(actor)) cur.delete(actor); else cur.add(actor);
    if (cur.size === 0) delete msg.reactions[emoji]; else msg.reactions[emoji] = Array.from(cur);
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("add-room-comment", ({ roomId, messageId, text }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    const clean = String(text || "").trim().slice(0, 300);
    if (!actor || !room || !messageId || !clean) return;
    const msg = (room.messages || []).find((m) => m.id === messageId);
    if (!msg) return;
    if (!Array.isArray(msg.comments)) msg.comments = [];
    const actorName = connectedUsers.get(actor)?.name || actor;
    msg.comments.push(`${actorName}: ${clean}`);
    if (msg.comments.length > 50) msg.comments.shift();
    saveStore();
    broadcastRoomUpdate(room);
  });

  socket.on("leave-room", ({ roomId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    if (!actor || !room) return;
    if (room.ownerPhone === actor) {
      const oldMembers = [...room.members];
      rooms.delete(roomId);
      saveStore();
      for (const uid of oldMembers) {
        const info = connectedUsers.get(uid);
        const s = info ? io.sockets.sockets.get(info.socketId) : null;
        if (s) emitUserRooms(uid, s);
      }
      return;
    }
    room.members = room.members.filter((m) => m !== actor);
    room.admins = (room.admins || []).filter((a) => a !== actor);
    logRoomAction(room, actor, "غادر المجموعة");
    saveStore();
    broadcastRoomUpdate(room);
    emitUserRooms(actor, socket);
  });

  // Zero-knowledge relay of encrypted per-room AES-256 keys to members
  socket.on("share-room-key", ({ roomId, targetUserId, encryptedKey }) => {
    const fromUserId = socket.data.userId;
    const room = rooms.get(roomId);
    if (!fromUserId || !room || !targetUserId || !encryptedKey) return;
    if (!room.members.includes(fromUserId)) return;
    const resolvedTarget = resolveRegisteredPhone(targetUserId) || targetUserId;
    const target = connectedUsers.get(resolvedTarget);
    if (target) {
      io.to(target.socketId).emit("room-key-received", {
        roomId,
        fromUserId,
        senderPublicKey: publicKeys.get(fromUserId) || null,
        encryptedKey: String(encryptedKey).slice(0, 4096),
      });
    }
  });

  socket.on("send-room-message", ({ roomId, id, text, kind, mediaData, fileName, topicName, pollQuestion, pollOptions, quizCorrectIndex }) => {
    const sender = socket.data.userId;
    const room = rooms.get(roomId);
    if (!sender || !room || !allowSocketAction()) return;
    const isAdmin = isRoomAdmin(room, sender);
    if (room.isChannel && !isAdmin) return;
    if (!room.isChannel && !room.members.includes(sender)) return;
    if (!isAdmin && Array.isArray(room.mutedMembers) && room.mutedMembers.includes(sender)) return;
    if (!isAdmin && room.allowMemberMedia === false && (kind === "image" || kind === "file")) return;
    if (!isAdmin && room.allowMemberPolls === false && pollQuestion) return;
    if (!isAdmin && room.slowModeSeconds > 0) {
      const key = `${roomId}:${sender}`;
      const last = roomSlowModeLastPost.get(key) || 0;
      if (Date.now() - last < room.slowModeSeconds * 1000) return;
      roomSlowModeLastPost.set(key, Date.now());
    }
    const senderName = (room.isChannel && room.signChannelMessages === false)
      ? room.name
      : (connectedUsers.get(sender)?.name || sender);
    const msg = {
      id: id || `rm_${Date.now()}`,
      roomId,
      senderPhone: sender,
      senderName,
      kind: kind || "text",
      text: text ? String(text).slice(0, 4000) : "",
      mediaData: mediaData ? String(mediaData).slice(0, 6500000) : null,
      fileName: fileName ? String(fileName).slice(0, 140) : null,
      topicName: topicName ? String(topicName).slice(0, 32) : "عام",
      pollQuestion: pollQuestion ? String(pollQuestion).slice(0, 200) : null,
      quizCorrectIndex: quizCorrectIndex !== undefined && quizCorrectIndex !== null ? Number(quizCorrectIndex) : -1,
      pollOptions: Array.isArray(pollOptions)
        ? pollOptions.slice(0, 6).map((opt, idx) => ({ id: idx, label: String(opt), votes: [] }))
        : null,
      reactions: {},
      comments: [],
      viewsCount: room.members.length || 1,
      timestamp: Date.now(),
    };
    room.messages.push(msg);
    if (room.messages.length > 100) room.messages.shift();
    saveStore();

    for (const [uid, info] of connectedUsers.entries()) {
      if (room.isChannel || room.members.includes(uid)) {
        io.to(info.socketId).emit("room-message", msg);
      }
    }
  });

  socket.on("vote-poll", ({ roomId, messageId, optionIndex }) => {
    const voter = socket.data.userId;
    const room = rooms.get(roomId);
    if (!voter || !room || !allowSocketAction()) return;
    // Fix IDOR: reject non-members from voting in private groups
    if (!room.isChannel && !room.members.includes(voter)) return;
    const msg = (room.messages || []).find((m) => m.id === messageId);
    if (!msg || !Array.isArray(msg.pollOptions)) return;
    msg.pollOptions.forEach((opt) => {
      opt.votes = (opt.votes || []).filter((v) => v !== voter);
    });
    const chosen = msg.pollOptions[optionIndex];
    if (chosen) {
      chosen.votes.push(voter);
      saveStore();
      for (const [uid, info] of connectedUsers.entries()) {
        if (room.isChannel || room.members.includes(uid)) {
          io.to(info.socketId).emit("room-poll-updated", {
            roomId,
            messageId,
            pollOptions: msg.pollOptions,
          });
        }
      }
    }
  });

  socket.on("typing", ({ toUserId, isTyping }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId) return;
    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("typing", {
        fromUserId,
        isTyping: Boolean(isTyping),
      });
    }
  });

  socket.on("message-read", ({ toUserId, lastMessageId }) => {
    const fromUserId = socket.data.userId;
    if (!fromUserId || !toUserId) return;
    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("message-read", {
        fromUserId,
        lastMessageId: lastMessageId || "",
      });
    }
  });

  socket.on("update-fcm-token", ({ userId, fcmToken }) => {
    if (userId && fcmToken) {
      fcmTokens.set(userId, fcmToken);
      saveStore();
    }
  });

  socket.on("call-user", async ({ callId, callerId, callerName, calleeId, callType }) => {
    if (!socket.data.userId || socket.data.userId !== callerId) return;
    const resolvedCalleeId = resolveRegisteredPhone(calleeId) || calleeId;
    const calleeProfile = userProfiles.get(resolvedCalleeId);
    const callVis = calleeProfile?.callVisibility || "everyone";
    if (isBlockedBy(resolvedCalleeId, callerId) || !canViewerSeeSetting(resolvedCalleeId, callerId, callVis)) {
      socket.emit("call-unavailable", { callId: callId || "", calleeId: resolvedCalleeId, reason: "Unavailable" });
      return;
    }
    const id = callId || `${callerId}-${resolvedCalleeId}-${Date.now()}`;
    const callee = connectedUsers.get(resolvedCalleeId);

    if (callee && callee.inCall) {
      socket.emit("call-busy", { callId: id, calleeId: resolvedCalleeId });
      return;
    }

    activeCalls.set(id, {
      callerId,
      calleeId: resolvedCalleeId,
      callType: callType || "audio",
      startedAt: Date.now(),
      connectedAt: null,
    });

    const payload = {
      callId: id,
      callerId,
      callerName: callerName || callerId,
      callType: callType || "audio",
    };

    if (callee) {
      io.to(callee.socketId).emit("incoming-call", payload);
      console.log(`[Call] ${callerId} -> ${resolvedCalleeId} (${payload.callType}) via Socket`);
    } else {
      const pushed = await sendIncomingCallPush(calleeId, payload);
      if (!pushed) {
        socket.emit("call-unavailable", { callId: id, calleeId, reason: "User is offline" });
        activeCalls.delete(id);
      }
    }
  });

  socket.on("call-ringing", ({ callId, callerId, calleeId }) => {
    const caller = connectedUsers.get(callerId);
    if (caller) {
      io.to(caller.socketId).emit("call-ringing", {
        callId: callId || "",
        calleeId: calleeId || socket.data.userId || "",
      });
    }
  });

  socket.on("accept-call", ({ callId, callerId, calleeId }) => {
    const call = activeCalls.get(callId);
    if (call) call.connectedAt = Date.now();
    const caller = connectedUsers.get(callerId);
    const callee = connectedUsers.get(calleeId);
    if (caller) caller.inCall = true;
    if (callee) callee.inCall = true;

    if (caller) {
      io.to(caller.socketId).emit("call-accepted", { callId, calleeId });
    }
    broadcastOnlineUsers();
  });

  socket.on("reject-call", ({ callId, callerId, calleeId, reason }) => {
    const call = activeCalls.get(callId);
    if (call) {
      logCall({ ...call, callId, status: reason || "declined", durationSec: 0 });
      activeCalls.delete(callId);
    }
    const caller = connectedUsers.get(callerId);
    if (caller) {
      io.to(caller.socketId).emit("call-rejected", {
        callId,
        calleeId,
        reason: reason || "declined",
      });
    }
  });

  socket.on("end-call", ({ callId, targetUserId }) => {
    const call = activeCalls.get(callId);
    if (call) {
      const durationSec = call.connectedAt ? Math.round((Date.now() - call.connectedAt) / 1000) : 0;
      logCall({ ...call, callId, status: durationSec > 0 ? "completed" : "missed", durationSec });
      activeCalls.delete(callId);
    }
    const senderId = socket.data.userId;
    if (senderId && connectedUsers.has(senderId)) {
      connectedUsers.get(senderId).inCall = false;
    }
    const target = connectedUsers.get(targetUserId);
    if (target) {
      target.inCall = false;
      io.to(target.socketId).emit("call-ended", { callId, endedBy: senderId });
    }
    broadcastOnlineUsers();
  });

  // WebRTC SDP Offer / Answer / ICE Candidate relays (supports initial handshake, ICE restart, and Audio->Video upgrade)
  socket.on("offer", ({ targetUserId, sdp, callId, renegotiate }) => {
    if (!socket.data.userId) return;
    const target = connectedUsers.get(targetUserId);
    if (target) {
      io.to(target.socketId).emit("offer", {
        fromUserId: socket.data.userId,
        sdp,
        callId,
        renegotiate: Boolean(renegotiate),
      });
    }
  });

  socket.on("answer", ({ targetUserId, sdp, callId }) => {
    if (!socket.data.userId) return;
    const target = connectedUsers.get(targetUserId);
    if (target) {
      io.to(target.socketId).emit("answer", {
        fromUserId: socket.data.userId,
        sdp,
        callId,
      });
    }
  });

  socket.on("ice-candidate", ({ targetUserId, candidate, callId }) => {
    if (!socket.data.userId) return;
    const target = connectedUsers.get(targetUserId);
    if (target) {
      io.to(target.socketId).emit("ice-candidate", {
        fromUserId: socket.data.userId,
        candidate,
        callId,
      });
    }
  });

  // Live call type upgrade signal (Audio -> Video)
  socket.on("upgrade-to-video", ({ targetUserId, callId }) => {
    const target = connectedUsers.get(targetUserId);
    if (target) {
      io.to(target.socketId).emit("upgrade-to-video", {
        fromUserId: socket.data.userId,
        callId,
      });
    }
  });

  // Remote media state indicators (muted / camera toggled)
  socket.on("media-state", ({ targetUserId, isMuted, isCameraOn }) => {
    const target = connectedUsers.get(targetUserId);
    if (target) {
      io.to(target.socketId).emit("media-state", {
        fromUserId: socket.data.userId,
        isMuted,
        isCameraOn,
      });
    }
  });

  // --- WebRTC Multi-Peer Group Audio/Video Calls ---
  socket.on("join-group-call", ({ roomId, callType }) => {
    const userId = socket.data.userId;
    if (!userId || !roomId) return;
    const room = rooms.get(roomId);
    if (room && !room.isChannel && !room.members.includes(userId)) return;

    const participants = groupCalls.get(roomId) || new Map();
    const myName = connectedUsers.get(userId)?.name || userProfiles.get(userId)?.name || userId;
    const existingPeers = Array.from(participants.entries())
      .filter(([uid]) => uid !== userId)
      .map(([uid, p]) => ({ userId: uid, name: p.name, isMuted: p.isMuted, isCameraOn: p.isCameraOn }));

    participants.set(userId, {
      socketId: socket.id,
      name: myName,
      isMuted: false,
      isCameraOn: callType === "video",
      callType: callType || "audio",
    });
    groupCalls.set(roomId, participants);

    socket.emit("group-call-peers", { roomId, peers: existingPeers });
    for (const [uid, p] of participants.entries()) {
      if (uid !== userId) {
        io.to(p.socketId).emit("group-call-peer-joined", {
          roomId,
          userId,
          name: myName,
          isMuted: false,
          isCameraOn: callType === "video",
        });
      }
    }
  });

  socket.on("leave-group-call", ({ roomId }) => {
    const userId = socket.data.userId;
    if (!userId || !roomId) return;
    const participants = groupCalls.get(roomId);
    if (!participants) return;
    participants.delete(userId);
    for (const [, p] of participants.entries()) {
      io.to(p.socketId).emit("group-call-peer-left", { roomId, userId });
    }
    if (participants.size === 0) groupCalls.delete(roomId);
  });

  socket.on("group-call-offer", ({ roomId, targetUserId, sdp }) => {
    const fromUserId = socket.data.userId;
    const target = groupCalls.get(roomId)?.get(targetUserId);
    if (fromUserId && target) {
      io.to(target.socketId).emit("group-call-offer", { roomId, fromUserId, sdp });
    }
  });

  socket.on("group-call-answer", ({ roomId, targetUserId, sdp }) => {
    const fromUserId = socket.data.userId;
    const target = groupCalls.get(roomId)?.get(targetUserId);
    if (fromUserId && target) {
      io.to(target.socketId).emit("group-call-answer", { roomId, fromUserId, sdp });
    }
  });

  socket.on("group-call-ice", ({ roomId, targetUserId, candidate }) => {
    const fromUserId = socket.data.userId;
    const target = groupCalls.get(roomId)?.get(targetUserId);
    if (fromUserId && target) {
      io.to(target.socketId).emit("group-call-ice", { roomId, fromUserId, candidate });
    }
  });

  socket.on("group-call-media-state", ({ roomId, isMuted, isCameraOn }) => {
    const userId = socket.data.userId;
    const participants = groupCalls.get(roomId);
    if (!userId || !participants) return;
    const self = participants.get(userId);
    if (self) {
      self.isMuted = Boolean(isMuted);
      self.isCameraOn = Boolean(isCameraOn);
    }
    for (const [uid, p] of participants.entries()) {
      if (uid !== userId) {
        io.to(p.socketId).emit("group-call-media-state", { roomId, userId, isMuted: Boolean(isMuted), isCameraOn: Boolean(isCameraOn) });
      }
    }
  });

  socket.on("group-call-raise-hand", ({ roomId, raised }) => {
    const userId = socket.data.userId;
    const participants = groupCalls.get(roomId);
    if (!userId || !participants) return;
    for (const [uid, p] of participants.entries()) {
      if (uid !== userId) {
        io.to(p.socketId).emit("group-call-raise-hand", { roomId, userId, raised: Boolean(raised) });
      }
    }
  });

  socket.on("group-call-admin-mute", ({ roomId, targetUserId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    const participants = groupCalls.get(roomId);
    if (!actor || !room || !participants || !isRoomAdmin(room, actor)) return;
    const target = participants.get(targetUserId);
    if (target) {
      target.isMuted = true;
      io.to(target.socketId).emit("group-call-force-muted", { roomId, byAdmin: actor });
      for (const [, p] of participants.entries()) {
        io.to(p.socketId).emit("group-call-media-state", { roomId, userId: targetUserId, isMuted: true, isCameraOn: target.isCameraOn });
      }
    }
  });

  socket.on("group-call-admin-kick", ({ roomId, targetUserId }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    const participants = groupCalls.get(roomId);
    if (!actor || !room || !participants || !isRoomAdmin(room, actor)) return;
    const target = participants.get(targetUserId);
    if (target) {
      participants.delete(targetUserId);
      io.to(target.socketId).emit("group-call-kicked", { roomId, byAdmin: actor });
      for (const [, p] of participants.entries()) {
        io.to(p.socketId).emit("group-call-peer-left", { roomId, userId: targetUserId });
      }
    }
  });

  socket.on("group-call-stage-mode", ({ roomId, enabled }) => {
    const actor = socket.data.userId;
    const room = rooms.get(roomId);
    const participants = groupCalls.get(roomId);
    if (!actor || !room || !participants || !isRoomAdmin(room, actor)) return;
    for (const [uid, p] of participants.entries()) {
      io.to(p.socketId).emit("group-call-stage-mode", { roomId, enabled: Boolean(enabled) });
      if (enabled && !isRoomAdmin(room, uid)) {
        p.isMuted = true;
        io.to(p.socketId).emit("group-call-force-muted", { roomId, byAdmin: actor });
      }
    }
  });

  // Sealed Sender Blind Relay: server NEVER sees fromUserId, fromName, kind, or message length
  socket.on("sealed-message", ({ id, toUserId, sealedEnvelope, timestamp } = {}) => {
    if (!allowSocketAction() || !toUserId || !sealedEnvelope) return;
    const resolvedTarget = resolveRegisteredPhone(toUserId) || toUserId;
    const envelope = {
      id: id || crypto.randomBytes(12).toString("hex"),
      sealedEnvelope: String(sealedEnvelope),
      timestamp: timestamp || Date.now(),
    };
    const recipient = connectedUsers.get(resolvedTarget);
    if (recipient) {
      io.to(recipient.socketId).emit("sealed-message", envelope);
      socket.emit("message-delivered", { id: envelope.id, toUserId: resolvedTarget });
    } else {
      const q = blindDeadDropQueue.get(resolvedTarget) || [];
      q.push(envelope);
      if (q.length > 200) q.shift();
      blindDeadDropQueue.set(resolvedTarget, q);
      // Hybrid Downlink Bridge: if any online Wasl mule is near this offline recipient, push immediately!
      dispatchDownlinkToNearbyMules(resolvedTarget, envelope);
    }
  });

  // Blind Dual-Bridge: online user reports anonymized 8-byte hashes of nearby offline phones
  socket.on("mesh-nearby-hashes", ({ hashes } = {}) => {
    const muleUserId = socket.data.userId;
    if (!muleUserId || !Array.isArray(hashes)) return;
    const cleanSet = new Set(
      hashes
        .map((h) => String(h || "").trim().toLowerCase())
        .filter((h) => /^[0-9a-f]{16}$/.test(h))
        .slice(0, 60)
    );
    userNearbyHashes.set(muleUserId, { hashes: cleanSet, updatedAt: Date.now() });
    // Immediately check pending offline dead-drops matching any of these nearby hashes!
    for (const [targetUserId, queue] of blindDeadDropQueue.entries()) {
      if (!Array.isArray(queue) || queue.length === 0) continue;
      if (targetUserId === muleUserId) continue;
      const targetHash = computeMeshRecipientHash(targetUserId);
      if (!cleanSet.has(targetHash)) continue;
      for (const env of queue.slice(-20)) {
        const key = `${env.id}:${muleUserId}`;
        if (downlinkDispatched.has(key)) continue;
        downlinkDispatched.add(key);
        socket.emit("mesh-downlink-envelope", {
          id: env.id,
          recipientHash: targetHash,
          toUserId: targetUserId,
          sealedEnvelope: env.sealedEnvelope,
          timestamp: env.timestamp,
        });
      }
    }
  });

  // Kill-Switch ACK observed by any online relay -> purge delivered message from server queue
  socket.on("mesh-ack-received", ({ messageId } = {}) => {
    const cleanId = String(messageId || "").trim();
    if (!cleanId) return;
    for (const [targetUserId, queue] of blindDeadDropQueue.entries()) {
      const filtered = queue.filter((e) => e.id !== cleanId);
      if (filtered.length !== queue.length) {
        if (filtered.length === 0) blindDeadDropQueue.delete(targetUserId);
        else blindDeadDropQueue.set(targetUserId, filtered);
      }
    }
  });

  // Cryptographically Authenticated Proximity Relay Graph ("who is near whom" — passwordless ECDSA session auth!)
  socket.on("mesh-proximity-graph-request", () => {
    const requesterId = socket.data.userId;
    if (!requesterId || !allowSocketAction()) return;
    const now = Date.now();
    const hashToUser = new Map();
    for (const [uid, u] of connectedUsers.entries()) {
      hashToUser.set(computeMeshRecipientHash(uid), { userId: uid, name: u.name || uid, online: true });
    }
    for (const [uid, prof] of userProfiles.entries()) {
      const h = computeMeshRecipientHash(uid);
      if (!hashToUser.has(h)) {
        hashToUser.set(h, { userId: uid, name: prof?.name || uid, online: false, lastSeen: prof?.lastSeen || 0 });
      }
    }
    const links = [];
    for (const [bridgeId, info] of userNearbyHashes.entries()) {
      if (now - info.updatedAt > 3600000) continue;
      const bridgeOnline = connectedUsers.has(bridgeId);
      const bridgeName = connectedUsers.get(bridgeId)?.name || userProfiles.get(bridgeId)?.name || bridgeId;
      for (const targetHash of info.hashes) {
        const target = hashToUser.get(targetHash);
        links.push({
          bridgeUserId: bridgeId,
          bridgeName,
          bridgeOnline,
          targetUserId: target ? target.userId : targetHash,
          targetName: target ? target.name : `جهاز قريب (${targetHash.slice(0, 6)})`,
          targetHash,
          targetOnline: target ? Boolean(target.online) : false,
          lastSeenMillis: info.updatedAt,
          transport: bridgeOnline ? "جسر إنترنت حي" : "عقدة محلية",
        });
      }
    }
    socket.emit("mesh-proximity-graph-response", {
      authorized: true,
      reason: "",
      links: links.slice(0, 100),
    });
  });

  // Anonymous Opaque QR Tokens (QR contains ZERO phone number and ZERO name!)
  socket.on("register-qr-token", ({ token } = {}) => {
    const userId = socket.data.userId;
    if (!userId || !token || String(token).length < 12) return;
    const cleanToken = String(token).trim().slice(0, 64);
    const oldToken = userToQrToken.get(userId);
    if (oldToken && oldToken !== cleanToken) {
      opaqueQrTokens.delete(oldToken);
    }
    userToQrToken.set(userId, cleanToken);
    opaqueQrTokens.set(cleanToken, { userId, createdAt: Date.now() });
  });

  socket.on("resolve-qr-token", ({ token } = {}) => {
    if (!allowSocketAction() || !token) return;
    const cleanToken = String(token).trim();
    const entry = opaqueQrTokens.get(cleanToken);
    if (!entry) {
      socket.emit("qr-token-resolved", { found: false, token: cleanToken });
      return;
    }
    const profile = userProfiles.get(entry.userId) || {};
    const online = connectedUsers.get(entry.userId);
    socket.emit("qr-token-resolved", {
      found: true,
      token: cleanToken,
      userId: entry.userId,
      name: online?.name || profile.name || "مستخدم وَصل",
      publicKey: publicKeys.get(entry.userId) || null,
      isOnline: Boolean(online),
    });
  });

  socket.on("request-active-sessions", () => {
    const userId = socket.data.userId;
    if (!userId) return;
    const current = connectedUsers.get(userId);
    const sessions = [];
    if (current) {
      sessions.push({
        sessionId: current.socketId,
        deviceId: current.publicKey ? String(current.publicKey).slice(0, 16) : current.socketId,
        deviceName: current.deviceLabel || "هاتف أندرويد (الجهاز الحالي)",
        platform: "Android",
        connectedAt: current.connectedAt || Date.now(),
        lastSeen: Date.now(),
        isCurrent: current.socketId === socket.id,
      });
    }
    socket.emit("active-sessions-list", { sessions });
  });

  socket.on("revoke-session", ({ sessionId }) => {
    const userId = socket.data.userId;
    if (!userId || !sessionId) return;
    const current = connectedUsers.get(userId);
    if (current && current.socketId === sessionId) {
      io.to(sessionId).emit("session-transferred", {
        reason: "تم إنهاء الجلسة من إعدادات الأجهزة النشطة.",
      });
      const targetSocket = io.sockets.sockets.get(sessionId);
      if (targetSocket) targetSocket.disconnect(true);
    }
  });

  socket.on("disconnect", () => {
    const userId = socket.data.userId;
    if (userId) {
      const prev = userProfiles.get(userId) || { name: userId };
      userProfiles.set(userId, { ...prev, lastSeen: Date.now() });
      saveStore();
      connectedUsers.delete(userId);
      for (const [roomId, participants] of groupCalls.entries()) {
        if (participants.has(userId)) {
          participants.delete(userId);
          for (const [, p] of participants.entries()) {
            io.to(p.socketId).emit("group-call-peer-left", { roomId, userId });
          }
          if (participants.size === 0) groupCalls.delete(roomId);
        }
      }
      for (const [callId, call] of activeCalls.entries()) {
        if (call.callerId === userId || call.calleeId === userId) {
          const durationSec = call.connectedAt ? Math.round((Date.now() - call.connectedAt) / 1000) : 0;
          logCall({ ...call, callId, status: "disconnected", durationSec });
          activeCalls.delete(callId);
          const peerId = call.callerId === userId ? call.calleeId : call.callerId;
          const peer = connectedUsers.get(peerId);
          if (peer) {
            peer.inCall = false;
            io.to(peer.socketId).emit("call-ended", { callId, endedBy: userId });
          }
        }
      }
      console.log(`[Disconnect] ${userId}`);
      notifyWatchersOfPresence(userId);
    }
  });
});

const PORT = process.env.PORT || 3000;
server.listen(PORT, "0.0.0.0", () => {
  console.log(`[Signaling] Server listening on http://0.0.0.0:${PORT}`);
});
