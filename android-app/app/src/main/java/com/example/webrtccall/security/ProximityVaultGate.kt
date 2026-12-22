package com.example.webrtccall.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * High-Security Cryptographic Gate for the Proximity Relay Graph ("من قريب من من"):
 * - PBKDF2-HMAC-SHA256 with 120,000 iterations + 128-bit random salt.
 * - Encrypted persistence via EncryptedPrefsWrapper (NEVER stores plaintext password).
 * - Persistent 5-attempt brute-force lockout (15-minute cooldown).
 * - Constant-time verification via MessageDigest.isEqual.
 */
object ProximityVaultGate {

    private const val PREF_FILE = "wasl_proximity_vault_enc"
    private const val KEY_HASH = "pbkdf2_hash"
    private const val KEY_SALT = "pbkdf2_salt"
    private const val KEY_FAILS = "fail_count"
    private const val KEY_LOCK_UNTIL = "lock_until_ms"

    private const val PBKDF2_ITERATIONS = 120_000
    private const val MIN_PASSWORD_LENGTH = 8
    private const val MAX_ATTEMPTS = 5
    private const val LOCKOUT_DURATION_MS = 15L * 60_000L

    sealed class VerifyResult {
        data class Unlocked(val serverProofHex: String) : VerifyResult()
        data class LockedOut(val remainingSeconds: Long) : VerifyResult()
        data class Invalid(val remainingAttempts: Int) : VerifyResult()
    }

    fun isPasswordConfigured(context: Context): Boolean {
        val prefs = EncryptedPrefsWrapper(context.applicationContext, PREF_FILE)
        return !prefs.getString(KEY_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_SALT, null).isNullOrBlank()
    }

    fun isStrongPassword(password: String): Boolean {
        if (password.length < MIN_PASSWORD_LENGTH) return false
        val hasLetter = password.any { it.isLetter() }
        val hasDigitOrSymbol = password.any { it.isDigit() || !it.isLetterOrDigit() }
        return hasLetter && hasDigitOrSymbol
    }

    fun setPassword(context: Context, password: String): Boolean {
        if (!isStrongPassword(password)) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val derived = derivePbkdf2(password, salt)
        val prefs = EncryptedPrefsWrapper(context.applicationContext, PREF_FILE)
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(derived, Base64.NO_WRAP))
            .putInt(KEY_FAILS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
        return true
    }

    fun verifyPassword(context: Context, password: String): VerifyResult {
        val prefs = EncryptedPrefsWrapper(context.applicationContext, PREF_FILE)
        val now = System.currentTimeMillis()
        val lockUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        if (now < lockUntil) {
            return VerifyResult.LockedOut(((lockUntil - now) / 1000L).coerceAtLeast(1L))
        }
        val saltB64 = prefs.getString(KEY_SALT, null) ?: return VerifyResult.Invalid(MAX_ATTEMPTS)
        val expectedB64 = prefs.getString(KEY_HASH, null) ?: return VerifyResult.Invalid(MAX_ATTEMPTS)
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(expectedB64, Base64.NO_WRAP)
        val actual = derivePbkdf2(password, salt)

        return if (MessageDigest.isEqual(actual, expected)) {
            prefs.edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
            VerifyResult.Unlocked(computeServerProofHex(password))
        } else {
            val fails = prefs.getInt(KEY_FAILS, 0) + 1
            if (fails >= MAX_ATTEMPTS) {
                prefs.edit()
                    .putInt(KEY_FAILS, 0)
                    .putLong(KEY_LOCK_UNTIL, now + LOCKOUT_DURATION_MS)
                    .apply()
                VerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
            } else {
                prefs.edit().putInt(KEY_FAILS, fails).apply()
                VerifyResult.Invalid(MAX_ATTEMPTS - fails)
            }
        }
    }

    fun computeServerProofHex(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun derivePbkdf2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
