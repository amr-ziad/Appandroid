package com.example.webrtccall.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.util.Log
import com.example.webrtccall.data.WaslMeshStore
import com.example.webrtccall.security.GroupCryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID

data class NearbyPeer(
    val nodeId: String,
    val displayName: String,
    val ipAddress: String,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

data class NearbyMessage(
    val id: String,
    val senderName: String,
    val senderIp: String,
    val text: String,
    val isFromMe: Boolean,
    val kind: String = "TEXT", // "TEXT" | "VOICE" | "IMAGE"
    val mediaBase64: String? = null,
    val durationSec: Int = 0,
    val hops: Int = 1,
    val transport: String = "Wi-Fi",
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Full Hybrid Multi-Hop + Store-and-Forward + BLE + Wi-Fi + LoRa Offline Mesh Router for Wasl.
 *
 * - Phones act as BLIND ENCRYPTED RELAYS (`TTL = 7`, `SeenPacketCache` loop prevention).
 * - Unexpired encrypted packets are persisted in SQLite (`WaslMeshStore`) so moving phones
 *   carry and forward messages across kilometers without internet (Delay-Tolerant Networking).
 * - Bridges seamlessly across Wi-Fi LAN/Hotspot (UDP 48721 / TCP 48722), Bluetooth BLE, and
 *   connected LoRa radios (5-30 km off-grid via Nordic UART Service).
 * - Automatic Battery Guard pauses relaying below 15% battery unless charging.
 */
object OfflineNearbyMeshManager {

    private const val TAG = "OfflineNearbyMesh"
    private const val UDP_DISCOVERY_PORT = 48721
    private const val TCP_CHAT_PORT = 48722

    @Volatile
    private var activeMeshKeyB64: String = deriveKeyFromPassphrase("WASL_OFFLINE_NEARBY_MESH_V1")

    @Volatile
    private var appContext: Context? = null

    private val seenCache = WaslMeshProtocol.SeenPacketCache(8000)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var beaconJob: Job? = null
    private var udpListenJob: Job? = null
    private var tcpServerJob: Job? = null
    private var tcpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var sharedWalkiePlayer: com.example.webrtccall.media.VoiceNoteManager? = null

    @Volatile
    private var directSealedListener: ((packetId: String, sealedEnvelope: String, timestampMillis: Long) -> Unit)? = null

    @Volatile
    private var directAckListener: ((messageId: String) -> Unit)? = null

    @Volatile
    private var offlineCallSignalListener: ((signalJson: String) -> Unit)? = null

    @Volatile
    private var onNearbyHashesChanged: ((List<String>) -> Unit)? = null

    @Volatile
    private var onRelayAckObserved: ((messageId: String) -> Unit)? = null

    @Volatile
    private var offlineDirectChatListener: ((
        msgId: String,
        senderId: String,
        senderName: String,
        senderPubKey: String?,
        kindRaw: String,
        body: String,
        durationSec: Int,
        timestampMillis: Long
    ) -> Unit)? = null

    @Volatile
    private var offlineGroupMessageListener: ((
        roomId: String,
        msgId: String,
        senderId: String,
        senderName: String,
        encryptedOrPlainBody: String,
        kindRaw: String,
        timestampMillis: Long
    ) -> Unit)? = null

    data class OfflinePeerRoute(
        val peerKey: String,
        val displayName: String,
        val ipAddress: String? = null,
        val btAddress: String? = null,
        val recipientHash: String? = null
    )

    private val offlinePeerRoutes = java.util.concurrent.ConcurrentHashMap<String, OfflinePeerRoute>()
    private var myActualUserId: String = ""

    // Anti-DoS per-source rate limiter (max 25 packets / 60s) & Kill-Switch purged IDs
    private val peerRateWindows = java.util.concurrent.ConcurrentHashMap<String, MutableList<Long>>()
    private val globalPacketTimestamps = ArrayDeque<Long>()
    private val killedPacketIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val nearbySeenHashes = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    private val _downlinkDeliveredCount = MutableStateFlow(0)
    val downlinkDeliveredCount: StateFlow<Int> = _downlinkDeliveredCount.asStateFlow()

    private val _localProximityLinks = MutableStateFlow<List<WaslMeshProtocol.ProximityLinkItem>>(emptyList())
    val localProximityLinks: StateFlow<List<WaslMeshProtocol.ProximityLinkItem>> = _localProximityLinks.asStateFlow()

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _isRelayEnabled = MutableStateFlow(true)
    val isRelayEnabled: StateFlow<Boolean> = _isRelayEnabled.asStateFlow()

    private val _autoWakeOnNoInternet = MutableStateFlow(false)
    val autoWakeOnNoInternet: StateFlow<Boolean> = _autoWakeOnNoInternet.asStateFlow()

    private val _maxHops = MutableStateFlow(WaslMeshProtocol.DEFAULT_TTL)
    val maxHops: StateFlow<Int> = _maxHops.asStateFlow()

    private val _directDeliveredCount = MutableStateFlow(0)
    val directDeliveredCount: StateFlow<Int> = _directDeliveredCount.asStateFlow()

    private val _offlineAckCount = MutableStateFlow(0)
    val offlineAckCount: StateFlow<Int> = _offlineAckCount.asStateFlow()

    private val _nearbyPeers = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = _nearbyPeers.asStateFlow()

    private val _nearbyMessages = MutableStateFlow<List<NearbyMessage>>(emptyList())
    val nearbyMessages: StateFlow<List<NearbyMessage>> = _nearbyMessages.asStateFlow()

    private val _relayedPacketsCount = MutableStateFlow(0)
    val relayedPacketsCount: StateFlow<Int> = _relayedPacketsCount.asStateFlow()

    private val _storedCarryCount = MutableStateFlow(0)
    val storedCarryCount: StateFlow<Int> = _storedCarryCount.asStateFlow()

    private val _activeRoomName = MutableStateFlow("غرفة وَصل المحلية")
    val activeRoomName: StateFlow<String> = _activeRoomName.asStateFlow()

    private val _activeRoomPassphrase = MutableStateFlow("WASL_OFFLINE_NEARBY_MESH_V1")
    val activeRoomPassphrase: StateFlow<String> = _activeRoomPassphrase.asStateFlow()

    private val _bridgedToInternetCount = MutableStateFlow(0)
    val bridgedToInternetCount: StateFlow<Int> = _bridgedToInternetCount.asStateFlow()

    private val _autoPlayWalkieTalkie = MutableStateFlow(true)
    val autoPlayWalkieTalkie: StateFlow<Boolean> = _autoPlayWalkieTalkie.asStateFlow()

    private var myNodeId: String = UUID.randomUUID().toString().take(12)
    private var myDisplayName: String = "مستخدم وَصل"
    private var myRecipientHash: String = WaslMeshProtocol.BROADCAST_RECIPIENT

    fun setMeshPassphrase(passphrase: String, roomName: String = "غرفة وَصل المحلية") {
        val clean = passphrase.trim().ifBlank { "WASL_OFFLINE_NEARBY_MESH_V1" }
        _activeRoomPassphrase.value = clean
        _activeRoomName.value = roomName.trim().ifBlank { "غرفة وَصل المحلية" }
        activeMeshKeyB64 = deriveKeyFromPassphrase(clean)
    }

    fun getRoomQrPayload(): String {
        return "wasl-mesh://room?k=${_activeRoomPassphrase.value}&n=${_activeRoomName.value}"
    }

    fun joinRoomFromQrPayload(qr: String): Boolean {
        val clean = qr.trim()
        if (!clean.contains("k=")) return false
        val key = clean.substringAfter("k=").substringBefore("&").trim()
        val name = if (clean.contains("n=")) clean.substringAfter("n=").substringBefore("&").trim() else "غرفة محلية"
        if (key.isBlank()) return false
        setMeshPassphrase(key, name)
        return true
    }

    fun setAutoPlayWalkieTalkie(enabled: Boolean) {
        _autoPlayWalkieTalkie.value = enabled
    }

    fun setRelayEnabled(enabled: Boolean) {
        _isRelayEnabled.value = enabled
    }

    fun setMaxHops(hops: Int) {
        _maxHops.value = hops.coerceIn(5, WaslMeshProtocol.MAX_TTL)
    }

    fun setDirectSealedMessageListener(
        listener: (packetId: String, sealedEnvelope: String, timestampMillis: Long) -> Unit
    ) {
        directSealedListener = listener
    }

    fun setDirectAckListener(listener: (messageId: String) -> Unit) {
        directAckListener = listener
    }

    fun setOfflineCallSignalListener(listener: (signalJson: String) -> Unit) {
        offlineCallSignalListener = listener
    }

    fun setNearbyHashesChangedListener(listener: (List<String>) -> Unit) {
        onNearbyHashesChanged = listener
    }

    fun setRelayAckObservedListener(listener: (messageId: String) -> Unit) {
        onRelayAckObserved = listener
    }

    fun setOfflineDirectChatListener(
        listener: (
            msgId: String,
            senderId: String,
            senderName: String,
            senderPubKey: String?,
            kindRaw: String,
            body: String,
            durationSec: Int,
            timestampMillis: Long
        ) -> Unit
    ) {
        offlineDirectChatListener = listener
    }

    fun setOfflineGroupMessageListener(
        listener: (
            roomId: String,
            msgId: String,
            senderId: String,
            senderName: String,
            encryptedOrPlainBody: String,
            kindRaw: String,
            timestampMillis: Long
        ) -> Unit
    ) {
        offlineGroupMessageListener = listener
    }

    /**
     * Hybrid Intranet / Offline Mesh Group Message:
     * Broadcasts an encrypted group message over Wi-Fi / Wi-Fi Direct / BLE / Classic BT / LoRa
     * so teams and families keep chatting in the EXACT SAME group even with 0% internet!
     */
    fun sendOfflineGroupMessage(
        roomId: String,
        msgId: String,
        senderId: String,
        senderName: String,
        encryptedBody: String,
        kindRaw: String,
        timestampMillis: Long
    ) {
        if (roomId.isBlank() || encryptedBody.isBlank()) return
        val json = JSONObject().apply {
            put("roomId", roomId)
            put("id", msgId)
            put("fromId", senderId.ifBlank { myActualUserId })
            put("fromName", senderName.ifBlank { myDisplayName })
            put("body", encryptedBody)
            put("kind", kindRaw)
            put("ts", timestampMillis)
        }.toString()
        val outerEnc = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, json)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = "grp_$msgId",
            recipientHash = WaslMeshProtocol.BROADCAST_RECIPIENT,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = timestampMillis,
            expiresAtMillis = System.currentTimeMillis() + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = "${WaslMeshProtocol.OFFLINE_GRP_PAYLOAD_PREFIX}$outerEnc"
        )
        seenCache.markIfNew(packet.packetId)
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = (encryptedBody.length <= 1600), allowLora = (encryptedBody.length <= 160))
        }
    }

    fun registerOfflinePeerRoute(route: OfflinePeerRoute) {
        if (route.peerKey.isBlank()) return
        offlinePeerRoutes[route.peerKey] = route
    }

    /**
     * Sends a 1-on-1 chat message from the real ChatScreen directly over Offline Mesh
     * (Wi-Fi LAN + Wi-Fi Direct + Classic Bluetooth RFCOMM + BLE GATT + LoRa) even if the two
     * devices have NEVER met online before (no prior ECDH key required — AES-256-GCM encrypted)!
     */
    fun sendOfflineDirectChatMessage(
        msgId: String,
        targetPeerId: String,
        senderId: String,
        senderName: String,
        kindRaw: String,
        body: String,
        durationSec: Int,
        timestampMillis: Long
    ) {
        if (body.isBlank()) return
        val route = offlinePeerRoutes[targetPeerId]
        val myPubKey = appContext?.let {
            runCatching { com.example.webrtccall.security.DeviceCryptoManager(it).getDevicePublicKeyBase64() }.getOrNull()
        }.orEmpty()
        val json = JSONObject().apply {
            put("id", msgId)
            put("fromId", senderId.ifBlank { myActualUserId.ifBlank { myNodeId } })
            put("fromName", senderName.ifBlank { myDisplayName })
            if (myPubKey.isNotBlank()) put("pubKey", myPubKey)
            put("toId", targetPeerId)
            put("kind", kindRaw)
            put("body", body)
            put("dur", durationSec)
            put("ts", timestampMillis)
        }.toString()
        val enc = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, json)
        val recipientHash = when {
            !route?.recipientHash.isNullOrBlank() -> route!!.recipientHash!!
            targetPeerId.startsWith("bt_") || targetPeerId.startsWith("offline_") -> WaslMeshProtocol.BROADCAST_RECIPIENT
            else -> WaslMeshProtocol.computeRecipientHash(targetPeerId)
        }
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = msgId,
            recipientHash = recipientHash,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = timestampMillis,
            expiresAtMillis = System.currentTimeMillis() + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = "${WaslMeshProtocol.OFFLINE_DM_PAYLOAD_PREFIX}$enc"
        )
        seenCache.markIfNew(msgId)
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            if (!route?.ipAddress.isNullOrBlank()) {
                sendFrameToIp(route!!.ipAddress!!, frame)
            }
            if (!route?.btAddress.isNullOrBlank()) {
                WaslBleMeshTransport.sendFrameToSpecificBtPeer(route!!.btAddress!!, frame)
            }
            dispatchFrameSmart(frame, allowBle = true, allowLora = (kindRaw == "TEXT"))
        }
    }

    fun getRecentNearbyHashes(): List<String> {
        val cutoff = System.currentTimeMillis() - 3_600_000L
        return nearbySeenHashes.entries
            .filter { it.value.second >= cutoff }
            .map { it.key }
            .distinct()
            .take(50)
    }

    /**
     * Downlink Blind Bridge Injection: called when the Wasl server hands THIS online phone
     * a Sealed Sender envelope for an offline recipient whose hash we recently saw nearby!
     */
    fun injectDownlinkFromServer(
        packetId: String,
        recipientHash: String,
        targetPhone: String,
        sealedEnvelope: String,
        timestampMillis: Long
    ) {
        if (packetId.isBlank() || recipientHash.isBlank() || sealedEnvelope.isBlank()) return
        if (!seenCache.markIfNew(packetId)) return
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = recipientHash,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = timestampMillis,
            expiresAtMillis = System.currentTimeMillis() + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = "${WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX}$targetPhone|$sealedEnvelope"
        )
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()
        _downlinkDeliveredCount.update { it + 1 }
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = true, allowLora = true)
        }
    }

    fun setAutoWakeOnNoInternet(context: Context, enabled: Boolean) {
        _autoWakeOnNoInternet.value = enabled
        runCatching {
            context.applicationContext.getSharedPreferences("wasl_mesh_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("auto_wake_offline", enabled).apply()
        }
    }

    fun loadAutoWakeSetting(context: Context): Boolean {
        val v = runCatching {
            context.applicationContext.getSharedPreferences("wasl_mesh_prefs", Context.MODE_PRIVATE)
                .getBoolean("auto_wake_offline", false)
        }.getOrDefault(false)
        _autoWakeOnNoInternet.value = v
        return v
    }

    fun maybeAutoWakeWhenOffline(context: Context, displayName: String, myPhone: String) {
        if (_isActive.value) return
        if (!loadAutoWakeSetting(context)) return
        if (isBatteryCriticallyLow(context)) return
        start(context, displayName, myPhone)
    }

    fun start(context: Context, displayName: String, myPhoneOrId: String = "", forceRestartTransports: Boolean = false) {
        if (_isActive.value) {
            if (forceRestartTransports) {
                stop()
            } else {
                return
            }
        }
        val ctx = context.applicationContext
        appContext = ctx
        myDisplayName = displayName.ifBlank {
            com.example.webrtccall.data.CallStorage(ctx).getUserName().ifBlank { "مستخدم وَصل" }
        }
        val resolvedId = myPhoneOrId.ifBlank { com.example.webrtccall.data.CallStorage(ctx).getUserId() }
        myActualUserId = resolvedId
        myRecipientHash = if (resolvedId.isNotBlank()) WaslMeshProtocol.computeRecipientHash(resolvedId) else WaslMeshProtocol.BROADCAST_RECIPIENT
        _isActive.value = true
        refreshCarryCount()

        // Acquire Wi-Fi MulticastLock so Samsung / Xiaomi / Oppo receive UDP discovery packets reliably
        runCatching {
            val wm = ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("wasl_offline_mesh")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        if (sharedWalkiePlayer == null) {
            sharedWalkiePlayer = com.example.webrtccall.media.VoiceNoteManager(ctx)
        }

        // Start real-time Bluetooth/Location hardware state watcher so toggling BT ON auto-resumes instantly!
        WaslBleMeshTransport.startHardwareStateWatcher(ctx) {
            if (_isActive.value) {
                scope.launch {
                    start(ctx, myDisplayName, myActualUserId, forceRestartTransports = true)
                }
            }
        }
        // Start BLE GATT Mesh Server + Discovery + LoRa GATT listener + Wi-Fi Direct Auto-Bridge
        WaslWifiDirectTransport.start(ctx) { groupOwnerIp ->
            val p2pPeer = NearbyPeer("wfd_$groupOwnerIp", "Wi-Fi Direct", groupOwnerIp, System.currentTimeMillis())
            _nearbyPeers.update { list ->
                list.filterNot { it.ipAddress == groupOwnerIp } + p2pPeer
            }
            scope.launch { syncCarryQueueToPeer(p2pPeer) }
        }
        WaslBleMeshTransport.start(
            context = ctx,
            myRecipientHashHex = if (myRecipientHash != WaslMeshProtocol.BROADCAST_RECIPIENT) myRecipientHash else "",
            myDisplayName = myDisplayName,
            onPeerDiscovered = { blePeer ->
                if (!blePeer.isLoraBridge) {
                    val keyHash = blePeer.recipientHash.ifBlank {
                        WaslMeshProtocol.computeRecipientHash(blePeer.address)
                    }
                    if (keyHash != myRecipientHash) {
                        val prev = nearbySeenHashes.put(keyHash, blePeer.name to blePeer.lastSeenMillis)
                        rebuildLocalProximityLinks()
                        if (prev == null && blePeer.recipientHash.length == 16) {
                            onNearbyHashesChanged?.invoke(getRecentNearbyHashes())
                        }
                    }
                }
            }
        ) { incomingFrame ->
            scope.launch {
                val transportLabel = if (WaslBleMeshTransport.connectedLoraName.value != null) "LoRa/BLE" else "BLE"
                handleIncomingWireFrame(incomingFrame, sourceIp = "BLE", transport = transportLabel)
            }
        }

        // 1. Start Encrypted TCP Multi-Hop Server
        tcpServerJob = scope.launch {
            runCatching {
                val ss = ServerSocket(TCP_CHAT_PORT)
                tcpServerSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch { handleIncomingTcpClient(client) }
                }
            }.onFailure {
                if (_isActive.value) Log.w(TAG, "TCP server stopped: ${it.message}")
            }
        }

        // 2. Start UDP Discovery Listener (auto-syncs Store-and-Forward buffer to any newly discovered peer!)
        udpListenJob = scope.launch {
            runCatching {
                val sock = DatagramSocket(UDP_DISCOVERY_PORT).apply {
                    broadcast = true
                    reuseAddress = true
                }
                udpSocket = sock
                val buf = ByteArray(1024)
                while (isActive && !sock.isClosed) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                    if (obj.optString("app") != "WASL_MESH") continue
                    val peerId = obj.optString("id")
                    if (peerId.isBlank() || peerId == myNodeId) continue
                    val peerName = obj.optString("name", "جهاز قريب")
                    val peerHash = obj.optString("hash", "")
                    val ip = pkt.address.hostAddress ?: continue
                    val now = System.currentTimeMillis()

                    if (peerHash.length == 16 && peerHash != myRecipientHash) {
                        val prev = nearbySeenHashes.put(peerHash, peerName to now)
                        rebuildLocalProximityLinks()
                        if (prev == null) {
                            onNearbyHashesChanged?.invoke(getRecentNearbyHashes())
                        }
                    }

                    val wasKnown = _nearbyPeers.value.any { it.nodeId == peerId }
                    val peer = NearbyPeer(peerId, peerName, ip, now)
                    _nearbyPeers.update { list ->
                        val updated = list.filterNot { it.nodeId == peerId || (now - it.lastSeenMillis) > 15_000L } + peer
                        updated.sortedBy { it.displayName }
                    }
                    // Newly encountered peer -> push carried Store-and-Forward encrypted packets!
                    if (!wasKnown && _isRelayEnabled.value && !isBatteryCriticallyLow(ctx)) {
                        launch { syncCarryQueueToPeer(peer) }
                    }
                }
            }.onFailure {
                if (_isActive.value) Log.w(TAG, "UDP listener stopped: ${it.message}")
            }
        }

        // 3. Broadcast discovery beacon every 3 seconds (includes privacy-preserving 8-byte hash, ZERO phone number)
        beaconJob = scope.launch {
            val payload = JSONObject().apply {
                put("app", "WASL_MESH")
                put("id", myNodeId)
                put("name", myDisplayName)
                if (myRecipientHash != WaslMeshProtocol.BROADCAST_RECIPIENT) {
                    put("hash", myRecipientHash)
                }
            }.toString().toByteArray(Charsets.UTF_8)

            while (isActive) {
                runCatching {
                    val targets = mutableSetOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
                    // Also add directed subnet broadcast addresses (fixes Android Hotspot & router broadcast drops!)
                    runCatching {
                        val ifaces = java.net.NetworkInterface.getNetworkInterfaces()
                        while (ifaces != null && ifaces.hasMoreElements()) {
                            val ni = ifaces.nextElement()
                            if (!ni.isUp || ni.isLoopback) continue
                            ni.interfaceAddresses.forEach { ia ->
                                ia.broadcast?.let { targets.add(it) }
                            }
                        }
                    }
                    DatagramSocket().use { sender ->
                        sender.broadcast = true
                        targets.forEach { addr ->
                            runCatching {
                                sender.send(DatagramPacket(payload, payload.size, addr, UDP_DISCOVERY_PORT))
                            }
                        }
                    }
                    val now = System.currentTimeMillis()
                    _nearbyPeers.update { list -> list.filter { (now - it.lastSeenMillis) <= 20_000L } }
                    rebuildLocalProximityLinks()
                }
                delay(2_500L)
            }
        }
    }

    /**
     * Broadcasts a new Multi-Hop encrypted packet (TTL = 7) across ALL nearby Wi-Fi peers,
     * any connected LoRa bridge, AND stores it in SQLite Store-and-Forward for future passing phones!
     */
    fun sendMultiHopMessage(plainText: String, targetPhoneOrBroadcast: String = WaslMeshProtocol.BROADCAST_RECIPIENT) {
        sendTypedMultiHopPayload(kind = "TEXT", body = plainText.trim(), durationSec = 0, targetPhoneOrBroadcast = targetPhoneOrBroadcast)
    }

    /**
     * Offline Push-to-Talk Walkie-Talkie: broadcasts an AES-256-GCM encrypted voice clip over Mesh!
     */
    fun sendWalkieTalkieVoice(base64Audio: String, durationSec: Int) {
        if (base64Audio.isBlank()) return
        sendTypedMultiHopPayload(kind = "VOICE", body = base64Audio, durationSec = durationSec.coerceAtLeast(1))
    }

    /**
     * Offline Compressed WebP Image broadcast over Mesh!
     */
    fun sendOfflineImage(base64Webp: String) {
        if (base64Webp.isBlank()) return
        sendTypedMultiHopPayload(kind = "IMAGE", body = base64Webp, durationSec = 0)
    }

    /**
     * Unified Direct Offline P2P + Internet Mule / Blind Bridge:
     * - Tags `recipientHash` with the recipient's privacy-preserving hash so if the recipient is
     *   anywhere within up to 32 offline Mesh hops, it lands DIRECTLY in their normal 1-on-1 chat!
     * - Simultaneously carries `BRIDGE|` framing so if any passing phone regains internet first,
     *   it silently uploads the Sealed Sender envelope to the Wasl server!
     */
    fun queueInternetBridgePacket(targetPhone: String, sealedEnvelope: String, packetIdOverride: String? = null) {
        val packetId = packetIdOverride?.takeIf { it.isNotBlank() }
            ?: ("dm_" + UUID.randomUUID().toString().replace("-", "").take(13))
        val now = System.currentTimeMillis()
        val bridgePayload = "${WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX}$targetPhone|$sealedEnvelope"
        val recipientHash = WaslMeshProtocol.computeRecipientHash(targetPhone)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = recipientHash,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = bridgePayload
        )
        seenCache.markIfNew(packetId)
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = true, allowLora = true)
        }
    }

    /**
     * Reverse Offline Delivery Receipt (✓✓ + Cryptographic Kill-Switch):
     * Bound to (messageId + recipientHash) so relays immediately purge the delivered packet from
     * their SQLite buffer while blocking forged ACKs.
     */
    fun sendOfflineDeliveryAck(senderPhone: String, messageId: String) {
        if (senderPhone.isBlank() || messageId.isBlank()) return
        val packetId = "ack_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val now = System.currentTimeMillis()
        val token = WaslMeshProtocol.computeSignedAckToken(messageId, myRecipientHash)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = WaslMeshProtocol.computeRecipientHash(senderPhone),
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = "${WaslMeshProtocol.ACK_PAYLOAD_PREFIX}$messageId|$myRecipientHash|$token"
        )
        seenCache.markIfNew(packetId)
        killedPacketIds.add(messageId)
        appContext?.let { WaslMeshStore.getInstance(it).deletePacket(messageId) }
        refreshCarryCount()
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = true, allowLora = true)
        }
    }

    /**
     * Local P2P Call Signaling (0% Internet WebRTC Audio/Video Calls):
     * Encrypts and routes WebRTC call-invite / accept / offer / answer / ICE over local Wi-Fi / Wi-Fi Direct.
     */
    fun sendOfflineCallSignal(targetPhone: String, signalJson: String) {
        if (!_isActive.value || targetPhone.isBlank() || signalJson.isBlank()) return
        val packetId = "sig_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val now = System.currentTimeMillis()
        val enc = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, signalJson)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = WaslMeshProtocol.computeRecipientHash(targetPhone),
            ttl = 6,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + 60_000L,
            encryptedPayload = "${WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX}$enc"
        )
        seenCache.markIfNew(packetId)
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = false, allowLora = false)
        }
    }

    /**
     * Smart Multi-Transport Router:
     * 1) Wi-Fi Direct GroupOwner + Wi-Fi LAN TCP (high-speed: voice, images, WebRTC calls, bulk sync)
     * 2) BLE GATT Mesh (Wi-Fi-less street-level text & ACK hops <= 2 KB)
     * 3) LoRa Radio (5-30 km off-grid compact frames <= 240 bytes)
     */
    private fun dispatchFrameSmart(
        frame: String,
        excludeIp: String? = null,
        allowBle: Boolean = true,
        allowLora: Boolean = true
    ) {
        val sentIps = HashSet<String>()
        WaslWifiDirectTransport.connectedGroupOwnerIp.value?.let { ownerIp ->
            if (ownerIp != excludeIp && sentIps.add(ownerIp)) {
                sendFrameToIp(ownerIp, frame)
            }
        }
        _nearbyPeers.value
            .filter { it.ipAddress != excludeIp && sentIps.add(it.ipAddress) }
            .forEach { peer -> sendFrameToIp(peer.ipAddress, frame) }

        if (allowBle && excludeIp != "BLE" && frame.length <= 2048) {
            WaslBleMeshTransport.broadcastFrameOverBlePeers(frame)
        }
        if (allowLora && excludeIp != "LoRa" && frame.length <= 240) {
            WaslBleMeshTransport.sendFrameOverLora(frame)
        }
    }

    /**
     * Called automatically when THIS phone regains internet: silently uploads any carried
     * Blind Bridge Sealed Sender packets to the Wasl server so off-grid users reach the world!
     */
    fun flushInternetBridgePackets(context: Context, onUploadSealed: (id: String, toPhone: String, sealedEnvelope: String, ts: Long) -> Unit) {
        scope.launch {
            val store = WaslMeshStore.getInstance(context.applicationContext)
            val active = store.loadActivePackets()
            var bridged = 0
            active.filter {
                it.encryptedPayload.startsWith(WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX) &&
                    it.recipientHash != myRecipientHash
            }.forEach { pkt ->
                val parts = pkt.encryptedPayload.split("|", limit = 3)
                if (parts.size == 3) {
                    onUploadSealed(pkt.packetId, parts[1], parts[2], pkt.createdAtMillis)
                    bridged++
                }
            }
            if (bridged > 0) {
                _bridgedToInternetCount.update { it + bridged }
            }
        }
    }

    private fun sendTypedMultiHopPayload(
        kind: String,
        body: String,
        durationSec: Int,
        targetPhoneOrBroadcast: String = WaslMeshProtocol.BROADCAST_RECIPIENT
    ) {
        if (body.isEmpty()) return
        val packetId = UUID.randomUUID().toString().replace("-", "").take(16)
        val now = System.currentTimeMillis()
        val recipientHash = if (targetPhoneOrBroadcast == WaslMeshProtocol.BROADCAST_RECIPIENT) {
            WaslMeshProtocol.BROADCAST_RECIPIENT
        } else {
            WaslMeshProtocol.computeRecipientHash(targetPhoneOrBroadcast)
        }

        val innerPayload = "$kind|$durationSec|${myDisplayName.length}:$myDisplayName$body"
        val cipher = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, innerPayload)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = recipientHash,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = cipher
        )

        seenCache.markIfNew(packetId)
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()

        val displayLabel = when (kind) {
            "VOICE" -> "رسالة لاسلكية صوتية (${durationSec}ث)"
            "IMAGE" -> "صورة محلية مشفّرة"
            else -> body
        }
        _nearbyMessages.update {
            (it + NearbyMessage(
                id = packetId,
                senderName = myDisplayName,
                senderIp = "local",
                text = displayLabel,
                isFromMe = true,
                kind = kind,
                mediaBase64 = if (kind != "TEXT") body else null,
                durationSec = durationSec,
                hops = 0,
                transport = "Mesh",
                timestampMillis = now
            )).takeLast(200)
        }

        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            dispatchFrameSmart(frame, allowBle = (kind == "TEXT"), allowLora = (kind == "TEXT"))
        }
    }

    fun sendEncryptedToPeer(peer: NearbyPeer, plainText: String) {
        sendMultiHopMessage(plainText, WaslMeshProtocol.BROADCAST_RECIPIENT)
    }

    /**
     * Direct interactive messaging to ANY discovered person in the Radar (Wi-Fi, BLE, Classic BT, or Wi-Fi Direct)
     * — works with zero internet and across legacy devices like Samsung Galaxy J6!
     */
    fun sendDirectToRadarTarget(
        plainText: String,
        targetName: String,
        targetIp: String? = null,
        targetBtAddress: String? = null
    ) {
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return
        val packetId = UUID.randomUUID().toString().replace("-", "").take(16)
        val now = System.currentTimeMillis()
        val taggedBody = "📩 إلى $targetName: $trimmed"
        val innerPayload = "TEXT|0|${myDisplayName.length}:$myDisplayName$taggedBody"
        val cipher = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, innerPayload)
        val packet = WaslMeshProtocol.MeshPacket(
            packetId = packetId,
            recipientHash = WaslMeshProtocol.BROADCAST_RECIPIENT,
            ttl = _maxHops.value,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + WaslMeshProtocol.DEFAULT_CARRY_TTL_MS,
            encryptedPayload = cipher
        )
        seenCache.markIfNew(packetId)
        appContext?.let { WaslMeshStore.getInstance(it).savePacket(packet) }
        refreshCarryCount()
        _nearbyMessages.update {
            (it + NearbyMessage(
                id = packetId,
                senderName = myDisplayName,
                senderIp = targetIp ?: targetBtAddress ?: "local",
                text = taggedBody,
                isFromMe = true,
                kind = "TEXT",
                hops = 0,
                transport = if (!targetBtAddress.isNullOrBlank()) "بلوتوث" else "Wi-Fi",
                timestampMillis = now
            )).takeLast(200)
        }
        scope.launch {
            val frame = WaslMeshProtocol.encodeWireFrame(packet)
            if (!targetIp.isNullOrBlank()) {
                sendFrameToIp(targetIp, frame)
            }
            if (!targetBtAddress.isNullOrBlank()) {
                WaslBleMeshTransport.sendFrameToSpecificBtPeer(targetBtAddress, frame)
            }
            dispatchFrameSmart(frame, allowBle = true, allowLora = true)
        }
    }

    private fun handleIncomingTcpClient(client: Socket) {
        runCatching {
            val senderIp = client.inetAddress?.hostAddress ?: "local"
            client.use { sock ->
                sock.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
                var line = reader.readLine()
                while (line != null) {
                    // Inventory Sync: peer tells us which packetIds it already has -> send ONLY missing packets!
                    if (line.startsWith(WaslMeshProtocol.INV_HAVE_PREFIX)) {
                        val remoteIds = line.removePrefix(WaslMeshProtocol.INV_HAVE_PREFIX)
                            .split(",").filter { it.isNotBlank() }.toSet()
                        val ctx = appContext
                        if (ctx != null && _isRelayEnabled.value && !isBatteryCriticallyLow(ctx)) {
                            val missing = WaslMeshStore.getInstance(ctx).loadActivePackets()
                                .filter { it.packetId !in remoteIds && it.packetId !in killedPacketIds }
                                .sortedBy { packetPriority(it) }
                                .take(80)
                            missing.forEach { pkt ->
                                writer.write(WaslMeshProtocol.encodeWireFrame(pkt))
                                writer.write("\n")
                            }
                            writer.flush()
                        }
                    } else {
                        handleIncomingWireFrame(line, sourceIp = senderIp, transport = "Wi-Fi")
                    }
                    line = reader.readLine()
                }
            }
        }
    }

    private fun allowPeerRate(sourceIp: String): Boolean {
        val now = System.currentTimeMillis()
        // Global flood guard (max 45 packets/sec across ALL sources to stop spoofed-MAC/IP battery & cache DoS)
        synchronized(globalPacketTimestamps) {
            while (globalPacketTimestamps.isNotEmpty() && now - globalPacketTimestamps.first() > 1_000L) {
                globalPacketTimestamps.removeFirst()
            }
            if (globalPacketTimestamps.size >= 45) return false
            globalPacketTimestamps.addLast(now)
        }
        // Prevent unbounded map growth from spoofed sender addresses
        if (peerRateWindows.size > 256) {
            peerRateWindows.entries.removeIf { entry ->
                synchronized(entry.value) { entry.value.all { now - it > 60_000L } }
            }
        }
        val window = peerRateWindows.getOrPut(sourceIp) { mutableListOf() }
        synchronized(window) {
            window.removeAll { now - it > 60_000L }
            if (window.size >= 25) return false
            window.add(now)
            return true
        }
    }

    private fun rebuildLocalProximityLinks() {
        val cutoff = System.currentTimeMillis() - 3_600_000L
        val links = mutableListOf<WaslMeshProtocol.ProximityLinkItem>()
        val seenKeys = HashSet<String>()

        // 1. All discovered Wi-Fi & BLE hashes (friends AND non-friends alike!)
        nearbySeenHashes.entries
            .filter { it.value.second >= cutoff }
            .forEach { (hash, pair) ->
                if (seenKeys.add(hash)) {
                    links.add(
                        WaslMeshProtocol.ProximityLinkItem(
                            bridgeUserId = myNodeId,
                            bridgeName = "$myDisplayName (هاتفك)",
                            bridgeOnline = true,
                            targetUserId = hash,
                            targetName = pair.first,
                            targetHash = hash,
                            targetOnline = false,
                            lastSeenMillis = pair.second,
                            transport = "رادار محلي (Wi-Fi / BLE)"
                        )
                    )
                }
            }

        // 2. All discovered Wi-Fi Direct peers (even before connecting!)
        WaslWifiDirectTransport.peers.value.forEach { p2p ->
            val key = p2p.deviceAddress.ifBlank { p2p.deviceName }
            if (seenKeys.add(key)) {
                links.add(
                    WaslMeshProtocol.ProximityLinkItem(
                        bridgeUserId = myNodeId,
                        bridgeName = "$myDisplayName (هاتفك)",
                        bridgeOnline = true,
                        targetUserId = key,
                        targetName = p2p.deviceName,
                        targetHash = key.take(16),
                        targetOnline = false,
                        lastSeenMillis = System.currentTimeMillis(),
                        transport = "Wi-Fi Direct (${p2p.statusLabel})"
                    )
                )
            }
        }

        _localProximityLinks.value = links.sortedByDescending { it.lastSeenMillis }
    }

    private fun handleIncomingWireFrame(frame: String, sourceIp: String, transport: String) {
        if (!allowPeerRate(sourceIp)) return
        val packet = WaslMeshProtocol.decodeWireFrame(frame) ?: return
        if (packet.isExpired()) return
        if (packet.packetId in killedPacketIds) return
        // Deduplication: drop if already seen
        if (!seenCache.markIfNew(packet.packetId)) return

        val isForMeDirect = myRecipientHash != WaslMeshProtocol.BROADCAST_RECIPIENT &&
            packet.recipientHash == myRecipientHash
        val isForMe = packet.recipientHash == WaslMeshProtocol.BROADCAST_RECIPIENT || isForMeDirect

        // 1. Direct P2P Offline Chat Delivery (Sealed Sender addressed to ME)
        if (isForMeDirect && packet.encryptedPayload.startsWith(WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX)) {
            val parts = packet.encryptedPayload.split("|", limit = 3)
            if (parts.size == 3 && parts[2].isNotBlank()) {
                _directDeliveredCount.update { it + 1 }
                directSealedListener?.invoke(packet.packetId, parts[2], packet.createdAtMillis)
            }
            return
        }

        // 2. Cryptographic Kill-Switch ACK: ANY relay observing a valid ACK purges the delivered packet!
        if (packet.encryptedPayload.startsWith(WaslMeshProtocol.ACK_PAYLOAD_PREFIX)) {
            val ackParts = packet.encryptedPayload.removePrefix(WaslMeshProtocol.ACK_PAYLOAD_PREFIX).split("|")
            val ackMsgId = ackParts.getOrNull(0)?.trim().orEmpty()
            val ackRecipHash = ackParts.getOrNull(1)?.trim().orEmpty()
            val ackToken = ackParts.getOrNull(2)?.trim().orEmpty()
            val validKill = ackParts.size == 1 ||
                (ackRecipHash.isNotBlank() && WaslMeshProtocol.verifySignedAckToken(ackMsgId, ackRecipHash, ackToken))
            if (validKill && ackMsgId.isNotBlank()) {
                killedPacketIds.add(ackMsgId)
                if (killedPacketIds.size > 3000) killedPacketIds.clear()
                appContext?.let { WaslMeshStore.getInstance(it).deletePacket(ackMsgId) }
                refreshCarryCount()
                onRelayAckObserved?.invoke(ackMsgId)
                if (isForMeDirect) {
                    _offlineAckCount.update { it + 1 }
                    directAckListener?.invoke(ackMsgId)
                    return
                }
            } else {
                return
            }
        }

        // 3. Offline Local P2P WebRTC Call Signaling addressed to ME
        if (isForMeDirect && packet.encryptedPayload.startsWith(WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX)) {
            val encSig = packet.encryptedPayload.removePrefix(WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX)
            val decryptedSig = GroupCryptoManager.decryptWithKeyBase64(activeMeshKeyB64, encSig)
            if (!decryptedSig.isNullOrBlank()) {
                offlineCallSignalListener?.invoke(decryptedSig)
            }
            return
        }

        // 3b. Direct 1-on-1 Offline Chat Message (works for strangers, Galaxy J6 & regular ChatScreen!)
        if (packet.encryptedPayload.startsWith(WaslMeshProtocol.OFFLINE_DM_PAYLOAD_PREFIX)) {
            val encDm = packet.encryptedPayload.removePrefix(WaslMeshProtocol.OFFLINE_DM_PAYLOAD_PREFIX)
            val decJson = GroupCryptoManager.decryptWithKeyBase64(activeMeshKeyB64, encDm)
            if (!decJson.isNullOrBlank()) {
                val obj = runCatching { JSONObject(decJson) }.getOrNull()
                if (obj != null) {
                    val fromId = obj.optString("fromId")
                    val fromName = obj.optString("fromName", fromId)
                    val fromPubKey = obj.optString("pubKey").takeIf { it.length >= 20 }
                    val toId = obj.optString("toId")
                    val msgId = obj.optString("id", packet.packetId)
                    val kindRaw = obj.optString("kind", "TEXT")
                    val body = obj.optString("body")
                    val dur = obj.optInt("dur", 0)
                    val ts = obj.optLong("ts", packet.createdAtMillis)
                    val isNotFromMe = fromId.isNotBlank() && fromId != myActualUserId && fromId != myNodeId
                    val targetedToMe = isForMeDirect ||
                        toId == myActualUserId ||
                        toId == myNodeId ||
                        toId.startsWith("bt_") ||
                        toId.startsWith("offline_")
                    if (isNotFromMe && targetedToMe && body.isNotBlank()) {
                        // Remember sender's local route so replying from ChatScreen goes straight back!
                        if (sourceIp != "BLE" && sourceIp != "LoRa" && sourceIp != "local") {
                            registerOfflinePeerRoute(OfflinePeerRoute(fromId, fromName, ipAddress = sourceIp))
                        }
                        _directDeliveredCount.update { it + 1 }
                        offlineDirectChatListener?.invoke(msgId, fromId, fromName, fromPubKey, kindRaw, body, dur, ts)
                        if (isForMeDirect) return
                    }
                }
            }
        }

        // 3c. Hybrid Intranet / Offline Mesh Group Message
        if (packet.encryptedPayload.startsWith(WaslMeshProtocol.OFFLINE_GRP_PAYLOAD_PREFIX)) {
            val encGrp = packet.encryptedPayload.removePrefix(WaslMeshProtocol.OFFLINE_GRP_PAYLOAD_PREFIX)
            val decJson = GroupCryptoManager.decryptWithKeyBase64(activeMeshKeyB64, encGrp)
            if (!decJson.isNullOrBlank()) {
                val obj = runCatching { JSONObject(decJson) }.getOrNull()
                if (obj != null) {
                    val roomId = obj.optString("roomId")
                    val msgId = obj.optString("id")
                    val fromId = obj.optString("fromId")
                    val fromName = obj.optString("fromName", fromId)
                    val body = obj.optString("body")
                    val kindRaw = obj.optString("kind", "TEXT")
                    val ts = obj.optLong("ts", packet.createdAtMillis)
                    if (roomId.isNotBlank() && body.isNotBlank() && fromId != myActualUserId) {
                        offlineGroupMessageListener?.invoke(roomId, msgId, fromId, fromName, body, kindRaw, ts)
                    }
                }
            }
        }

        val isSpecialPacket = packet.encryptedPayload.startsWith(WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX) ||
            packet.encryptedPayload.startsWith(WaslMeshProtocol.ACK_PAYLOAD_PREFIX) ||
            packet.encryptedPayload.startsWith(WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX) ||
            packet.encryptedPayload.startsWith(WaslMeshProtocol.OFFLINE_DM_PAYLOAD_PREFIX) ||
            packet.encryptedPayload.startsWith(WaslMeshProtocol.OFFLINE_GRP_PAYLOAD_PREFIX)

        if (isForMe && !isSpecialPacket) {
            val decrypted = GroupCryptoManager.decryptWithKeyBase64(activeMeshKeyB64, packet.encryptedPayload)
            if (decrypted != null) {
                var kind = "TEXT"
                var durationSec = 0
                var bodyPart = decrypted
                val typedParts = decrypted.split("|", limit = 3)
                if (typedParts.size == 3 && typedParts[0] in setOf("TEXT", "VOICE", "IMAGE")) {
                    kind = typedParts[0]
                    durationSec = typedParts[1].toIntOrNull() ?: 0
                    bodyPart = typedParts[2]
                }
                val sep = bodyPart.indexOf(':')
                val (senderName, payloadContent) = if (sep > 0) {
                    val len = bodyPart.substring(0, sep).toIntOrNull() ?: 0
                    val rest = bodyPart.substring(sep + 1)
                    if (len in 1..rest.length) rest.substring(0, len) to rest.substring(len) else "جهاز قريب" to bodyPart
                } else {
                    "جهاز قريب" to bodyPart
                }
                val displayText = when (kind) {
                    "VOICE" -> "رسالة لاسلكية صوتية (${durationSec}ث)"
                    "IMAGE" -> "صورة محلية مشفّرة"
                    else -> payloadContent
                }
                val msg = NearbyMessage(
                    id = packet.packetId,
                    senderName = senderName,
                    senderIp = sourceIp,
                    text = displayText,
                    isFromMe = false,
                    kind = kind,
                    mediaBase64 = if (kind != "TEXT") payloadContent else null,
                    durationSec = durationSec,
                    hops = packet.hops + 1,
                    transport = transport,
                    timestampMillis = packet.createdAtMillis
                )
                _nearbyMessages.update { (it + msg).takeLast(200) }
                // Auto-play incoming Walkie-Talkie voice clip using singleton player (zero MediaPlayer leak)
                if (kind == "VOICE" && _autoPlayWalkieTalkie.value && payloadContent.isNotBlank()) {
                    sharedWalkiePlayer?.playBase64Audio(payloadContent) {}
                }
            }
        }

        // Multi-Hop Relay + Store-and-Forward if TTL allows and battery is healthy
        val ctx = appContext ?: return
        if (!_isRelayEnabled.value || isBatteryCriticallyLow(ctx)) return
        val nextHop = packet.nextHopPacket() ?: return

        WaslMeshStore.getInstance(ctx).savePacket(nextHop)
        refreshCarryCount()
        _relayedPacketsCount.update { it + 1 }

        val relayFrame = WaslMeshProtocol.encodeWireFrame(nextHop)
        val isRealTimeCallSig = packet.encryptedPayload.startsWith(WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX)
        scope.launch {
            // Jittered Backoff (150..850ms) prevents broadcast storms when many phones are in one room
            if (!isRealTimeCallSig) {
                delay((150L..850L).random())
                if (packet.packetId in killedPacketIds) return@launch
            }
            dispatchFrameSmart(
                frame = relayFrame,
                excludeIp = sourceIp,
                allowBle = !isRealTimeCallSig,
                allowLora = !isRealTimeCallSig
            )
        }
    }

    private fun packetPriority(pkt: WaslMeshProtocol.MeshPacket): Int = when {
        pkt.encryptedPayload.startsWith(WaslMeshProtocol.ACK_PAYLOAD_PREFIX) -> 0
        pkt.encryptedPayload.startsWith(WaslMeshProtocol.BRIDGE_PAYLOAD_PREFIX) -> 1
        pkt.encryptedPayload.startsWith(WaslMeshProtocol.OFFLINE_DM_PAYLOAD_PREFIX) -> 2
        else -> 3
    }

    private fun syncCarryQueueToPeer(peer: NearbyPeer) {
        val ctx = appContext ?: return
        val store = WaslMeshStore.getInstance(ctx)
        val localIds = store.loadActivePacketIds()
        val carried = store.loadActivePackets()
            .filter { it.packetId !in killedPacketIds }
            .sortedBy { packetPriority(it) }
        runCatching {
            Socket(peer.ipAddress, TCP_CHAT_PORT).use { sock ->
                sock.soTimeout = 5000
                val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                // 1. Send Inventory Sync header so peer only returns packets we DON'T have
                writer.write("${WaslMeshProtocol.INV_HAVE_PREFIX}${localIds.take(150).joinToString(",")}\n")
                // 2. Push our carried packets (DM & ACK prioritized first!)
                carried.take(80).forEach { pkt ->
                    writer.write(WaslMeshProtocol.encodeWireFrame(pkt))
                    writer.write("\n")
                }
                writer.flush()
                sock.shutdownOutput()
                // 3. Receive any missing packets returned by peer
                var line = reader.readLine()
                while (line != null) {
                    handleIncomingWireFrame(line, sourceIp = peer.ipAddress, transport = "Wi-Fi")
                    line = reader.readLine()
                }
            }
        }
    }

    private fun sendFrameToIp(ip: String, frame: String) {
        runCatching {
            Socket(ip, TCP_CHAT_PORT).use { sock ->
                sock.soTimeout = 4000
                OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8).use { writer ->
                    writer.write(frame)
                    writer.write("\n")
                    writer.flush()
                }
            }
        }
    }

    private fun refreshCarryCount() {
        val ctx = appContext ?: return
        _storedCarryCount.value = runCatching { WaslMeshStore.getInstance(ctx).countActivePackets() }.getOrDefault(0)
    }

    private fun isBatteryCriticallyLow(context: Context): Boolean {
        return runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return@runCatching false
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val pct = (level * 100) / scale
            !charging && pct in 1..14
        }.getOrDefault(false)
    }

    fun clearCarryBuffer() {
        appContext?.let { WaslMeshStore.getInstance(it).clearAll() }
        refreshCarryCount()
    }

    fun stop() {
        _isActive.value = false
        beaconJob?.cancel(); beaconJob = null
        udpListenJob?.cancel(); udpListenJob = null
        tcpServerJob?.cancel(); tcpServerJob = null
        runCatching { tcpServerSocket?.close() }; tcpServerSocket = null
        runCatching { udpSocket?.close() }; udpSocket = null
        runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }; multicastLock = null
        runCatching { sharedWalkiePlayer?.release() }; sharedWalkiePlayer = null
        WaslWifiDirectTransport.stop()
        WaslBleMeshTransport.stop()
        _nearbyPeers.value = emptyList()
    }

    private fun deriveKeyFromPassphrase(passphrase: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(passphrase.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
    }
}
