package com.example.webrtccall.security

import android.content.Context
import android.os.Build
import android.os.Debug
import java.io.File

/**
 * Lightweight Runtime Device & App Integrity Checker (Root / Debugger / Test-Keys detection).
 */
object SecurityIntegrityHelper {

    data class IntegrityReport(
        val isRootSuspected: Boolean,
        val isDebuggerAttached: Boolean,
        val summaryAr: String
    )

    fun evaluate(context: Context): IntegrityReport {
        val rootDetected = checkRootIndicators()
        val debugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val summary = when {
            rootDetected && debugger -> "تنبيه: تم رصد صلاحيات Root ومتصل تصحيح (Debugger)"
            rootDetected -> "تنبيه: الجهاز يحتوي على مؤشرات Root — يُنصح بتفعيل قفل التطبيق"
            debugger -> "تنبيه: متصل تصحيح (Debugger) نشط حاليًا"
            else -> "بيئة الجهاز سليمة وآمنة ✓"
        }
        return IntegrityReport(
            isRootSuspected = rootDetected,
            isDebuggerAttached = debugger,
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
}
