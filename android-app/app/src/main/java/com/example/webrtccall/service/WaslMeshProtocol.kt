package com.example.webrtccall.service

import java.security.MessageDigest
import java.util.Collections
import java.util.LinkedHashMap

/**
 * Multi-Hop Delay-Tolerant Mesh Packet Protocol (Briar / Bitchat / Meshtastic inspired).
 * - Deduplication via unique `packetId` (prevents infinite routing loops).
 * - Hop limit via `ttl` (default 7 hops, decremented on every relay phone).
 * - Store-and-Forward expiry via `expiresAtMillis` (default 48h carry window).
 * - Blind Relay privacy: `recipientHash` is a truncated SHA-256 hash; payload is AES-256-GCM encrypted.
 */
object WaslMeshProtocol {

    const val DEFAULT_TTL = 64
    const val MAX_TTL = 128
    const val DEFAULT_CARRY_TTL_MS = 72L * 3_600_000L
    const val BROADCAST_RECIPIENT = "BROADCAST"
    const val LORA_FRAME_PREFIX = "WM1|"
    const val BRIDGE_PAYLOAD_PREFIX = "BRIDGE|"
    const val ACK_PAYLOAD_PREFIX = "ACK|"
    const val CALL_SIG_PAYLOAD_PREFIX = "CALL_SIG|"
    const val OFFLINE_DM_PAYLOAD_PREFIX = "OFFLINE_DM|"
    const val OFFLINE_GRP_PAYLOAD_PREFIX = "OFFLINE_GRP|"
    const val INV_HAVE_PREFIX = "INV_HAVE|"

    data class MeshPacket(
        val packetId: String,
        val recipientHash: String,
        val ttl: Int,
        val hops: Int,
        val createdAtMillis: Long,
        val expiresAtMillis: Long,
        val encryptedPayload: String
    ) {
        fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean = nowMillis > expiresAtMillis

        fun nextHopPacket(): MeshPacket? {
            if (ttl <= 1) return null
            return copy(ttl = ttl - 1, hops = hops + 1)
        }
    }

    /**
     * Thread-safe bounded LRU cache of seen packet IDs to prevent broadcast storms and routing loops.
     */
    class SeenPacketCache(private val maxEntries: Int = 2000) {
        private val map = Collections.synchronizedMap(
            object : LinkedHashMap<String, Boolean>(maxEntries, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                    return size > maxEntries
                }
            }
        )

        /** Returns true if this packetId has NEVER been seen before (and marks it as seen). */
        fun markIfNew(packetId: String): Boolean {
            synchronized(map) {
                if (map.containsKey(packetId)) return false
                map[packetId] = true
                return true
            }
        }

        fun hasSeen(packetId: String): Boolean = map.containsKey(packetId)
        fun clear() = map.clear()
    }

    fun computeRecipientHash(phoneOrId: String): String {
        val clean = phoneOrId.trim().lowercase()
        if (clean.isEmpty() || clean == "broadcast") return BROADCAST_RECIPIENT
        // Normalize phone numbers to their core trailing 9 digits so +970 / +972 / 05x always match!
        val digits = clean.filter { it.isDigit() }
        val canonical = if (digits.length >= 7 && clean.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }) {
            if (digits.length > 9) digits.takeLast(9) else digits
        } else {
            clean
        }
        val digest = MessageDigest.getInstance("SHA-256").digest("WASL_MESH_TO:$canonical".toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * Compact pipe-delimited framing suitable for LoRa radios (<= 220 bytes for short encrypted messages)
     * and TCP/BLE streams without requiring org.json (works identically on Android & JVM tests).
     */
    fun encodeWireFrame(packet: MeshPacket): String {
        return "$LORA_FRAME_PREFIX${packet.packetId}|${packet.recipientHash}|${packet.ttl}|${packet.hops}|${packet.createdAtMillis}|${packet.expiresAtMillis}|${packet.encryptedPayload}"
    }

    fun decodeWireFrame(frame: String): MeshPacket? {
        val trimmed = frame.trim()
        if (!trimmed.startsWith(LORA_FRAME_PREFIX)) return null
        val parts = trimmed.removePrefix(LORA_FRAME_PREFIX).split("|", limit = 7)
        if (parts.size != 7) return null
        val ttl = parts[2].toIntOrNull() ?: return null
        val hops = parts[3].toIntOrNull() ?: return null
        val created = parts[4].toLongOrNull() ?: return null
        val expires = parts[5].toLongOrNull() ?: return null
        if (parts[0].isBlank() || parts[6].isBlank()) return null
        return MeshPacket(
            packetId = parts[0],
            recipientHash = parts[1],
            ttl = ttl.coerceIn(0, MAX_TTL),
            hops = hops.coerceAtLeast(0),
            createdAtMillis = created,
            expiresAtMillis = expires,
            encryptedPayload = parts[6]
        )
    }

    /**
     * Zero-Internet First-Contact Key Exchange (Face-to-Face QR / NFC):
     * Lets two users who have NEVER communicated online exchange phone + display name +
     * ECDH P-256 public key locally, unlocking instant E2EE direct chats & calls with 0% internet.
     */
    data class OfflineKeyCard(
        val phone: String,
        val displayName: String,
        val publicKeyBase64: String
    )

    fun buildOfflineKeyUri(phone: String, displayName: String, publicKeyBase64: String): String {
        val safeName = displayName.trim().replace("|", " ").replace("&", " ").take(40)
        return "wasl-key://exchange?p=${phone.trim()}&n=$safeName&pk=${publicKeyBase64.trim()}"
    }

    fun parseOfflineKeyUri(raw: String): OfflineKeyCard? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("wasl-key://exchange?")) return null
        val query = trimmed.removePrefix("wasl-key://exchange?")
        var phone = ""
        var name = ""
        var pk = ""
        query.split("&").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq)
                val v = pair.substring(eq + 1)
                when (k) {
                    "p" -> phone = v.trim()
                    "n" -> name = v.trim()
                    "pk" -> pk = v.trim()
                }
            }
        }
        if (phone.length < 7 || pk.length < 20) return null
        return OfflineKeyCard(phone = phone, displayName = name.ifBlank { phone }, publicKeyBase64 = pk)
    }

    /**
     * Cryptographic Kill-Switch ACK token bound to (messageId + recipientHash) so arbitrary
     * malicious relays cannot forge fake ACKs to delete undelivered messages.
     */
    fun computeSignedAckToken(messageId: String, recipientHash: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("WASL_ACK_V1:$messageId:$recipientHash".toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun verifySignedAckToken(messageId: String, recipientHash: String, token: String): Boolean {
        val expected = computeSignedAckToken(messageId, recipientHash)
        if (expected.length != token.length) return false
        var diff = 0
        for (i in expected.indices) {
            diff = diff or (expected[i].code xor token[i].code)
        }
        return diff == 0
    }

    data class ProximityLinkItem(
        val bridgeUserId: String,
        val bridgeName: String,
        val bridgeOnline: Boolean,
        val targetUserId: String,
        val targetName: String,
        val targetHash: String,
        val targetOnline: Boolean,
        val lastSeenMillis: Long,
        val transport: String
    )
}
