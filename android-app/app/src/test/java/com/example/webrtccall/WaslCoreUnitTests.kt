package com.example.webrtccall

import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.security.GroupCryptoManager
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
}
