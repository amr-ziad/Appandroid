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
app.use(cors());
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

const JWT_SECRET = process.env.JWT_SECRET || "";
const DATA_DIR = path.join(__dirname, "data");
const STORE_PATH = path.join(DATA_DIR, "store.json");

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
  if (!JWT_SECRET) return { valid: true, payload: null };
  if (!token) return { valid: false };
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
  if (sig !== expected) return { valid: false };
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
  return { fcmTokens: {}, callLogs: [], offlineMessages: {}, userProfiles: {}, publicKeys: {}, blockedUsers: {}, rooms: {} };
}

let saveTimer = null;
let isSaving = false;
let pendingSave = false;

function saveStore() {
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
    const payload = {
      fcmTokens: Object.fromEntries(fcmTokens.entries()),
      callLogs: callLogs.slice(0, 200),
      offlineMessages: Object.fromEntries(offlineMessages.entries()),
      userProfiles: Object.fromEntries(userProfiles.entries()),
      publicKeys: Object.fromEntries(publicKeys.entries()),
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
const offlineMessages = new Map(Object.entries(persisted.offlineMessages || {})); // phone -> [messages]
const userProfiles = new Map(Object.entries(persisted.userProfiles || {})); // phone -> { name, lastSeen }
const publicKeys = new Map(Object.entries(persisted.publicKeys || {})); // phone -> ecdhPublicKeyBase64
const blockedUsers = new Map(
  Object.entries(persisted.blockedUsers || {}).map(([k, arr]) => [k, new Set(Array.isArray(arr) ? arr : [])])
);
const rooms = new Map(Object.entries(persisted.rooms || {})); // roomId -> { id, name, isChannel, ownerPhone, members, messages }
const userContactWatchers = new Map(); // userId -> Set<phone> (only contacts this user synced/added)

function canViewerSeeSetting(ownerPhone, viewerPhone, visibility) {
  if (ownerPhone === viewerPhone) return true;
  if (visibility === "nobody") return false;
  if (visibility === "contacts") {
    const ownerContacts = userContactWatchers.get(ownerPhone);
    return Boolean(ownerContacts && ownerContacts.has(viewerPhone));
  }
  return true; // "everyone"
}

function buildContactPresence(phone, fallbackName, viewerPhone = null) {
  const onlineInfo = connectedUsers.get(phone);
  const profile = userProfiles.get(phone);
  if (!onlineInfo && !profile) return null; // Not registered on Wasl!

  const photoVis = profile?.photoVisibility || "everyone";
  const lastSeenVis = profile?.lastSeenVisibility || "everyone";
  const showPhoto = viewerPhone ? canViewerSeeSetting(phone, viewerPhone, photoVis) : photoVis === "everyone";
  const showLastSeen = viewerPhone ? canViewerSeeSetting(phone, viewerPhone, lastSeenVis) : lastSeenVis === "everyone";

  return {
    userId: phone,
    name: fallbackName || onlineInfo?.name || profile?.name || phone,
    username: profile?.username || "",
    bio: profile?.bio || "",
    avatarBase64: showPhoto ? (profile?.activePhoto || null) : null,
    isOnline: showLastSeen ? Boolean(onlineInfo) : false,
    inCall: Boolean(onlineInfo?.inCall),
    lastSeen: showLastSeen ? (onlineInfo ? Date.now() : (profile?.lastSeen || 0)) : 0,
    publicKey: publicKeys.get(phone) || null,
  };
}

function sendScopedContactsTo(userId, targetSocket) {
  const watched = userContactWatchers.get(userId);
  if (!watched || watched.size === 0) {
    targetSocket.emit("contacts-presence", []);
    return;
  }
  const matched = [];
  for (const phone of watched) {
    if (phone === userId) continue;
    const item = buildContactPresence(phone, null, userId);
    if (item) matched.push(item);
  }
  targetSocket.emit("contacts-presence", matched);
}

// Privacy-first presence broadcast: notifies ONLY users who have `changedUserId` in their contacts!
function notifyWatchersOfPresence(changedUserId) {
  for (const [watcherId, watcherInfo] of connectedUsers.entries()) {
    if (watcherId === changedUserId) continue;
    const watched = userContactWatchers.get(watcherId);
    if (watched && watched.has(changedUserId)) {
      const presence = buildContactPresence(changedUserId, null, watcherId);
      if (presence) {
        io.to(watcherInfo.socketId).emit("presence-update", presence);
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
      isChannel: Boolean(r.isChannel),
      ownerPhone: r.ownerPhone,
      memberCount: r.members.length,
      messages: (r.messages || []).slice(-50),
    }));
  if (targetSocket) {
    targetSocket.emit("rooms-list", userRooms);
  }
}

function isBlockedBy(targetId, senderId) {
  const set = blockedUsers.get(targetId);
  return Boolean(set && set.has(senderId));
}

function logCall(entry) {
  callLogs.unshift({ ...entry, loggedAt: Date.now() });
  if (callLogs.length > 200) callLogs.length = 200;
  saveStore();
}

app.get("/health", (_req, res) => {
  res.json({
    status: "ok",
    onlineUsers: connectedUsers.size,
    activeCalls: activeCalls.size,
    fcmEnabled: Boolean(firebaseAdmin),
    turnEnabled: Boolean(process.env.TURN_URL),
    jwtRequired: Boolean(JWT_SECRET),
    storedFcmTokens: fcmTokens.size,
  });
});

app.post("/api/auth/token", (req, res) => {
  const { userId, name } = req.body || {};
  if (!userId) return res.status(400).json({ error: "userId is required" });
  if (!JWT_SECRET) {
    return res.json({ token: null, authRequired: false });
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
  const phone = decodeURIComponent(req.params.phone || "");
  const pubKey = publicKeys.get(phone) || null;
  if (!pubKey) return res.status(404).json({ ok: false, publicKey: null });
  res.json({ ok: true, phone, publicKey: pubKey });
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

const server = http.createServer(app);
const io = new Server(server, {
  cors: { origin: "*" },
  maxHttpBufferSize: 2 * 1024 * 1024, // 2MB for E2EE voice notes & compressed images
  perMessageDeflate: { threshold: 1024 }, // Only compress payloads > 1KB to keep ICE/typing ultra-low-latency
  pingTimeout: 20000,
  pingInterval: 10000,
});

// Optional JWT middleware when JWT_SECRET is configured
io.use((socket, next) => {
  if (!JWT_SECRET) return next();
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

  socket.on("register", ({ userId, name, fcmToken, publicKey }) => {
    if (!userId || !allowSocketAction()) return;
    // Prevent hijacking an active phone session with a mismatched device public key
    const existingOnline = connectedUsers.get(userId);
    const existingPubKey = publicKeys.get(userId);
    if (
      existingOnline &&
      existingOnline.socketId !== socket.id &&
      existingPubKey &&
      publicKey &&
      existingPubKey !== String(publicKey)
    ) {
      console.warn(`[Security] Blocked key-mismatch takeover attempt for ${userId}`);
      socket.emit("auth-error", { reason: "Phone already active on another device key" });
      return;
    }

    socket.data.userId = userId;
    const displayName = name || userProfiles.get(userId)?.name || userId;
    connectedUsers.set(userId, {
      socketId: socket.id,
      name: displayName,
      inCall: false,
    });
    userProfiles.set(userId, { name: displayName, lastSeen: Date.now() });
    if (fcmToken) {
      fcmTokens.set(userId, fcmToken);
    }
    if (publicKey) {
      publicKeys.set(userId, String(publicKey));
    }
    saveStore();
    console.log(`[Register] ${userId} (${displayName}) [E2EE:${Boolean(publicKeys.get(userId))}]`);
    notifyWatchersOfPresence(userId);
    sendScopedContactsTo(userId, socket);
    emitUserRooms(userId, socket);

    // Deliver any queued offline messages immediately
    const queued = offlineMessages.get(userId);
    if (Array.isArray(queued) && queued.length > 0) {
      for (const msg of queued) {
        socket.emit("chat-message", msg);
      }
      offlineMessages.delete(userId);
      saveStore();
    }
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
    const conn = connectedUsers.get(userId);
    if (conn) conn.name = updated.name;
    saveStore();
    notifyWatchersOfPresence(userId);
  });

  // Privacy-first Contact Sync: intersects submitted phone numbers with registered Wasl users ONLY
  socket.on("sync-contacts", ({ phones }) => {
    const userId = socket.data.userId;
    if (!userId || !Array.isArray(phones) || !allowSocketAction()) return;
    const cleanSet = userContactWatchers.get(userId) || new Set();
    for (const raw of phones.slice(0, 500)) {
      const p = String(raw || "").trim();
      if (p && p !== userId) cleanSet.add(p);
    }
    userContactWatchers.set(userId, cleanSet);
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
    if (isBlockedBy(toUserId, fromUserId)) return;

    const fromName = connectedUsers.get(fromUserId)?.name || fromUserId;
    const msg = {
      id: id || `${fromUserId}-${Date.now()}`,
      fromUserId,
      fromName,
      senderPublicKey: publicKeys.get(fromUserId) || null,
      toUserId,
      kind: kind || "text",
      text: String(text).slice(0, 1500000),
      replyToId: replyToId || null,
      replyToPreview: replyToPreview || null,
      expiresAt: expiresAt || null,
      durationSec: durationSec || 0,
      timestamp: timestamp || Date.now(),
    };

    const recipient = connectedUsers.get(toUserId);
    if (recipient) {
      io.to(recipient.socketId).emit("chat-message", msg);
      socket.emit("message-delivered", { id: msg.id, toUserId });
    } else {
      const queue = offlineMessages.get(toUserId) || [];
      queue.push(msg);
      if (queue.length > 100) queue.shift();
      offlineMessages.set(toUserId, queue);
      saveStore();
      await sendChatMessagePush(toUserId, {
        ...msg,
        text: msg.text.startsWith("WASL_E2EE_V1:") ? "رسالة مشفّرة جديدة" : msg.text,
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

  // --- Groups, Broadcast Channels & Polls (Strict Membership Enforcement — No IDOR) ---
  socket.on("create-room", ({ name, isChannel, members }) => {
    const owner = socket.data.userId;
    if (!owner || !name || !allowSocketAction()) return;
    const id = `room_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
    const memberSet = new Set([owner, ...(Array.isArray(members) ? members : [])].filter(Boolean));
    const room = {
      id,
      name: String(name).trim().slice(0, 60),
      isChannel: Boolean(isChannel),
      ownerPhone: owner,
      members: Array.from(memberSet),
      messages: [],
    };
    rooms.set(id, room);
    saveStore();

    for (const [uid, info] of connectedUsers.entries()) {
      if (room.isChannel || room.members.includes(uid)) {
        const s = io.sockets.sockets.get(info.socketId);
        if (s) emitUserRooms(uid, s);
      }
    }
  });

  socket.on("send-room-message", ({ roomId, id, text, pollQuestion, pollOptions }) => {
    const sender = socket.data.userId;
    const room = rooms.get(roomId);
    if (!sender || !room || !allowSocketAction()) return;
    if (room.isChannel && room.ownerPhone !== sender) return;
    // Fix IDOR: reject non-members from posting to private groups
    if (!room.isChannel && !room.members.includes(sender)) return;
    const senderName = connectedUsers.get(sender)?.name || sender;
    const msg = {
      id: id || `rm_${Date.now()}`,
      roomId,
      senderPhone: sender,
      senderName,
      text: text ? String(text).slice(0, 4000) : "",
      pollQuestion: pollQuestion ? String(pollQuestion).slice(0, 200) : null,
      pollOptions: Array.isArray(pollOptions)
        ? pollOptions.slice(0, 6).map((opt, idx) => ({ id: idx, label: String(opt), votes: [] }))
        : null,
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
    const calleeProfile = userProfiles.get(calleeId);
    const callVis = calleeProfile?.callVisibility || "everyone";
    if (isBlockedBy(calleeId, callerId) || !canViewerSeeSetting(calleeId, callerId, callVis)) {
      socket.emit("call-unavailable", { callId: callId || "", calleeId, reason: "Unavailable" });
      return;
    }
    const id = callId || `${callerId}-${calleeId}-${Date.now()}`;
    const callee = connectedUsers.get(calleeId);

    if (callee && callee.inCall) {
      socket.emit("call-busy", { callId: id, calleeId });
      return;
    }

    activeCalls.set(id, {
      callerId,
      calleeId,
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
      console.log(`[Call] ${callerId} -> ${calleeId} (${payload.callType}) via Socket`);
    } else {
      const pushed = await sendIncomingCallPush(calleeId, payload);
      if (!pushed) {
        socket.emit("call-unavailable", { callId: id, calleeId, reason: "User is offline" });
        activeCalls.delete(id);
      }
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

  socket.on("disconnect", () => {
    const userId = socket.data.userId;
    if (userId) {
      const prev = userProfiles.get(userId) || { name: userId };
      userProfiles.set(userId, { ...prev, lastSeen: Date.now() });
      saveStore();
      connectedUsers.delete(userId);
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
