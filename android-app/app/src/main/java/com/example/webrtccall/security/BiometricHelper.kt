package com.example.webrtccall.security

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/**
 * Zero-dependency native Android BiometricPrompt wrapper (API 28+ Fingerprint / Face Unlock).
 */
object BiometricHelper {

    fun isAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            } else {
                @Suppress("DEPRECATION")
                bm.canAuthenticate()
            }
            res == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            true
        }
    }

    fun authenticate(
        context: Context,
        title: String = "فتح قفل وَصل",
        subtitle: String = "استخدم البصمة أو الوجه لفتح التطبيق بأمان",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("الجهاز لا يدعم فتح القفل البيومتري")
            return
        }
        try {
            val cancellationSignal = CancellationSignal()
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("استخدام رمز PIN", context.mainExecutor) { _, _ -> }
                .build()

            prompt.authenticate(
                cancellationSignal,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError(errString?.toString() ?: "تعذّر التحقق البيومتري")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onError("لم تتم مطابقة البصمة، حاول مرة أخرى")
                    }
                }
            )
        } catch (e: Exception) {
            onError("تعذّر تشغيل البصمة: ${e.message ?: "غير متاح"}")
        }
    }
}
