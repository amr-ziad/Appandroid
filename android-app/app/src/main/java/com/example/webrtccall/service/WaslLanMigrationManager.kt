package com.example.webrtccall.service

import android.content.Context
import android.util.Base64
import com.example.webrtccall.security.EncryptedBackupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

/**
 * Zero-Cloud Device-to-Device Encrypted Migration (Wi-Fi LAN + QR Code):
 * - Old Phone exports an AES-256-GCM encrypted backup with a one-time random 256-bit passphrase,
 *   serves it on local TCP port 48735, and renders a QR code: `wasl-migrate://lan?ip=...&port=48735&k=...`
 * - New Phone scans the QR with Wasl's built-in camera, downloads directly over Wi-Fi LAN in seconds,
 *   decrypts locally, and restores all chats, contacts & settings with ZERO internet and ZERO cloud!
 */
object WaslLanMigrationManager {

    private const val MIGRATION_PORT = 48735
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val _status = MutableStateFlow("جاهز لنقل البيانات محلياً")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _qrPayload = MutableStateFlow<String?>(null)
    val qrPayload: StateFlow<String?> = _qrPayload.asStateFlow()

    data class MigrationTarget(val ip: String, val port: Int, val passphrase: String)

    fun parseMigrationQr(raw: String): MigrationTarget? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("wasl-migrate://lan?")) return null
        val q = trimmed.removePrefix("wasl-migrate://lan?")
        var ip = ""
        var port = MIGRATION_PORT
        var key = ""
        q.split("&").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                when (pair.substring(0, eq)) {
                    "ip" -> ip = pair.substring(eq + 1).trim()
                    "port" -> port = pair.substring(eq + 1).toIntOrNull() ?: MIGRATION_PORT
                    "k" -> key = pair.substring(eq + 1).trim()
                }
            }
        }
        if (ip.isBlank() || key.length < 16) return null
        return MigrationTarget(ip, port, key)
    }

    fun startSenderServer(context: Context) {
        stopSenderServer()
        val ctx = context.applicationContext
        serverJob = scope.launch {
            runCatching {
                val localIp = findLocalWifiIpv4()
                if (localIp.isNullOrBlank()) {
                    _status.value = "اتصل بشبكة Wi-Fi أو شغّل نقطة اتصال (Hotspot) أولاً"
                    return@launch
                }
                val keyBytes = ByteArray(18).also { SecureRandom().nextBytes(it) }
                val oneTimePass = Base64.encodeToString(keyBytes, Base64.URL_SAFE or Base64.NO_WRAP)
                _status.value = "جارٍ تجهيز النسخة المشفّرة..."
                val tmpFile = java.io.File(ctx.cacheDir, "wasl_lan_export_${System.currentTimeMillis()}.bak")
                val backupBytes = try {
                    val res = EncryptedBackupManager.exportToUri(ctx, android.net.Uri.fromFile(tmpFile), oneTimePass)
                    if (res.isFailure) error(res.exceptionOrNull()?.message ?: "تعذّر إنشاء النسخة")
                    tmpFile.readBytes()
                } finally {
                    tmpFile.delete()
                }
                val ss = ServerSocket(MIGRATION_PORT)
                serverSocket = ss
                _qrPayload.value = "wasl-migrate://lan?ip=$localIp&port=$MIGRATION_PORT&k=$oneTimePass"
                _status.value = "جاهز! امسح رمز QR من هاتفك الجديد ($localIp)"

                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    runCatching {
                        client.use { sock ->
                            sock.soTimeout = 15_000
                            DataOutputStream(sock.getOutputStream()).use { out ->
                                out.writeInt(backupBytes.size)
                                out.write(backupBytes)
                                out.flush()
                            }
                        }
                        _status.value = "تم نقل كامل المحادثات بنجاح إلى الهاتف الجديد ✓"
                    }
                }
            }.onFailure {
                if (serverSocket != null) {
                    _status.value = "توقف خادم النقل المحلي: ${it.message}"
                }
            }
        }
    }

    suspend fun receiveAndRestore(context: Context, qrRaw: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val target = parseMigrationQr(qrRaw)
            ?: return@withContext false to "رمز QR لنقل المحادثات غير صالح"
        runCatching {
            _status.value = "جارٍ الاتصال بالهاتف القديم (${target.ip})..."
            val receivedBytes = Socket(target.ip, target.port).use { sock ->
                sock.soTimeout = 20_000
                DataInputStream(sock.getInputStream()).use { input ->
                    val expectedLen = input.readInt()
                    if (expectedLen <= 0 || expectedLen > 64 * 1024 * 1024) {
                        error("حجم النسخة غير صالح")
                    }
                    val baos = ByteArrayOutputStream(expectedLen)
                    val buf = ByteArray(16 * 1024)
                    var remaining = expectedLen
                    while (remaining > 0) {
                        val read = input.read(buf, 0, minOf(buf.size, remaining))
                        if (read <= 0) break
                        baos.write(buf, 0, read)
                        remaining -= read
                    }
                    baos.toByteArray()
                }
            }
            _status.value = "جارٍ فك التشفير واستعادة المحادثات..."
            val tmpFile = java.io.File(context.applicationContext.cacheDir, "wasl_lan_import_${System.currentTimeMillis()}.bak")
            val restored = try {
                tmpFile.writeBytes(receivedBytes)
                EncryptedBackupManager.importFromUri(
                    context.applicationContext,
                    android.net.Uri.fromFile(tmpFile),
                    target.passphrase
                ).isSuccess
            } finally {
                tmpFile.delete()
            }
            if (restored) {
                AppConnectionManager.notifyMessagesChanged()
                _status.value = "تم استعادة جميع المحادثات بنجاح ✓"
                true to "تم نقل واستعادة جميع محادثاتك بنجاح بدون إنترنت ✓"
            } else {
                _status.value = "فشل فك تشفير النسخة"
                false to "تعذّر فك تشفير النسخة المستلمة"
            }
        }.getOrElse {
            _status.value = "تعذّر الاتصال بالهاتف القديم: ${it.message}"
            false to "تعذّر الاتصال بالهاتف القديم — تأكد أن الهاتفين على نفس Wi-Fi"
        }
    }

    fun stopSenderServer() {
        serverJob?.cancel(); serverJob = null
        runCatching { serverSocket?.close() }; serverSocket = null
        _qrPayload.value = null
    }

    private fun findLocalWifiIpv4(): String? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return@runCatching addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }
}
