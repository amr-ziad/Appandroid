package com.example.webrtccall

import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.security.DeviceCryptoManager
import com.example.webrtccall.security.GroupCryptoManager
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated Unit & Security Tests for Wasl core cryptography and prefix-agnostic phone matching.
 */
class WaslCoreUnitTests {

    @Test
    fun prefixAgnosticPhoneMatching_handlesAllRegionalFormats() {
        assertTrue(CallStorage.phonesMatch("+970599123456", "+972599123456"))
        assertTrue(CallStorage.phonesMatch("+970599123456", "0599123456"))
        assertTrue(CallStorage.phonesMatch("+970599123456", "00970599123456"))
        assertTrue(CallStorage.phonesMatch("+970 59-912-3456", "٠٥٩٩١٢٣٤٥٦"))
        assertFalse(CallStorage.phonesMatch("+970599123456", "+970599999999"))
    }

    @Test
    fun findSavedContactName_matchesAcrossCountryPrefixes() {
        val saved = mapOf("0599123456" to "أحمد", "+966501112222" to "خالد")
        assertEquals("أحمد", CallStorage.findSavedContactName("+970599123456", saved))
        assertEquals("أحمد", CallStorage.findSavedContactName("+972599123456", saved))
        assertEquals("خالد", CallStorage.findSavedContactName("0501112222", saved))
        assertNull(CallStorage.findSavedContactName("+970591000000", saved))
    }

    @Test
    fun groupE2ee_encryptsAndDecryptsRoundTripAndRejectsTampering() {
        val key = GroupCryptoManager.generateRoomKeyBase64()
        val secret = "رسالة سرية مشفّرة بالكامل داخل مجموعة وَصل 🔒"
        val cipher1 = GroupCryptoManager.encryptWithKeyBase64(key, secret)
        val cipher2 = GroupCryptoManager.encryptWithKeyBase64(key, secret)

        // Random 12-byte IV guarantees semantic security (distinct ciphertexts for identical plaintext)
        assertTrue(cipher1.startsWith(GroupCryptoManager.PREFIX))
        assertNotEquals(cipher1, cipher2)
        assertEquals(secret, GroupCryptoManager.decryptWithKeyBase64(key, cipher1))
        assertEquals(secret, GroupCryptoManager.decryptWithKeyBase64(key, cipher2))

        // Wrong key or tampered ciphertext must fail AES-GCM authentication tag verification
        val wrongKey = GroupCryptoManager.generateRoomKeyBase64()
        assertNull(GroupCryptoManager.decryptWithKeyBase64(wrongKey, cipher1))
        val tampered = cipher1.dropLast(2) + "AA"
        assertNull(GroupCryptoManager.decryptWithKeyBase64(key, tampered))
    }

    @Test
    fun smartLastSeen_formatsMomentsMinutesHoursDaysAndReciprocalPrivacy() {
        val now = 1_700_000_000_000L
        assertEquals("آخر ظهور قريبًا", CallStorage.formatSmartLastSeen(-1L, now))
        assertEquals("آخر ظهور منذ لحظات", CallStorage.formatSmartLastSeen(now - 20_000L, now))
        assertEquals("آخر ظهور منذ دقيقة", CallStorage.formatSmartLastSeen(now - 65_000L, now))
        assertEquals("آخر ظهور منذ 5 دقائق", CallStorage.formatSmartLastSeen(now - 5 * 60_000L, now))
        assertEquals("آخر ظهور منذ ساعتين", CallStorage.formatSmartLastSeen(now - 2 * 3_600_000L, now))
        assertEquals("آخر ظهور منذ 3 أيام", CallStorage.formatSmartLastSeen(now - 3 * 86_400_000L, now))
    }

    @Test
    fun hashedContactDiscovery_producesIdenticalSha256AcrossPrefixes() {
        val h1 = CallStorage.hashPhoneCoreSha256("+970599123456")
        val h2 = CallStorage.hashPhoneCoreSha256("+972599123456")
        val h3 = CallStorage.hashPhoneCoreSha256("0599123456")
        assertEquals(64, h1?.length)
        assertEquals(h1, h2)
        assertEquals(h2, h3)
    }

    @Test
    fun recoveryKeyHash_isCaseAndWhitespaceInsensitiveAnd64HexChars() {
        val h1 = DeviceCryptoManager.hashRecoveryKey("WASL-ABCD-1234-EFGH")
        val h2 = DeviceCryptoManager.hashRecoveryKey("  wasl-abcd-1234-efgh ")
        val h3 = DeviceCryptoManager.hashRecoveryKey("WASL-XXXX-9999-YYYY")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun ecdsaChallengeResponse_verifiesValidSignatureAndRejectsForgedNonce() {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val pair = kpg.generateKeyPair()
        val nonce = "wasl_challenge_nonce_9f8e7d6c"

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(nonce.toByteArray(StandardCharsets.UTF_8))
        val sig = signer.sign()

        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(pair.public)
        verifier.update(nonce.toByteArray(StandardCharsets.UTF_8))
        assertTrue(verifier.verify(sig))

        val forgedVerifier = Signature.getInstance("SHA256withECDSA")
        forgedVerifier.initVerify(pair.public)
        forgedVerifier.update("forged_nonce".toByteArray(StandardCharsets.UTF_8))
        assertFalse(forgedVerifier.verify(sig))
    }

    @Test
    fun mergeRooms_preservesLocalRoomsAfterServerRestartAndUnionsMessages() {
        val m1 = RoomMessage(id = "m1", roomId = "r1", senderPhone = "+970599111111", senderName = "أحمد", text = "أهلاً", timestampMillis = 1000L)
        val m2 = RoomMessage(id = "m2", roomId = "r1", senderPhone = "+970599222222", senderName = "خالد", text = "مرحباً", timestampMillis = 2000L)
        val localRoom1 = ChatRoom(id = "r1", name = "مجموعة العمل", isChannel = false, ownerPhone = "+970599111111", members = listOf("+970599111111"), memberCount = 1, messages = listOf(m1))
        val localOnlyRoom = ChatRoom(id = "r2", name = "العائلة", isChannel = false, ownerPhone = "+970599111111", members = listOf("+970599111111"), memberCount = 1, messages = emptyList())
        val remoteRoom1 = ChatRoom(id = "r1", name = "مجموعة العمل", isChannel = false, ownerPhone = "+970599111111", members = listOf("+970599111111", "+970599222222"), memberCount = 2, messages = listOf(m2))

        // Server restarted and lost r2; merge must keep r2 and union m1+m2 for r1!
        val merged = CallStorage.mergeRooms(listOf(localRoom1, localOnlyRoom), listOf(remoteRoom1))
        assertEquals(2, merged.size)
        val r1 = merged.first { it.id == "r1" }
        assertEquals(listOf("m1", "m2"), r1.messages.map { it.id })
        assertEquals(2, r1.memberCount)
        assertTrue(merged.any { it.id == "r2" })

        // Explicitly left room must stay removed
        val mergedAfterLeave = CallStorage.mergeRooms(listOf(localRoom1, localOnlyRoom), listOf(remoteRoom1), setOf("r2"))
        assertEquals(1, mergedAfterLeave.size)
        assertFalse(mergedAfterLeave.any { it.id == "r2" })
    }
}
