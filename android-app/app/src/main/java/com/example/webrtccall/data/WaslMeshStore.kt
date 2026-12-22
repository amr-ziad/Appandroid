package com.example.webrtccall.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.webrtccall.service.WaslMeshProtocol

/**
 * Persistent SQLite Store-and-Forward Relay Buffer for Wasl Multi-Hop Offline Mesh.
 * Carries encrypted packets (max 500, auto-pruned on expiry) while the user walks or drives,
 * forwarding them automatically to any newly discovered Wasl peer without internet.
 */
class WaslMeshStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mesh_relay_packets (
                packet_id TEXT PRIMARY KEY,
                recipient_hash TEXT NOT NULL,
                ttl INTEGER NOT NULL,
                hops INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                encrypted_payload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mesh_exp ON mesh_relay_packets(expires_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun savePacket(packet: WaslMeshProtocol.MeshPacket) {
        if (packet.isExpired()) return
        val cv = ContentValues().apply {
            put("packet_id", packet.packetId)
            put("recipient_hash", packet.recipientHash)
            put("ttl", packet.ttl)
            put("hops", packet.hops)
            put("created_at", packet.createdAtMillis)
            put("expires_at", packet.expiresAtMillis)
            put("encrypted_payload", packet.encryptedPayload)
        }
        writableDatabase.insertWithOnConflict("mesh_relay_packets", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        pruneIfNeeded()
    }

    fun loadActivePackets(nowMillis: Long = System.currentTimeMillis()): List<WaslMeshProtocol.MeshPacket> {
        writableDatabase.delete("mesh_relay_packets", "expires_at <= ?", arrayOf(nowMillis.toString()))
        val out = mutableListOf<WaslMeshProtocol.MeshPacket>()
        readableDatabase.rawQuery(
            "SELECT * FROM mesh_relay_packets WHERE ttl > 0 ORDER BY created_at DESC LIMIT 250",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    WaslMeshProtocol.MeshPacket(
                        packetId = c.getString(c.getColumnIndexOrThrow("packet_id")),
                        recipientHash = c.getString(c.getColumnIndexOrThrow("recipient_hash")),
                        ttl = c.getInt(c.getColumnIndexOrThrow("ttl")),
                        hops = c.getInt(c.getColumnIndexOrThrow("hops")),
                        createdAtMillis = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        expiresAtMillis = c.getLong(c.getColumnIndexOrThrow("expires_at")),
                        encryptedPayload = c.getString(c.getColumnIndexOrThrow("encrypted_payload"))
                    )
                )
            }
        }
        return out
    }

    fun countActivePackets(nowMillis: Long = System.currentTimeMillis()): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM mesh_relay_packets WHERE expires_at > ?",
            arrayOf(nowMillis.toString())
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun deletePacket(packetId: String) {
        if (packetId.isBlank()) return
        writableDatabase.delete("mesh_relay_packets", "packet_id = ?", arrayOf(packetId))
    }

    fun loadActivePacketIds(nowMillis: Long = System.currentTimeMillis()): Set<String> {
        val ids = HashSet<String>()
        readableDatabase.rawQuery(
            "SELECT packet_id FROM mesh_relay_packets WHERE expires_at > ? AND ttl > 0",
            arrayOf(nowMillis.toString())
        ).use { c ->
            while (c.moveToNext()) {
                ids.add(c.getString(0))
            }
        }
        return ids
    }

    fun clearAll() {
        writableDatabase.delete("mesh_relay_packets", null, null)
    }

    private fun pruneIfNeeded() {
        val now = System.currentTimeMillis()
        writableDatabase.delete("mesh_relay_packets", "expires_at <= ?", arrayOf(now.toString()))
        writableDatabase.execSQL(
            """
            DELETE FROM mesh_relay_packets WHERE packet_id NOT IN (
                SELECT packet_id FROM mesh_relay_packets ORDER BY created_at DESC LIMIT 200
            )
            """.trimIndent()
        )
    }

    companion object {
        private const val DB_NAME = "wasl_mesh_relay.db"

        @Volatile
        private var instance: WaslMeshStore? = null

        fun getInstance(context: Context): WaslMeshStore {
            return instance ?: synchronized(this) {
                instance ?: WaslMeshStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
