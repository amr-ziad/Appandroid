package com.example.webrtccall.service

import android.content.Context
import android.util.Log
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
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Zero-Internet Offline Nearby Mesh Engine for Wasl (Wi-Fi LAN / Mobile Hotspot / Wi-Fi Direct).
 * - Automatic UDP Broadcast Peer Discovery on port 48721 (every 3 seconds).
 * - Direct AES-256-GCM Encrypted TCP messaging on port 48722 (ZERO internet, ZERO server!).
 * - Works on Android 6.0 through Android 15 with zero external dependencies.
 */
object OfflineNearbyMeshManager {

    private const val TAG = "OfflineNearbyMesh"
    private const val UDP_DISCOVERY_PORT = 48721
    private const val TCP_CHAT_PORT = 48722

    // Shared local mesh AES-256 key derived deterministically for nearby Wasl handshake (user can also set custom room passphrase)
    @Volatile
    private var activeMeshKeyB64: String = deriveKeyFromPassphrase("WASL_OFFLINE_NEARBY_MESH_V1")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var beaconJob: Job? = null
    private var udpListenJob: Job? = null
    private var tcpServerJob: Job? = null
    private var tcpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _nearbyPeers = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = _nearbyPeers.asStateFlow()

    private val _nearbyMessages = MutableStateFlow<List<NearbyMessage>>(emptyList())
    val nearbyMessages: StateFlow<List<NearbyMessage>> = _nearbyMessages.asStateFlow()

    private var myNodeId: String = UUID.randomUUID().toString().take(12)
    private var myDisplayName: String = "مستخدم وَصل"

    fun setMeshPassphrase(passphrase: String) {
        val clean = passphrase.trim().ifBlank { "WASL_OFFLINE_NEARBY_MESH_V1" }
        activeMeshKeyB64 = deriveKeyFromPassphrase(clean)
    }

    fun start(context: Context, displayName: String) {
        if (_isActive.value) return
        myDisplayName = displayName.ifBlank { "مستخدم وَصل" }
        _isActive.value = true

        // 1. Start Encrypted TCP Server for incoming offline P2P messages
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

        // 2. Start UDP Discovery Listener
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
                    val ip = pkt.address.hostAddress ?: continue
                    val now = System.currentTimeMillis()
                    _nearbyPeers.update { list ->
                        val updated = list.filterNot { it.nodeId == peerId || (now - it.lastSeenMillis) > 15_000L } +
                            NearbyPeer(peerId, peerName, ip, now)
                        updated.sortedBy { it.displayName }
                    }
                }
            }.onFailure {
                if (_isActive.value) Log.w(TAG, "UDP listener stopped: ${it.message}")
            }
        }

        // 3. Broadcast discovery beacon every 3 seconds over local Wi-Fi / Hotspot
        beaconJob = scope.launch {
            val payload = JSONObject().apply {
                put("app", "WASL_MESH")
                put("id", myNodeId)
                put("name", myDisplayName)
            }.toString().toByteArray(Charsets.UTF_8)

            while (isActive) {
                runCatching {
                    DatagramSocket().use { sender ->
                        sender.broadcast = true
                        val pkt = DatagramPacket(
                            payload,
                            payload.size,
                            InetAddress.getByName("255.255.255.255"),
                            UDP_DISCOVERY_PORT
                        )
                        sender.send(pkt)
                    }
                    // Prune stale peers (> 15 seconds)
                    val now = System.currentTimeMillis()
                    _nearbyPeers.update { list -> list.filter { (now - it.lastSeenMillis) <= 15_000L } }
                }
                delay(3_000L)
            }
        }
    }

    fun sendEncryptedToPeer(peer: NearbyPeer, plainText: String) {
        val clean = plainText.trim()
        if (clean.isEmpty()) return
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        _nearbyMessages.update {
            (it + NearbyMessage(msgId, myDisplayName, peer.ipAddress, clean, isFromMe = true, timestampMillis = now)).takeLast(200)
        }
        scope.launch {
            runCatching {
                val enc = GroupCryptoManager.encryptWithKeyBase64(activeMeshKeyB64, clean)
                val envelope = JSONObject().apply {
                    put("id", msgId)
                    put("name", myDisplayName)
                    put("cipher", enc)
                    put("ts", now)
                }.toString()
                Socket(peer.ipAddress, TCP_CHAT_PORT).use { sock ->
                    sock.soTimeout = 5000
                    OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8).use { writer ->
                        writer.write(envelope)
                        writer.write("\n")
                        writer.flush()
                    }
                }
            }.onFailure {
                Log.w(TAG, "Failed to send offline TCP message to ${peer.ipAddress}: ${it.message}")
            }
        }
    }

    private fun handleIncomingTcpClient(client: Socket) {
        runCatching {
            val senderIp = client.inetAddress?.hostAddress ?: "local"
            client.use { sock ->
                sock.soTimeout = 5000
                val line = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8)).readLine() ?: return
                val obj = JSONObject(line)
                val cipher = obj.optString("cipher")
                val plain = GroupCryptoManager.decryptWithKeyBase64(activeMeshKeyB64, cipher) ?: return
                val msg = NearbyMessage(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    senderName = obj.optString("name", "جهاز قريب"),
                    senderIp = senderIp,
                    text = plain,
                    isFromMe = false,
                    timestampMillis = obj.optLong("ts", System.currentTimeMillis())
                )
                _nearbyMessages.update { (it + msg).takeLast(200) }
            }
        }
    }

    fun stop() {
        _isActive.value = false
        beaconJob?.cancel(); beaconJob = null
        udpListenJob?.cancel(); udpListenJob = null
        tcpServerJob?.cancel(); tcpServerJob = null
        runCatching { tcpServerSocket?.close() }; tcpServerSocket = null
        runCatching { udpSocket?.close() }; udpSocket = null
        _nearbyPeers.value = emptyList()
    }

    private fun deriveKeyFromPassphrase(passphrase: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(passphrase.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
    }
}
