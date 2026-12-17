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
}
