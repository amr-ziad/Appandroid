package com.example.webrtccall.security

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Signal-inspired Double Ratchet Protocol (WASL_E2EE_V4) using standard JCA primitives:
 * - ECDH P-256 DH Ratchet (Post-Compromise Secrecy / Self-Healing)
 * - HMAC-SHA256 Symmetric Chain Ratchet (True Perfect Forward Secrecy per message)
 * - AES-256-GCM authenticated encryption with immediate RAM key zeroing
 * - Skipped-message key cache for out-of-order delivery (up to 32 skipped messages)
 *
 * Wire format: WASL_E2EE_V4:<dhPubB64>:<msgNum>:<ivB64>:<ciphertextB64>
 */
object WaslDoubleRatchetEngine {

    const val PREFIX_V4 = "WASL_E2EE_V4:"
    private const val MAX_SKIP = 32
    private val secureRandom = SecureRandom()

    data class RatchetState(
        var rootKey: ByteArray,
        var sendChainKey: ByteArray?,
        var recvChainKey: ByteArray?,
        var myDhPrivateKeyBytes: ByteArray,
        var myDhPublicKeyBytes: ByteArray,
        var peerDhPublicKeyBytes: ByteArray?,
        var sendMessageNumber: Int = 0,
        var recvMessageNumber: Int = 0,
        val skippedMessageKeys: MutableMap<String, ByteArray> = linkedMapOf()
    )

    fun generateRatchetKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    /**
     * Initializes a Double Ratchet session for the initiator (Alice) who knows Bob's initial ratchet public key.
     */
    fun initInitiator(sharedRootSecret: ByteArray, peerInitialDhPubBytes: ByteArray): RatchetState {
        val myKp = generateRatchetKeyPair()
        val dhOut = computeEcdh(myKp.private, decodePublicKey(peerInitialDhPubBytes))
        val (newRoot, sendChain) = kdfRootKey(sharedRootSecret, dhOut)
        Arrays.fill(dhOut, 0)
        return RatchetState(
            rootKey = newRoot,
            sendChainKey = sendChain,
            recvChainKey = null,
            myDhPrivateKeyBytes = myKp.private.encoded,
            myDhPublicKeyBytes = myKp.public.encoded,
            peerDhPublicKeyBytes = peerInitialDhPubBytes.copyOf()
        )
    }

    /**
     * Initializes a Double Ratchet session for the responder (Bob) with his initial ratchet keypair.
     */
    fun initResponder(sharedRootSecret: ByteArray, myInitialKeyPair: KeyPair): RatchetState {
        return RatchetState(
            rootKey = sharedRootSecret.copyOf(),
            sendChainKey = null,
            recvChainKey = null,
            myDhPrivateKeyBytes = myInitialKeyPair.private.encoded,
            myDhPublicKeyBytes = myInitialKeyPair.public.encoded,
            peerDhPublicKeyBytes = null
        )
    }

    /**
     * Encrypts plaintext using the current sending chain key, advancing the ratchet and zeroing the one-time message key.
     */
    fun encrypt(state: RatchetState, plainText: String): String {
        val ck = state.sendChainKey ?: error("Sending chain key not initialized")
        val (nextCk, msgKey) = kdfChainKey(ck)
        Arrays.fill(ck, 0)
        state.sendChainKey = nextCk

        val msgNum = state.sendMessageNumber++
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val dhPubB64 = encodeBase64(state.myDhPublicKeyBytes)
        val aad = "$dhPubB64:$msgNum".toByteArray(StandardCharsets.UTF_8)

        val ciphertext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(msgKey, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        } finally {
            Arrays.fill(msgKey, 0)
        }

        return PREFIX_V4 + dhPubB64 + ":" + msgNum + ":" + encodeBase64(iv) + ":" + encodeBase64(ciphertext)
    }

    /**
     * Decrypts a WASL_E2EE_V4 payload, performing a DH Ratchet step if the sender rotated their ratchet public key.
     */
    fun decrypt(state: RatchetState, payload: String): String? {
        if (!payload.startsWith(PREFIX_V4)) return null
        return runCatching {
            val parts = payload.removePrefix(PREFIX_V4).split(":")
            if (parts.size != 4) return null
            val dhPubB64 = parts[0]
            val msgNum = parts[1].toIntOrNull() ?: return null
            val iv = decodeBase64(parts[2])
            val ciphertext = decodeBase64(parts[3])
            val aad = "$dhPubB64:$msgNum".toByteArray(StandardCharsets.UTF_8)

            val skipKey = "$dhPubB64:$msgNum"
            state.skippedMessageKeys.remove(skipKey)?.let { cachedMsgKey ->
                return@runCatching decryptWithMessageKey(cachedMsgKey, iv, aad, ciphertext)
            }

            val peerDhBytes = decodeBase64(dhPubB64)
            val isNewDhKey = state.peerDhPublicKeyBytes == null || !Arrays.equals(state.peerDhPublicKeyBytes, peerDhBytes)
            if (isNewDhKey) {
                skipRemainingInCurrentRecvChain(state, msgNum)
                performDhRatchetStep(state, peerDhBytes)
            }

            skipRemainingInCurrentRecvChain(state, msgNum)

            val ck = state.recvChainKey ?: return null
            val (nextCk, msgKey) = kdfChainKey(ck)
            Arrays.fill(ck, 0)
            state.recvChainKey = nextCk
            state.recvMessageNumber = msgNum + 1

            decryptWithMessageKey(msgKey, iv, aad, ciphertext)
        }.getOrNull()
    }

    private fun performDhRatchetStep(state: RatchetState, newPeerDhPubBytes: ByteArray) {
        val peerPub = decodePublicKey(newPeerDhPubBytes)
        val myPriv = decodePrivateKey(state.myDhPrivateKeyBytes)

        // 1. Receiving DH step
        val dhRecv = computeEcdh(myPriv, peerPub)
        val (rootAfterRecv, newRecvCk) = kdfRootKey(state.rootKey, dhRecv)
        Arrays.fill(dhRecv, 0)
        Arrays.fill(state.rootKey, 0)
        state.rootKey = rootAfterRecv
        state.recvChainKey = newRecvCk
        state.recvMessageNumber = 0
        state.peerDhPublicKeyBytes = newPeerDhPubBytes.copyOf()

        // 2. Rotate our own ratchet keypair for Post-Compromise Secrecy (Self-Healing)
        val nextKp = generateRatchetKeyPair()
        val dhSend = computeEcdh(nextKp.private, peerPub)
        val (rootAfterSend, newSendCk) = kdfRootKey(state.rootKey, dhSend)
        Arrays.fill(dhSend, 0)
        Arrays.fill(state.rootKey, 0)
        state.rootKey = rootAfterSend
        state.sendChainKey = newSendCk
        state.sendMessageNumber = 0
        Arrays.fill(state.myDhPrivateKeyBytes, 0)
        state.myDhPrivateKeyBytes = nextKp.private.encoded
        state.myDhPublicKeyBytes = nextKp.public.encoded
    }

    private fun skipRemainingInCurrentRecvChain(state: RatchetState, targetMsgNum: Int) {
        val ck = state.recvChainKey ?: return
        val peerDhB64 = state.peerDhPublicKeyBytes?.let(::encodeBase64) ?: return
        var curCk = ck
        while (state.recvMessageNumber < targetMsgNum && state.skippedMessageKeys.size < MAX_SKIP) {
            val (nextCk, mk) = kdfChainKey(curCk)
            Arrays.fill(curCk, 0)
            curCk = nextCk
            state.skippedMessageKeys["$peerDhB64:${state.recvMessageNumber}"] = mk
            state.recvMessageNumber++
        }
        state.recvChainKey = curCk
    }

    private fun decryptWithMessageKey(msgKey: ByteArray, iv: ByteArray, aad: ByteArray, ciphertext: ByteArray): String {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(msgKey, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } finally {
            Arrays.fill(msgKey, 0)
        }
    }

    private fun kdfRootKey(rootKey: ByteArray, dhOutput: ByteArray): Pair<ByteArray, ByteArray> {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(rootKey, "HmacSHA256"))
        val prk = mac.doFinal(dhOutput)
        val nextRoot = hmac(prk, "WASL_DR_ROOT".toByteArray(StandardCharsets.UTF_8) + byteArrayOf(0x01))
        val chainKey = hmac(prk, "WASL_DR_CHAIN".toByteArray(StandardCharsets.UTF_8) + byteArrayOf(0x02))
        Arrays.fill(prk, 0)
        return nextRoot to chainKey
    }

    private fun kdfChainKey(chainKey: ByteArray): Pair<ByteArray, ByteArray> {
        val msgKey = hmac(chainKey, byteArrayOf(0x01))
        val nextChain = hmac(chainKey, byteArrayOf(0x02))
        return nextChain to msgKey
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun computeEcdh(privateKey: PrivateKey, publicKey: PublicKey): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(publicKey, true)
        return ka.generateSecret()
    }

    private fun decodePublicKey(bytes: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))

    private fun decodePrivateKey(bytes: ByteArray): PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))

    private const val B64_TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i++].toInt() and 0xFF
            val b1 = if (i < data.size) data[i++].toInt() and 0xFF else -1
            val b2 = if (i < data.size) data[i++].toInt() and 0xFF else -1
            out.append(B64_TABLE[b0 ushr 2])
            out.append(B64_TABLE[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 ushr 4 else 0)])
            out.append(if (b1 >= 0) B64_TABLE[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 ushr 6 else 0)] else '=')
            out.append(if (b2 >= 0) B64_TABLE[b2 and 0x3F] else '=')
        }
        return out.toString()
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        val buf = ByteArrayOutputStream((clean.length * 3) / 4)
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = B64_TABLE.indexOf(clean[i++])
            val c1 = B64_TABLE.indexOf(clean[i++])
            val c2Ch = clean[i++]
            val c3Ch = clean[i++]
            val c2 = if (c2Ch == '=') -1 else B64_TABLE.indexOf(c2Ch)
            val c3 = if (c3Ch == '=') -1 else B64_TABLE.indexOf(c3Ch)
            if (c0 < 0 || c1 < 0) break
            buf.write(((c0 shl 2) or (c1 ushr 4)) and 0xFF)
            if (c2 >= 0) {
                buf.write((((c1 and 0x0F) shl 4) or (c2 ushr 2)) and 0xFF)
                if (c3 >= 0) {
                    buf.write((((c2 and 0x03) shl 6) or c3) and 0xFF)
                }
            }
        }
        return buf.toByteArray()
    }
}
