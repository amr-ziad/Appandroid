package com.example.webrtccall.security

import android.content.Context
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * True Per-Device End-to-End Encryption (E2EE) Engine for Wasl.
 *
 * - Generates a unique ECDH (P-256 / secp256r1) Identity Keypair per device.
 * - Private key NEVER leaves this device. Only the public key is published.
 * - Derives a unique AES-256-GCM shared key per peer using ECDH + HKDF-SHA256.
 * - Encrypts every message on the sender's device before transmission so the
 *   signaling/relay server ONLY sees opaque ciphertext (Zero-Knowledge Relay).
 * - Computes a deterministic Signal/WhatsApp-style Safety Number so both users
 *   can verify zero Man-in-the-Middle interception.
 */
class DeviceCryptoManager(context: Context) {

    private val prefs = context.getSharedPreferences(CRYPTO_PREFS, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    private var cachedPrivateKey: PrivateKey? = null
    private var cachedPublicKeyBase64: String? = null

    init {
        ensureDeviceKeyPair()
    }

    @Synchronized
    fun ensureDeviceKeyPair() {
        val existingPriv = prefs.getString(KEY_PRIVATE_EC, null)
        val existingPub = prefs.getString(KEY_PUBLIC_EC, null)
        if (!existingPriv.isNullOrBlank() && !existingPub.isNullOrBlank()) {
            cachedPrivateKey = decodePrivateKey(existingPriv)
            cachedPublicKeyBase64 = existingPub
            if (cachedPrivateKey != null) return
        }

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val keyPair = kpg.generateKeyPair()

        val privB64 = Base64.encodeToString(keyPair.private.encoded, Base64.NO_WRAP)
        val pubB64 = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)

        prefs.edit()
            .putString(KEY_PRIVATE_EC, privB64)
            .putString(KEY_PUBLIC_EC, pubB64)
            .apply()

        cachedPrivateKey = keyPair.private
        cachedPublicKeyBase64 = pubB64
        Log.d(TAG, "Generated new Per-Device ECDH P-256 Identity Keypair")
    }

    fun getDevicePublicKeyBase64(): String {
        if (cachedPublicKeyBase64.isNullOrBlank()) {
            ensureDeviceKeyPair()
        }
        return cachedPublicKeyBase64.orEmpty()
    }

    fun savePeerPublicKey(peerPhone: String, publicKeyBase64: String) {
        if (peerPhone.isBlank() || publicKeyBase64.isBlank()) return
        prefs.edit().putString("$PEER_KEY_PREFIX$peerPhone", publicKeyBase64).apply()
    }

    fun getPeerPublicKey(peerPhone: String): String? =
        prefs.getString("$PEER_KEY_PREFIX$peerPhone", null)?.takeIf { it.isNotBlank() }

    /**
     * Encrypts plaintext for a specific peer using ECDH + HKDF-SHA256 + AES-256-GCM.
     * Returns `WASL_E2EE_V1:<base64(iv + ciphertext + gcmTag)>`, or null if peer's public key is missing.
     */
    fun encryptForPeer(peerPhone: String, plainText: String): String? {
        val peerPubB64 = getPeerPublicKey(peerPhone) ?: return null
        return encryptWithPublicKey(peerPubB64, plainText)
    }

    fun encryptWithPublicKey(peerPublicKeyBase64: String, plainText: String): String? {
        return runCatching {
            val sharedKey = deriveSharedAesKey(peerPublicKeyBase64) ?: return null
            val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = iv + cipherBytes
            E2EE_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.onFailure {
            Log.e(TAG, "E2EE encryption failed", it)
        }.getOrNull()
    }

    /**
     * Decrypts a `WASL_E2EE_V1:...` payload from a peer.
     * If payload is not E2EE-prefixed, returns it as-is for backward compatibility.
     */
    fun decryptFromPeer(peerPhone: String, payload: String, senderPublicKeyBase64: String? = null): String {
        if (!payload.startsWith(E2EE_PREFIX)) return payload
        if (!senderPublicKeyBase64.isNullOrBlank()) {
            savePeerPublicKey(peerPhone, senderPublicKeyBase64)
        }
        val peerPubB64 = senderPublicKeyBase64?.takeIf { it.isNotBlank() }
            ?: getPeerPublicKey(peerPhone)
            ?: return "🔒 رسالة مشفّرة (بانتظار مفتاح الجهاز)"

        return runCatching {
            val sharedKey = deriveSharedAesKey(peerPubB64)
                ?: return "🔒 تعذّر اشتقاق مفتاح التشفير"
            val raw = Base64.decode(payload.removePrefix(E2EE_PREFIX), Base64.NO_WRAP)
            if (raw.size <= 12) return "🔒 حزمة مشفّرة غير صالحة"
            val iv = raw.copyOfRange(0, 12)
            val cipherBytes = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.onFailure {
            Log.w(TAG, "E2EE decryption failed (key mismatch or tampered message)", it)
        }.getOrDefault("🔒 تعذّر فك التشفير (تغيّر مفتاح الجهاز)")
    }

    /**
     * Computes a deterministic Safety Number (3 groups of 5 digits + short code)
     * identical on both peers' devices to detect any MITM key substitution.
     */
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

    /**
     * Salted SHA-256 PIN lock storage (never stores PIN in plaintext).
     */
    fun setAppPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            prefs.edit().remove(KEY_PIN_HASH).remove(KEY_PIN_SALT).apply()
            return
        }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = hashPin(pin, saltB64)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    fun isPinEnabled(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun verifyPin(candidate: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return true
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return true
        return hashPin(candidate, salt) == expected
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin:WASL_PIN_V1".toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun deriveSharedAesKey(peerPublicKeyBase64: String): SecretKey? {
        val privKey = cachedPrivateKey ?: return null
        val peerPubKey = decodePublicKey(peerPublicKeyBase64) ?: return null

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privKey)
        ka.doPhase(peerPubKey, true)
        val sharedSecret = ka.generateSecret()

        // HKDF-SHA256 extract & expand to 32-byte AES-256 key
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("WASL-HKDF-SALT-V1".toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val prk = mac.doFinal(sharedSecret)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val okm = mac.doFinal("WASL-AES256-GCM-KEY\u0001".toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(okm, "AES")
    }

    private fun decodePrivateKey(base64: String): PrivateKey? = runCatching {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }.getOrNull()

    private fun decodePublicKey(base64: String): PublicKey? = runCatching {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }.getOrNull()

    companion object {
        private const val TAG = "DeviceCryptoManager"
        private const val CRYPTO_PREFS = "wasl_device_crypto"
        private const val KEY_PRIVATE_EC = "ecdh_private_key"
        private const val KEY_PUBLIC_EC = "ecdh_public_key"
        private const val PEER_KEY_PREFIX = "peer_pub_"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        const val E2EE_PREFIX = "WASL_E2EE_V1:"
    }
}
