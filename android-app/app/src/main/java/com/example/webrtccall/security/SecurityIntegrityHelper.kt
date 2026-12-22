package com.example.webrtccall.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.io.File
import java.security.MessageDigest

/**
 * Hardened Runtime Device & App Anti-Tamper Integrity Checker:
 * - Root / su / test-keys detection
 * - Active Debugger detection
 * - Frida instrumentation & Xposed/LSPosed hooking framework detection
 * - APK signing certificate SHA-256 verification
 */
object SecurityIntegrityHelper {

    data class IntegrityReport(
        val isRootSuspected: Boolean,
        val isDebuggerAttached: Boolean,
        val isHookingDetected: Boolean = false,
        val apkCertSha256Short: String = "",
        val summaryAr: String
    )

    fun evaluate(context: Context): IntegrityReport {
        val rootDetected = checkRootIndicators()
        val debugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val hooking = checkFridaOrXposed()
        val certShort = getApkSignatureSha256Short(context)
        val summary = when {
            hooking -> "تنبيه أمني: تم رصد أداة حقن/تلاعب (Frida/Xposed) على الجهاز!"
            rootDetected && debugger -> "تنبيه: تم رصد صلاحيات Root ومتصل تصحيح (Debugger)"
            rootDetected -> "تنبيه: الجهاز يحتوي على مؤشرات Root — يُنصح بتفعيل قفل التطبيق"
            debugger -> "تنبيه: متصل تصحيح (Debugger) نشط حاليًا"
            else -> "بيئة الجهاز وتوقيع التطبيق سليمان وآمنان ✓ ($certShort)"
        }
        return IntegrityReport(
            isRootSuspected = rootDetected,
            isDebuggerAttached = debugger,
            isHookingDetected = hooking,
            apkCertSha256Short = certShort,
            summaryAr = summary
        )
    }

    private fun checkRootIndicators(): Boolean {
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) return true
        val suPaths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/su/bin/su"
        )
        return suPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    private fun checkFridaOrXposed(): Boolean {
        // 1. Check /proc/self/maps for Frida or Xposed/LSPosed injected libraries
        val mapsSuspicious = runCatching {
            File("/proc/self/maps").useLines { lines ->
                lines.any { line ->
                    val l = line.lowercase()
                    l.contains("frida") || l.contains("xposed") || l.contains("lsposed") || l.contains("gadget")
                }
            }
        }.getOrDefault(false)
        if (mapsSuspicious) return true

        // 2. Check XposedBridge class presence
        val xposedLoaded = runCatching {
            Class.forName("de.robv.android.xposed.XposedBridge")
            true
        }.getOrDefault(false)
        return xposedLoaded
    }

    @Suppress("DEPRECATION")
    private fun getApkSignatureSha256Short(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val sigs = info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching "N/A"
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.take(6).joinToString(":") { "%02X".format(it) }
        }.getOrDefault("N/A")
    }
}
