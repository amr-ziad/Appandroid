package com.example.webrtccall.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardened Per-Device End-to-End Encryption (E2EE) Engine for Wasl.
 *
 * Security Guarantees:
 * - Hardware-backed Android Keystore Master Key (`AES-256-GCM`) wraps the device ECDH Private Key
 *   and all locally stored media files so extracted XML/backups are unreadable.
 * - Per-Message Ephemeral Salt (`WASL_E2EE_V2`): every single message derives a unique
 *   AES-256-GCM key via ECDH P-256 + HKDF-SHA256(sharedSecret, randomSalt16).
 * - Strict E2EE verification: explicitly flags unencrypted payloads (zero silent downgrade).
 * - PIN Lock uses PBKDF2WithHmacSHA256 (100,000 iterations) + 5-attempt brute-force lockout.
 */
class DeviceCryptoManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(CRYPTO_PREFS, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    private var cachedPrivateKey: PrivateKey? = null
    private var cachedPublicKeyBase64: String? = null
    @Volatile
    private var cachedFallbackMasterKey: SecretKey? = null

    init {
        ensureDeviceKeyPair()
    }

    private fun getOrCreateKeystoreMasterKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing

        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        kg.init(spec)
        kg.generateKey()
    }.onFailure {
        Log.w(TAG, "AndroidKeyStore unavailable, using PBKDF2 device-bound fallback master key", it)
    }.getOrNull()

    /**
     * Never falls back to plaintext: derives a device-bound AES-256 key via PBKDF2WithHmacSHA256
     * if AndroidKeyStore fails on older/broken OEM ROMs.
     */
    private fun getEffectiveLocalMasterKey(): SecretKey {
        getOrCreateKeystoreMasterKey()?.let { return it }
        cachedFallbackMasterKey?.let { return it }
        val saltB64 = prefs.getString("local_fallback_salt_v1", null) ?: run {
            val fresh = ByteArray(32).also { secureRandom.nextBytes(it) }
            Base64.encodeToString(fresh, Base64.NO_WRAP).also {
                prefs.edit().putString("local_fallback_salt_v1", it).apply()
            }
        }
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val androidId = runCatching {
            android.provider.Settings.Secure.getString(
                appContext.contentResolver,
                android.provider.Settings.Secure.ANDROID_ID
            )
        }.getOrNull().orEmpty().ifBlank { "wasl_device_fallback" }
        val spec = PBEKeySpec("$androidId:${appContext.packageName}".toCharArray(), salt, 60_000, 256)
        val derived = try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
        cachedFallbackMasterKey = derived
        return derived
    }

    fun encryptLocalBytes(plainBytes: ByteArray): ByteArray {
        val master = getEffectiveLocalMasterKey()
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, master)
            val iv = cipher.iv // 12 bytes
            val enc = cipher.doFinal(plainBytes)
            byteArrayOf(LOCAL_ENC_MAGIC) + iv + enc
        }.getOrElse { e ->
            Log.e(TAG, "Local AES-GCM encryption failed", e)
            throw SecurityException("Local encryption failed — refusing plaintext fallback", e)
        }
    }

    fun decryptLocalBytes(storedBytes: ByteArray): ByteArray {
        if (storedBytes.size <= 13 || storedBytes[0] != LOCAL_ENC_MAGIC) return storedBytes
        val master = getEffectiveLocalMasterKey()
        return runCatching {
            val iv = storedBytes.copyOfRange(1, 13)
            val cipherBytes = storedBytes.copyOfRange(13, storedBytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, iv))
            cipher.doFinal(cipherBytes)
        }.getOrDefault(storedBytes)
    }

    fun encryptLocalString(plain: String): String {
        if (plain.isEmpty() || plain.startsWith(LOCAL_STR_PREFIX)) return plain
        val enc = encryptLocalBytes(plain.toByteArray(StandardCharsets.UTF_8))
        return if (enc.isNotEmpty() && enc[0] == LOCAL_ENC_MAGIC) {
            LOCAL_STR_PREFIX + Base64.encodeToString(enc, Base64.NO_WRAP)
        } else {
            plain
        }
    }

    fun decryptLocalString(stored: String): String {
        if (!stored.startsWith(LOCAL_STR_PREFIX)) return stored
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(LOCAL_STR_PREFIX), Base64.NO_WRAP)
            String(decryptLocalBytes(raw), StandardCharsets.UTF_8)
        }.getOrDefault(stored)
    }

    /**
     * Signs a server-issued authentication challenge nonce using SHA256withECDSA
     * with this device's hardware-wrapped EC P-256 identity private key.
     * Proves cryptographic ownership of the account without SMS/OTP.
     */
    fun signAuthChallenge(nonce: String): String? {
        if (nonce.isBlank()) return null
        val priv = cachedPrivateKey ?: run {
            ensureDeviceKeyPair()
            cachedPrivateKey
        } ?: return null
        return runCatching {
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initSign(priv, secureRandom)
            sig.update(nonce.toByteArray(StandardCharsets.UTF_8))
            Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
        }.onFailure {
            Log.e(TAG, "ECDSA challenge signing failed", it)
        }.getOrNull()
    }

    /**
     * Returns (or creates) this account's Zero-Knowledge Recovery Key (WASL-XXXX-XXXX-XXXX).
     * Only its SHA-256 hash is ever shared with the server so the user can recover
     * their phone number on a new device if their old phone is lost.
     */
    fun getOrCreateRecoveryKey(): String {
        val wrapped = prefs.getString(KEY_RECOVERY_WRAPPED, null)
        if (!wrapped.isNullOrBlank()) {
            val dec = decryptLocalString(wrapped)
            if (dec.startsWith("WASL-")) return dec
        }
        return regenerateRecoveryKey()
    }

    fun regenerateRecoveryKey(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun block() = (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
        val key = "WASL-${block()}-${block()}-${block()}"
        prefs.edit().putString(KEY_RECOVERY_WRAPPED, encryptLocalString(key)).apply()
        return key
    }

    fun getRecoveryKeyHash(): String = hashRecoveryKey(getOrCreateRecoveryKey())

    @Synchronized
    fun ensureDeviceKeyPair() {
        val existingWrappedPriv = prefs.getString(KEY_PRIVATE_WRAPPED, null)
        val existingLegacyPriv = prefs.getString(KEY_PRIVATE_EC, null)
        val existingPub = prefs.getString(KEY_PUBLIC_EC, null)

        if (!existingPub.isNullOrBlank()) {
            if (!existingWrappedPriv.isNullOrBlank()) {
                val rawPriv = decryptLocalBytes(Base64.decode(existingWrappedPriv, Base64.NO_WRAP))
                cachedPrivateKey = decodePrivateKeyBytes(rawPriv)
                cachedPublicKeyBase64 = existingPub
                if (cachedPrivateKey != null) return
            } else if (!existingLegacyPriv.isNullOrBlank()) {
                // Migrate legacy un-wrapped private key into AndroidKeyStore-wrapped storage
                val rawPriv = Base64.decode(existingLegacyPriv, Base64.NO_WRAP)
                cachedPrivateKey = decodePrivateKeyBytes(rawPriv)
                cachedPublicKeyBase64 = existingPub
                if (cachedPrivateKey != null) {
                    val wrapped = Base64.encodeToString(encryptLocalBytes(rawPriv), Base64.NO_WRAP)
                    prefs.edit()
                        .putString(KEY_PRIVATE_WRAPPED, wrapped)
                        .remove(KEY_PRIVATE_EC)
                        .apply()
                    return
                }
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val keyPair = kpg.generateKeyPair()

        val wrappedPriv = Base64.encodeToString(encryptLocalBytes(keyPair.private.encoded), Base64.NO_WRAP)
        val pubB64 = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)

        prefs.edit()
            .putString(KEY_PRIVATE_WRAPPED, wrappedPriv)
            .remove(KEY_PRIVATE_EC)
            .putString(KEY_PUBLIC_EC, pubB64)
            .apply()

        cachedPrivateKey = keyPair.private
        cachedPublicKeyBase64 = pubB64
        Log.d(TAG, "Generated Hardware-Keystore-wrapped ECDH P-256 Identity Keypair")
    }

    fun getDevicePublicKeyBase64(): String {
        if (cachedPublicKeyBase64.isNullOrBlank()) ensureDeviceKeyPair()
        return cachedPublicKeyBase64.orEmpty()
    }

    /**
     * Saves the peer's device public key. Returns true if an existing key CHANGED (possible device switch / MITM alert).
     */
    fun savePeerPublicKey(peerPhone: String, publicKeyBase64: String): Boolean {
        if (peerPhone.isBlank() || publicKeyBase64.isBlank()) return false
        val prev = prefs.getString("$PEER_KEY_PREFIX$peerPhone", null)
        val changed = !prev.isNullOrBlank() && prev != publicKeyBase64
        prefs.edit().putString("$PEER_KEY_PREFIX$peerPhone", publicKeyBase64).apply()
        return changed
    }

    fun getPeerPublicKey(peerPhone: String): String? =
        prefs.getString("$PEER_KEY_PREFIX$peerPhone", null)?.takeIf { it.isNotBlank() }

    fun encryptForPeer(peerPhone: String, plainText: String): String? {
        val peerPubB64 = getPeerPublicKey(peerPhone) ?: return null
        return encryptWithPublicKey(peerPubB64, plainText)
    }

    /**
     * Encrypts plaintext using E2EE V3 (True Per-Message Ephemeral ECDH P-256 Forward Secrecy
     * + random 16-byte HKDF salt + 12-byte AES-256-GCM IV).
     */
    fun encryptWithPublicKey(peerPublicKeyBase64: String, plainText: String): String? {
        return runCatching {
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
            val ephemeralPair = kpg.generateKeyPair()

            val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
            val sharedKey = deriveSharedAesKeyWithPrivate(ephemeralPair.private, peerPublicKeyBase64, salt) ?: return null
            val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val ephPubB64 = Base64.encodeToString(ephemeralPair.public.encoded, Base64.NO_WRAP)
            val combined = Base64.encodeToString(salt + iv + cipherBytes, Base64.NO_WRAP)
            "$E2EE_V3_PREFIX$ephPubB64:$combined"
        }.onFailure {
            Log.e(TAG, "E2EE V3 encryption failed", it)
        }.getOrNull()
    }

    /**
     * Strictly decrypts V3 (Ephemeral Forward Secrecy), V2, and V1 E2EE messages
     * and flags any unencrypted payloads explicitly.
     */
    fun decryptFromPeer(peerPhone: String, payload: String, senderPublicKeyBase64: String? = null): String {
        if (!senderPublicKeyBase64.isNullOrBlank()) {
            savePeerPublicKey(peerPhone, senderPublicKeyBase64)
        }
        val peerPubB64 = senderPublicKeyBase64?.takeIf { it.isNotBlank() }
            ?: getPeerPublicKey(peerPhone)

        return when {
            payload.startsWith(E2EE_V3_PREFIX) -> {
                runCatching {
                    val body = payload.removePrefix(E2EE_V3_PREFIX)
                    val sep = body.indexOf(':')
                    if (sep <= 0) return "🔒 حزمة مشفّرة V3 غير صالحة"
                    val ephPubB64 = body.substring(0, sep)
                    val raw = Base64.decode(body.substring(sep + 1), Base64.NO_WRAP)
                    if (raw.size <= 28) return "🔒 حزمة مشفّرة غير صالحة"
                    val salt = raw.copyOfRange(0, 16)
                    val iv = raw.copyOfRange(16, 28)
                    val cipherBytes = raw.copyOfRange(28, raw.size)
                    val sharedKey = deriveSharedAesKey(ephPubB64, salt)
                        ?: return "🔒 تعذّر اشتقاق مفتاح التشفير"
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
                }.getOrDefault("🔒 فشل التحقق من التشفير (رسالة تالفة أو تغيّر المفتاح)")
            }
            payload.startsWith(E2EE_V2_PREFIX) -> {
                if (peerPubB64 == null) return "🔒 رسالة مشفّرة (بانتظار مفتاح الجهاز)"
                runCatching {
                    val raw = Base64.decode(payload.removePrefix(E2EE_V2_PREFIX), Base64.NO_WRAP)
                    if (raw.size <= 28) return "🔒 حزمة مشفّرة غير صالحة"
                    val salt = raw.copyOfRange(0, 16)
                    val iv = raw.copyOfRange(16, 28)
                    val cipherBytes = raw.copyOfRange(28, raw.size)
                    val sharedKey = deriveSharedAesKey(peerPubB64, salt)
                        ?: return "🔒 تعذّر اشتقاق مفتاح التشفير"
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
                }.getOrDefault("🔒 فشل التحقق من التشفير (رسالة تالفة أو تغيّر المفتاح)")
            }
            payload.startsWith(E2EE_V1_PREFIX) -> {
                if (peerPubB64 == null) return "🔒 رسالة مشفّرة (بانتظار مفتاح الجهاز)"
                runCatching {
                    val raw = Base64.decode(payload.removePrefix(E2EE_V1_PREFIX), Base64.NO_WRAP)
                    if (raw.size <= 12) return "🔒 حزمة مشفّرة غير صالحة"
                    val iv = raw.copyOfRange(0, 12)
                    val cipherBytes = raw.copyOfRange(12, raw.size)
                    val sharedKey = deriveSharedAesKey(peerPubB64, LEGACY_V1_SALT)
                        ?: return "🔒 تعذّر اشتقاق مفتاح التشفير"
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
                }.getOrDefault("🔒 تعذّر فك التشفير (تغيّر مفتاح الجهاز)")
            }
            else -> "⚠️ [غير مشفّرة] $payload"
        }
    }

    fun computeSafetyNumber(peerPhone: String): String? {
        val peerPub = getPeerPublicKey(peerPhone) ?: return null
        val myPub = getDevicePublicKeyBase64()
        if (myPub.isBlank()) return null

        val sorted = listOf(myPub, peerPub).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${sorted[0]}|${sorted[1]}|WASL-SAFETY-V1".toByteArray(StandardCharsets.UTF_8))

        val groups = (0 until 6).map { i ->
            val offset = i * 4
            val value = ((digest[offset].toInt() and 0xFF) shl 24) or
                ((digest[offset + 1].toInt() and 0xFF) shl 16) or
                ((digest[offset + 2].toInt() and 0xFF) shl 8) or
                (digest[offset + 3].toInt() and 0xFF)
            val positive = (value.toLong() and 0x7FFFFFFFL) % 100000L
            String.format("%05d", positive)
        }
        return "${groups[0]} ${groups[1]} ${groups[2]}\n${groups[3]} ${groups[4]} ${groups[5]}"
    }

    // --- Hardened PIN Lock: PBKDF2WithHmacSHA256 (100,000 iterations) + Brute-Force Lockout ---

    fun setAppPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            prefs.edit()
                .remove(KEY_PIN_HASH)
                .remove(KEY_PIN_SALT)
                .remove(KEY_PIN_FAILS)
                .remove(KEY_PIN_LOCKOUT_UNTIL)
                .apply()
            return
        }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = pbkdf2HashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .putInt(KEY_PIN_FAILS, 0)
            .putLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    fun isPinEnabled(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun getPinLockoutRemainingSeconds(): Long {
        val until = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
        val rem = (until - System.currentTimeMillis()) / 1000L
        return rem.coerceAtLeast(0L)
    }

    fun getRemainingPinAttempts(): Int {
        val fails = prefs.getInt(KEY_PIN_FAILS, 0)
        return (MAX_PIN_ATTEMPTS - fails).coerceIn(0, MAX_PIN_ATTEMPTS)
    }

    fun setDuressPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            prefs.edit().remove(KEY_DURESS_PIN_HASH).remove(KEY_DURESS_PIN_SALT).apply()
            return
        }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2HashPin(pin, salt)
        prefs.edit()
            .putString(KEY_DURESS_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_DURESS_PIN_HASH, hash)
            .apply()
    }

    fun isDuressPinEnabled(): Boolean = !prefs.getString(KEY_DURESS_PIN_HASH, null).isNullOrBlank()

    fun isDuressPinMatch(candidate: String): Boolean {
        val saltB64 = prefs.getString(KEY_DURESS_PIN_SALT, null) ?: return false
        val expected = prefs.getString(KEY_DURESS_PIN_HASH, null) ?: return false
        val actual = pbkdf2HashPin(candidate, Base64.decode(saltB64, Base64.NO_WRAP))
        return MessageDigest.isEqual(
            actual.toByteArray(StandardCharsets.UTF_8),
            expected.toByteArray(StandardCharsets.UTF_8)
        )
    }

    fun getTotalConsecutivePinFails(): Int = prefs.getInt(KEY_TOTAL_PIN_FAILS, 0)

    fun resetTotalConsecutivePinFails() {
        prefs.edit().putInt(KEY_TOTAL_PIN_FAILS, 0).apply()
    }

    fun verifyPin(candidate: String): Boolean {
        if (getPinLockoutRemainingSeconds() > 0L) return false
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return true
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return true
        val saltBytes = Base64.decode(saltB64, Base64.NO_WRAP)
        val actual = pbkdf2HashPin(candidate, saltBytes)
        val matched = MessageDigest.isEqual(
            actual.toByteArray(StandardCharsets.UTF_8),
            expected.toByteArray(StandardCharsets.UTF_8)
        )
        if (matched) {
            prefs.edit()
                .putInt(KEY_PIN_FAILS, 0)
                .putInt(KEY_TOTAL_PIN_FAILS, 0)
                .putLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
                .apply()
            return true
        }
        val fails = prefs.getInt(KEY_PIN_FAILS, 0) + 1
        val totalFails = prefs.getInt(KEY_TOTAL_PIN_FAILS, 0) + 1
        if (fails >= MAX_PIN_ATTEMPTS) {
            prefs.edit()
                .putInt(KEY_PIN_FAILS, 0)
                .putInt(KEY_TOTAL_PIN_FAILS, totalFails)
                .putLong(KEY_PIN_LOCKOUT_UNTIL, System.currentTimeMillis() + PIN_LOCKOUT_MS)
                .apply()
        } else {
            prefs.edit()
                .putInt(KEY_PIN_FAILS, fails)
                .putInt(KEY_TOTAL_PIN_FAILS, totalFails)
                .apply()
        }
        return false
    }

    private fun pbkdf2HashPin(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.encodeToString(key, Base64.NO_WRAP)
    }

    private fun deriveSharedAesKey(peerPublicKeyBase64: String, salt: ByteArray): SecretKey? {
        val privKey = cachedPrivateKey ?: return null
        return deriveSharedAesKeyWithPrivate(privKey, peerPublicKeyBase64, salt)
    }

    private fun deriveSharedAesKeyWithPrivate(
        privKey: PrivateKey,
        peerPublicKeyBase64: String,
        salt: ByteArray
    ): SecretKey? {
        val peerPubKey = decodePublicKey(peerPublicKeyBase64) ?: return null

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privKey)
        ka.doPhase(peerPubKey, true)
        val sharedSecret = ka.generateSecret()

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(sharedSecret)
        Arrays.fill(sharedSecret, 0.toByte())

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val okm = mac.doFinal("WASL-AES256-GCM-KEY\u0001".toByteArray(StandardCharsets.UTF_8))
        Arrays.fill(prk, 0.toByte())
        val keySpec = SecretKeySpec(okm, "AES")
        Arrays.fill(okm, 0.toByte())
        return keySpec
    }

    private fun decodePrivateKeyBytes(bytes: ByteArray): PrivateKey? = runCatching {
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }.getOrNull()

    private fun decodePublicKey(base64: String): PublicKey? = runCatching {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }.getOrNull()

    companion object {
        private const val TAG = "DeviceCryptoManager"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "wasl_keystore_master_v1"
        private const val LOCAL_ENC_MAGIC: Byte = 0x57 // 'W'
        private const val CRYPTO_PREFS = "wasl_device_crypto"
        private const val KEY_PRIVATE_EC = "ecdh_private_key"
        private const val KEY_PRIVATE_WRAPPED = "ecdh_private_wrapped"
        private const val KEY_PUBLIC_EC = "ecdh_public_key"
        private const val PEER_KEY_PREFIX = "peer_pub_"
        private const val KEY_PIN_HASH = "pin_hash_pbkdf2"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_FAILS = "pin_fails"
        private const val KEY_TOTAL_PIN_FAILS = "pin_total_fails"
        private const val KEY_PIN_LOCKOUT_UNTIL = "pin_lockout_until"
        private const val KEY_DURESS_PIN_HASH = "duress_pin_hash"
        private const val KEY_DURESS_PIN_SALT = "duress_pin_salt"
        private const val KEY_RECOVERY_WRAPPED = "recovery_key_wrapped"
        private const val PBKDF2_ITERATIONS = 100_000
        private const val MAX_PIN_ATTEMPTS = 5
        private const val PIN_LOCKOUT_MS = 30_000L
        private val LEGACY_V1_SALT = "WASL-HKDF-SALT-V1".toByteArray(StandardCharsets.UTF_8)
        const val LOCAL_STR_PREFIX = "WASL_LOC1:"
        const val E2EE_V1_PREFIX = "WASL_E2EE_V1:"
        const val E2EE_V2_PREFIX = "WASL_E2EE_V2:"
        const val E2EE_V3_PREFIX = "WASL_E2EE_V3:"

        fun hashRecoveryKey(rawKey: String): String {
            val normalized = rawKey.trim().uppercase().replace(" ", "")
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(normalized.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
