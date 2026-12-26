package com.example.webrtccall.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.security.DeviceCryptoManager

/**
 * High-performance local SQLite message database (zero external dependencies)
 * with AndroidKeyStore AES-256-GCM field-level encryption for message bodies & reply previews.
 */
class WaslLocalDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val crypto = DeviceCryptoManager(context.applicationContext)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS direct_messages (
                id TEXT PRIMARY KEY,
                peer_phone TEXT NOT NULL,
                peer_name TEXT NOT NULL,
                body TEXT NOT NULL,
                is_from_me INTEGER NOT NULL,
                kind TEXT NOT NULL,
                reply_to_id TEXT,
                reply_to_preview TEXT,
                is_edited INTEGER NOT NULL DEFAULT 0,
                is_starred INTEGER NOT NULL DEFAULT 0,
                reaction TEXT,
                expires_at INTEGER,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                timestamp_ms INTEGER NOT NULL,
                is_delivered INTEGER NOT NULL DEFAULT 0,
                is_read INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dm_peer_ts ON direct_messages(peer_phone, timestamp_ms)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dm_ts ON direct_messages(timestamp_ms)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dm_starred ON direct_messages(is_starred, timestamp_ms)")
        createOutboxTable(db)
    }

    private fun createOutboxTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pending_outbox (
                id TEXT PRIMARY KEY,
                peer_phone TEXT NOT NULL,
                body TEXT NOT NULL,
                kind TEXT NOT NULL,
                reply_to_id TEXT,
                reply_to_preview TEXT,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                expires_at INTEGER,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE direct_messages ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0") }
        }
        if (oldVersion < 3) {
            createOutboxTable(db)
        }
    }

    fun upsertMessage(msg: DirectMessage) {
        val normPeer = CallStorage.normalizePhone(msg.peerPhone)
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("peer_phone", normPeer)
            put("peer_name", crypto.encryptLocalString(msg.peerName))
            put("body", crypto.encryptLocalString(msg.text))
            put("is_from_me", if (msg.isFromMe) 1 else 0)
            put("kind", msg.kind.raw)
            put("reply_to_id", msg.replyToId)
            put("reply_to_preview", msg.replyToPreview?.let { crypto.encryptLocalString(it) })
            put("is_edited", if (msg.isEdited) 1 else 0)
            put("is_starred", if (msg.isStarred) 1 else 0)
            put("reaction", msg.reaction)
            put("expires_at", msg.expiresAtMillis)
            put("duration_sec", msg.durationSec)
            put("timestamp_ms", msg.timestampMillis)
            put("is_delivered", if (msg.isDelivered) 1 else 0)
            put("is_read", if (msg.isRead) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("direct_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadAllMessages(now: Long = System.currentTimeMillis()): List<DirectMessage> {
        writableDatabase.delete("direct_messages", "expires_at IS NOT NULL AND expires_at <= ?", arrayOf(now.toString()))
        val out = mutableListOf<DirectMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM direct_messages ORDER BY timestamp_ms ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(readRow(c))
            }
        }
        return out
    }

    /**
     * Loads ONLY the single latest message per peer using the (peer_phone, timestamp_ms) index.
     * Avoids decrypting thousands of older messages when refreshing the Home chat list.
     */
    fun loadLatestMessagePerPeer(now: Long = System.currentTimeMillis()): List<DirectMessage> {
        writableDatabase.delete("direct_messages", "expires_at IS NOT NULL AND expires_at <= ?", arrayOf(now.toString()))
        val out = mutableListOf<DirectMessage>()
        val sql = """
            SELECT d.* FROM direct_messages d
            INNER JOIN (
                SELECT peer_phone, MAX(timestamp_ms) AS max_ts
                FROM direct_messages
                GROUP BY peer_phone
            ) latest ON d.peer_phone = latest.peer_phone AND d.timestamp_ms = latest.max_ts
            ORDER BY d.timestamp_ms DESC
        """.trimIndent()
        val seenPeers = HashSet<String>()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val msg = readRow(c)
                if (seenPeers.add(CallStorage.normalizePhone(msg.peerPhone))) {
                    out.add(msg)
                }
            }
        }
        return out
    }

    fun loadMessagesForPeer(peerPhone: String, now: Long = System.currentTimeMillis()): List<DirectMessage> {
        val norm = CallStorage.normalizePhone(peerPhone)
        writableDatabase.delete("direct_messages", "expires_at IS NOT NULL AND expires_at <= ?", arrayOf(now.toString()))
        val out = mutableListOf<DirectMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM direct_messages WHERE peer_phone = ? ORDER BY timestamp_ms ASC",
            arrayOf(norm)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(readRow(c))
            }
        }
        return out
    }

    /**
     * Cursor-based pagination for long chats (loads the newest [limit] messages strictly before [beforeTimestampMillis]).
     * Returns messages in chronological ascending order.
     */
    fun loadMessagesPage(
        peerPhone: String,
        limit: Int = 50,
        beforeTimestampMillis: Long = Long.MAX_VALUE,
        now: Long = System.currentTimeMillis()
    ): List<DirectMessage> {
        val norm = CallStorage.normalizePhone(peerPhone)
        writableDatabase.delete("direct_messages", "expires_at IS NOT NULL AND expires_at <= ?", arrayOf(now.toString()))
        val out = mutableListOf<DirectMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM direct_messages WHERE peer_phone = ? AND timestamp_ms < ? ORDER BY timestamp_ms DESC LIMIT ?",
            arrayOf(norm, beforeTimestampMillis.toString(), limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(readRow(c))
            }
        }
        return out.reversed()
    }

    fun countMessagesForPeer(peerPhone: String): Int {
        val norm = CallStorage.normalizePhone(peerPhone)
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM direct_messages WHERE peer_phone = ?",
            arrayOf(norm)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun searchMessages(query: String): List<DirectMessage> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = mutableListOf<DirectMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM direct_messages WHERE kind = 'text' ORDER BY timestamp_ms DESC LIMIT 400",
            null
        ).use { c ->
            while (c.moveToNext() && out.size < 60) {
                val msg = readRow(c)
                if (msg.text.contains(q, ignoreCase = true)) {
                    out.add(msg)
                }
            }
        }
        return out
    }

    fun loadStarredMessages(): List<DirectMessage> {
        val out = mutableListOf<DirectMessage>()
        readableDatabase.rawQuery(
            "SELECT * FROM direct_messages WHERE is_starred = 1 ORDER BY timestamp_ms DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(readRow(c))
            }
        }
        return out
    }

    fun editMessage(messageId: String, newText: String) {
        val cv = ContentValues().apply {
            put("body", crypto.encryptLocalString(newText))
            put("is_edited", 1)
        }
        writableDatabase.update("direct_messages", cv, "id = ?", arrayOf(messageId))
    }

    fun deleteMessage(messageId: String) {
        writableDatabase.delete("direct_messages", "id = ?", arrayOf(messageId))
    }

    /**
     * Seamless Online <-> Offline Thread Merge:
     * Moves messages from a temporary local Radar peer thread (bt_... / offline_...)
     * into the user's real phone thread so both offline and online history appear as ONE chat!
     */
    fun mergePeerThread(oldPeerPhone: String, newPeerPhone: String, newPeerName: String? = null) {
        if (oldPeerPhone.isBlank() || newPeerPhone.isBlank() || oldPeerPhone == newPeerPhone) return
        val cv = ContentValues().apply {
            put("peer_phone", newPeerPhone)
            if (!newPeerName.isNullOrBlank()) put("peer_name", crypto.encryptLocalString(newPeerName))
        }
        writableDatabase.update("direct_messages", cv, "peer_phone = ?", arrayOf(oldPeerPhone))
    }

    fun clearMessagesForPeer(peerPhone: String) {
        val norm = CallStorage.normalizePhone(peerPhone)
        writableDatabase.delete("direct_messages", "peer_phone = ?", arrayOf(norm))
    }

    fun reactMessage(messageId: String, emoji: String) {
        val cv = ContentValues().apply {
            if (emoji.isBlank()) putNull("reaction") else put("reaction", emoji)
        }
        writableDatabase.update("direct_messages", cv, "id = ?", arrayOf(messageId))
    }

    fun toggleStarMessage(messageId: String) {
        writableDatabase.execSQL(
            "UPDATE direct_messages SET is_starred = CASE WHEN is_starred = 1 THEN 0 ELSE 1 END WHERE id = ?",
            arrayOf(messageId)
        )
    }

    fun markMessageDelivered(messageId: String) {
        val cv = ContentValues().apply { put("is_delivered", 1) }
        writableDatabase.update("direct_messages", cv, "id = ?", arrayOf(messageId))
    }

    fun markPeerMessagesRead(peerPhone: String) {
        val norm = CallStorage.normalizePhone(peerPhone)
        val cv = ContentValues().apply {
            put("is_delivered", 1)
            put("is_read", 1)
        }
        writableDatabase.update("direct_messages", cv, "peer_phone = ? AND is_from_me = 1", arrayOf(norm))
    }

    fun countMessages(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM direct_messages", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    data class PersistedOutboxItem(
        val id: String,
        val peerPhone: String,
        val body: String,
        val kind: MessageKind,
        val replyToId: String?,
        val replyToPreview: String?,
        val durationSec: Int,
        val expiresAtMillis: Long?
    )

    fun enqueueOutbox(item: PersistedOutboxItem) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("peer_phone", CallStorage.normalizePhone(item.peerPhone))
            put("body", crypto.encryptLocalString(item.body))
            put("kind", item.kind.raw)
            put("reply_to_id", item.replyToId)
            put("reply_to_preview", item.replyToPreview?.let { crypto.encryptLocalString(it) })
            put("duration_sec", item.durationSec)
            put("expires_at", item.expiresAtMillis)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("pending_outbox", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadAllOutbox(): List<PersistedOutboxItem> {
        val out = mutableListOf<PersistedOutboxItem>()
        readableDatabase.rawQuery("SELECT * FROM pending_outbox ORDER BY created_at ASC", null).use { c ->
            while (c.moveToNext()) {
                val expIdx = c.getColumnIndex("expires_at")
                val exp = if (expIdx >= 0 && !c.isNull(expIdx)) c.getLong(expIdx) else null
                out.add(
                    PersistedOutboxItem(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        peerPhone = c.getString(c.getColumnIndexOrThrow("peer_phone")),
                        body = crypto.decryptLocalString(c.getString(c.getColumnIndexOrThrow("body"))),
                        kind = MessageKind.fromRaw(c.getString(c.getColumnIndexOrThrow("kind"))),
                        replyToId = c.getString(c.getColumnIndexOrThrow("reply_to_id")),
                        replyToPreview = c.getString(c.getColumnIndexOrThrow("reply_to_preview"))?.let { crypto.decryptLocalString(it) },
                        durationSec = c.getInt(c.getColumnIndexOrThrow("duration_sec")),
                        expiresAtMillis = exp
                    )
                )
            }
        }
        return out
    }

    fun removeOutbox(id: String) {
        writableDatabase.delete("pending_outbox", "id = ?", arrayOf(id))
    }

    private fun readRow(c: android.database.Cursor): DirectMessage {
        val expiresIdx = c.getColumnIndex("expires_at")
        val expiresAt = if (expiresIdx >= 0 && !c.isNull(expiresIdx)) c.getLong(expiresIdx) else null
        return DirectMessage(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            peerPhone = c.getString(c.getColumnIndexOrThrow("peer_phone")),
            peerName = crypto.decryptLocalString(c.getString(c.getColumnIndexOrThrow("peer_name"))),
            text = crypto.decryptLocalString(c.getString(c.getColumnIndexOrThrow("body"))),
            isFromMe = c.getInt(c.getColumnIndexOrThrow("is_from_me")) == 1,
            kind = MessageKind.fromRaw(c.getString(c.getColumnIndexOrThrow("kind"))),
            replyToId = c.getString(c.getColumnIndexOrThrow("reply_to_id")),
            replyToPreview = c.getString(c.getColumnIndexOrThrow("reply_to_preview"))?.let { crypto.decryptLocalString(it) },
            isEdited = c.getInt(c.getColumnIndexOrThrow("is_edited")) == 1,
            isStarred = c.getInt(c.getColumnIndexOrThrow("is_starred")) == 1,
            reaction = c.getString(c.getColumnIndexOrThrow("reaction")),
            expiresAtMillis = expiresAt,
            durationSec = c.getInt(c.getColumnIndexOrThrow("duration_sec")),
            timestampMillis = c.getLong(c.getColumnIndexOrThrow("timestamp_ms")),
            isDelivered = c.getInt(c.getColumnIndexOrThrow("is_delivered")) == 1,
            isRead = c.getInt(c.getColumnIndexOrThrow("is_read")) == 1
        )
    }

    companion object {
        private const val DB_NAME = "wasl_messages.db"
        private const val DB_VERSION = 3

        @Volatile
        private var instance: WaslLocalDatabase? = null

        fun getInstance(context: Context): WaslLocalDatabase {
            return instance ?: synchronized(this) {
                instance ?: WaslLocalDatabase(context.applicationContext).also { instance = it }
            }
        }
    }
}
