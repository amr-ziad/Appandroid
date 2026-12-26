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
        val prevLang = com.example.webrtccall.ui.WaslLocale.currentPreference
        try {
            com.example.webrtccall.ui.WaslLocale.currentPreference = com.example.webrtccall.ui.AppLanguage.ARABIC
            val now = 1_700_000_000_000L
            assertEquals("آخر ظهور قريبًا", CallStorage.formatSmartLastSeen(-1L, now))
            assertEquals("آخر ظهور منذ لحظات", CallStorage.formatSmartLastSeen(now - 20_000L, now))
            assertEquals("آخر ظهور منذ دقيقة", CallStorage.formatSmartLastSeen(now - 65_000L, now))
            assertEquals("آخر ظهور منذ 5 دقائق", CallStorage.formatSmartLastSeen(now - 5 * 60_000L, now))
            val twoHoursAgo = CallStorage.formatSmartLastSeen(now - 2 * 3_600_000L, now)
            assertTrue(twoHoursAgo.startsWith("آخر ظهور اليوم الساعة ") || twoHoursAgo.startsWith("آخر ظهور أمس الساعة "))
            val threeDaysAgo = CallStorage.formatSmartLastSeen(now - 3 * 86_400_000L, now)
            assertTrue(threeDaysAgo.startsWith("آخر ظهور ") && threeDaysAgo.contains("الساعة"))

            // Also verify English locale formatting
            com.example.webrtccall.ui.WaslLocale.currentPreference = com.example.webrtccall.ui.AppLanguage.ENGLISH
            assertEquals("Last seen recently", CallStorage.formatSmartLastSeen(-1L, now))
            assertEquals("Last seen just now", CallStorage.formatSmartLastSeen(now - 20_000L, now))
            assertEquals("Last seen 5m ago", CallStorage.formatSmartLastSeen(now - 5 * 60_000L, now))
        } finally {
            com.example.webrtccall.ui.WaslLocale.currentPreference = prevLang
        }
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

    @Test
    fun doubleRatchetForwardSecrecyAndSelfHealing() {
        val sharedRoot = ByteArray(32) { (it + 7).toByte() }
        val bobInitKp = com.example.webrtccall.security.WaslDoubleRatchetEngine.generateRatchetKeyPair()
        val alice = com.example.webrtccall.security.WaslDoubleRatchetEngine.initInitiator(sharedRoot, bobInitKp.public.encoded)
        val bob = com.example.webrtccall.security.WaslDoubleRatchetEngine.initResponder(sharedRoot, bobInitKp)

        val c1 = com.example.webrtccall.security.WaslDoubleRatchetEngine.encrypt(alice, "رسالة أولى سرية")
        val c2 = com.example.webrtccall.security.WaslDoubleRatchetEngine.encrypt(alice, "رسالة أولى سرية")
        assertTrue(c1.startsWith(com.example.webrtccall.security.WaslDoubleRatchetEngine.PREFIX_V4))
        assertTrue(c1 != c2) // Unique per-message ratchet key + IV

        // Out-of-order delivery: Bob receives c2 before c1
        assertEquals("رسالة أولى سرية", com.example.webrtccall.security.WaslDoubleRatchetEngine.decrypt(bob, c2))
        assertEquals("رسالة أولى سرية", com.example.webrtccall.security.WaslDoubleRatchetEngine.decrypt(bob, c1))

        // Bob replies -> triggers DH Ratchet self-healing on Alice
        val c3 = com.example.webrtccall.security.WaslDoubleRatchetEngine.encrypt(bob, "رد مشفر بعد تدوير المفتاح")
        assertEquals("رد مشفر بعد تدوير المفتاح", com.example.webrtccall.security.WaslDoubleRatchetEngine.decrypt(alice, c3))
    }

    @Test
    fun groupKeyRotationPreventsOldKeyDecryption() {
        val oldKey = com.example.webrtccall.security.GroupCryptoManager.generateRoomKeyBase64()
        val newKey = com.example.webrtccall.security.GroupCryptoManager.generateRoomKeyBase64()
        val cipherAfterKick = com.example.webrtccall.security.GroupCryptoManager.encryptWithKeyBase64(newKey, "سر بعد طرد العضو")
        assertEquals("سر بعد طرد العضو", com.example.webrtccall.security.GroupCryptoManager.decryptWithKeyBase64(newKey, cipherAfterKick))
        assertEquals(null, com.example.webrtccall.security.GroupCryptoManager.decryptWithKeyBase64(oldKey, cipherAfterKick))
    }

    @Test
    fun linkPreviewBlocksSsrfAndPrivateIps() {
        assertFalse(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("http://127.0.0.1/admin"))
        assertFalse(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("http://localhost:8080/secret"))
        assertFalse(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("http://192.168.1.1/router"))
        assertFalse(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("file:///etc/passwd"))
        assertTrue(com.example.webrtccall.media.LinkPreviewFetcher.isSafePublicUrl("https://example.com/article"))
    }

    @Test
    fun sealedSenderPaddingHidesMessageLength() {
        val shortMsg = "نعم"
        val mediumMsg = "هذه رسالة أطول بكثير لاختبار إخفاء حجم الرسالة عن السيرفر الأعمى"
        val paddedShort = com.example.webrtccall.security.SealedSenderEnvelope.padToBlockSize(shortMsg)
        val paddedMedium = com.example.webrtccall.security.SealedSenderEnvelope.padToBlockSize(mediumMsg)

        // Both must be padded to the exact same 256-byte block size!
        assertEquals(256, paddedShort.toByteArray(Charsets.UTF_8).size)
        assertEquals(256, paddedMedium.toByteArray(Charsets.UTF_8).size)
        assertEquals(shortMsg, com.example.webrtccall.security.SealedSenderEnvelope.unpad(paddedShort))
        assertEquals(mediumMsg, com.example.webrtccall.security.SealedSenderEnvelope.unpad(paddedMedium))
    }

    @Test
    fun blindRoomMetadataHidesGroupNameAndDescription() {
        val roomKey = com.example.webrtccall.security.GroupCryptoManager.generateRoomKeyBase64()
        val encMeta = com.example.webrtccall.security.GroupCryptoManager.encryptRoomMetadata(roomKey, "مجموعة سرية", "وصف خاص لا يراه السيرفر")
        assertTrue(encMeta.startsWith("WASL_GRP_META_V1:"))
        assertFalse(encMeta.contains("مجموعة سرية"))
        val dec = com.example.webrtccall.security.GroupCryptoManager.decryptRoomMetadata(roomKey, encMeta)
        assertEquals("مجموعة سرية" to "وصف خاص لا يراه السيرفر", dec)
    }

    @Test
    fun timeFormatHelperSupports12hAnd24hRealistically() {
        val prevLang = com.example.webrtccall.ui.WaslLocale.currentPreference
        try {
            com.example.webrtccall.ui.WaslLocale.currentPreference = com.example.webrtccall.ui.AppLanguage.ARABIC
            val cal = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.DECEMBER, 21, 13, 25, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val tsAfternoon = cal.timeInMillis
            assertEquals("1:25 م", com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(tsAfternoon, is24Hour = false))
            assertEquals("13:25", com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(tsAfternoon, is24Hour = true))

            val calMorning = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.DECEMBER, 21, 0, 5, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            assertEquals("12:05 ص", com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(calMorning.timeInMillis, is24Hour = false))

            val now = tsAfternoon + 3 * 3_600_000L
            assertEquals(
                "آخر ظهور اليوم الساعة 1:25 م",
                com.example.webrtccall.ui.TimeFormatHelper.formatSmartLastSeen(tsAfternoon, now, is24Hour = false)
            )

            // English 12h AM/PM verification
            com.example.webrtccall.ui.WaslLocale.currentPreference = com.example.webrtccall.ui.AppLanguage.ENGLISH
            assertEquals("1:25 PM", com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(tsAfternoon, is24Hour = false))
            assertEquals("12:05 AM", com.example.webrtccall.ui.TimeFormatHelper.formatClockTime(calMorning.timeInMillis, is24Hour = false))
            assertEquals(
                "Last seen today at 1:25 PM",
                com.example.webrtccall.ui.TimeFormatHelper.formatSmartLastSeen(tsAfternoon, now, is24Hour = false)
            )
        } finally {
            com.example.webrtccall.ui.WaslLocale.currentPreference = prevLang
        }
    }

    @Test
    fun realQrCodeEncoderProducesValidIso18004Matrix() {
        val qr = com.example.webrtccall.security.RealQrCodeEncoder.encode("wasl://add?p=+970599123456&u=amr")
        assertTrue(qr.version in 1..8)
        assertEquals(17 + 4 * qr.version, qr.size)
        // Verify top-left 7x7 Finder Pattern (outer ring black, inner 3x3 black, separator white)
        assertTrue(qr.get(0, 0) && qr.get(0, 6) && qr.get(6, 0) && qr.get(6, 6))
        assertTrue(qr.get(3, 3))
        assertFalse(qr.get(1, 1))
        assertFalse(qr.get(7, 0)) // White separator
        // Verify top-right & bottom-left finder centers
        assertTrue(qr.get(3, qr.size - 4))
        assertTrue(qr.get(qr.size - 4, 3))
        // Verify dark module at (size - 8, 8)
        assertTrue(qr.get(qr.size - 8, 8))
    }

    @Test
    fun performanceBenchmark_hotPathsStayUnderBudget() {
        val startNs = System.nanoTime()
        val now = 1_700_000_000_000L
        repeat(1000) { i ->
            CallStorage.normalizePhone("+970 599-123-${456 + (i % 100)}")
            com.example.webrtccall.ui.TimeFormatHelper.formatSmartLastSeen(now - (i * 1000L), now)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue("Expected 1000 hot-path formatting/normalization ops < 500ms, was ${elapsedMs}ms", elapsedMs < 500L)
    }

    @Test
    fun multiHopMeshProtocolEnforcesTtlDeduplicationAndLoRaFraming() {
        val now = 1_750_000_000_000L
        val pkt = com.example.webrtccall.service.WaslMeshProtocol.MeshPacket(
            packetId = "pkt1234567890abc",
            recipientHash = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("+970599123456"),
            ttl = 3,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + 60_000L,
            encryptedPayload = "WASL_GRP_E2EE_V1:iv123:cipher456"
        )
        // Compact LoRa wire frame round-trip
        val wire = com.example.webrtccall.service.WaslMeshProtocol.encodeWireFrame(pkt)
        val decoded = com.example.webrtccall.service.WaslMeshProtocol.decodeWireFrame(wire)
        assertEquals(pkt, decoded)

        // Multi-hop TTL decrement stops at 1 -> null
        val hop1 = pkt.nextHopPacket()!!
        assertEquals(2, hop1.ttl)
        assertEquals(1, hop1.hops)
        val hop2 = hop1.nextHopPacket()!!
        assertEquals(1, hop2.ttl)
        assertEquals(2, hop2.hops)
        assertNull(hop2.nextHopPacket())

        // Deduplication cache blocks loops
        val seen = com.example.webrtccall.service.WaslMeshProtocol.SeenPacketCache(10)
        assertTrue(seen.markIfNew(pkt.packetId))
        assertFalse(seen.markIfNew(pkt.packetId))

        // Internet Bridge packet framing round-trip
        val bridgePkt = com.example.webrtccall.service.WaslMeshProtocol.MeshPacket(
            packetId = "br_abcdef1234567",
            recipientHash = "INTERNET_BRIDGE",
            ttl = 7,
            hops = 1,
            createdAtMillis = now,
            expiresAtMillis = now + 86_400_000L,
            encryptedPayload = "BRIDGE|+970599123456|WASL_SEALED_V1:xyz"
        )
        assertEquals(
            bridgePkt,
            com.example.webrtccall.service.WaslMeshProtocol.decodeWireFrame(
                com.example.webrtccall.service.WaslMeshProtocol.encodeWireFrame(bridgePkt)
            )
        )
    }

    @Test
    fun extendedHopMeshAndPhonePrefixHashWorkCorrectly() {
        assertEquals(64, com.example.webrtccall.service.WaslMeshProtocol.DEFAULT_TTL)
        assertEquals(128, com.example.webrtccall.service.WaslMeshProtocol.MAX_TTL)

        // Phone prefix resilience: +970 / 00970 / 05x must hash identically for Direct P2P Delivery
        val h1 = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("+970599123456")
        val h2 = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("0599123456")
        val h3 = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("00970599123456")
        assertEquals(h1, h2)
        assertEquals(h2, h3)

        // 128-hop wire frame round-trip must preserve full TTL
        val now = 1_750_000_000_000L
        val highHopPkt = com.example.webrtccall.service.WaslMeshProtocol.MeshPacket(
            packetId = "dm_128hop_test01",
            recipientHash = h1,
            ttl = 128,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + 60_000L,
            encryptedPayload = "BRIDGE|+970599123456|WASL_SEALED_V1:payload"
        )
        val decoded = com.example.webrtccall.service.WaslMeshProtocol.decodeWireFrame(
            com.example.webrtccall.service.WaslMeshProtocol.encodeWireFrame(highHopPkt)
        )
        assertEquals(128, decoded?.ttl)
        assertEquals(h1, decoded?.recipientHash)
    }

    @Test
    fun offlineKeyExchangeAckAndCallSignalingFramingWork() {
        // 1. Zero-Internet First-Contact QR/NFC key exchange card round-trip
        val uri = com.example.webrtccall.service.WaslMeshProtocol.buildOfflineKeyUri(
            phone = "+970599123456",
            displayName = "أحمد المحلي",
            publicKeyBase64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef"
        )
        assertTrue(uri.startsWith("wasl-key://exchange?"))
        val card = com.example.webrtccall.service.WaslMeshProtocol.parseOfflineKeyUri(uri)
        assertEquals("+970599123456", card?.phone)
        assertEquals("أحمد المحلي", card?.displayName)
        assertEquals("MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef", card?.publicKeyBase64)
        assertNull(com.example.webrtccall.service.WaslMeshProtocol.parseOfflineKeyUri("https://evil.com"))

        // 2. Reverse Offline Delivery Receipt (✓✓ ACK) & Call Signaling wire frames
        val now = 1_750_000_000_000L
        val ackPkt = com.example.webrtccall.service.WaslMeshProtocol.MeshPacket(
            packetId = "ack_1234567890ab",
            recipientHash = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("+970599123456"),
            ttl = 20,
            hops = 3,
            createdAtMillis = now,
            expiresAtMillis = now + 60_000L,
            encryptedPayload = "${com.example.webrtccall.service.WaslMeshProtocol.ACK_PAYLOAD_PREFIX}msg_999"
        )
        assertEquals(
            ackPkt,
            com.example.webrtccall.service.WaslMeshProtocol.decodeWireFrame(
                com.example.webrtccall.service.WaslMeshProtocol.encodeWireFrame(ackPkt)
            )
        )

        val sigPkt = com.example.webrtccall.service.WaslMeshProtocol.MeshPacket(
            packetId = "sig_1234567890ab",
            recipientHash = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("0599123456"),
            ttl = 6,
            hops = 0,
            createdAtMillis = now,
            expiresAtMillis = now + 60_000L,
            encryptedPayload = "${com.example.webrtccall.service.WaslMeshProtocol.CALL_SIG_PAYLOAD_PREFIX}WASL_GRP_E2EE_V1:iv:ct"
        )
        assertEquals(
            sigPkt,
            com.example.webrtccall.service.WaslMeshProtocol.decodeWireFrame(
                com.example.webrtccall.service.WaslMeshProtocol.encodeWireFrame(sigPkt)
            )
        )
    }

    @Test
    fun signedKillSwitchAckAndProximityVaultStrengthWork() {
        val recipHash = com.example.webrtccall.service.WaslMeshProtocol.computeRecipientHash("+970599123456")
        val token = com.example.webrtccall.service.WaslMeshProtocol.computeSignedAckToken("msg_777", recipHash)
        assertTrue(com.example.webrtccall.service.WaslMeshProtocol.verifySignedAckToken("msg_777", recipHash, token))
        // Forged ACK for another message or tampered token must fail!
        assertFalse(com.example.webrtccall.service.WaslMeshProtocol.verifySignedAckToken("msg_888", recipHash, token))
        assertFalse(com.example.webrtccall.service.WaslMeshProtocol.verifySignedAckToken("msg_777", recipHash, "0000000000000000"))

        // Proximity Vault strong password validation & PBKDF2-120k derivation
        assertFalse(com.example.webrtccall.security.ProximityVaultGate.isStrongPassword("12345678"))
        assertFalse(com.example.webrtccall.security.ProximityVaultGate.isStrongPassword("weak"))
        assertTrue(com.example.webrtccall.security.ProximityVaultGate.isStrongPassword("Wasl#2026"))
        val salt = ByteArray(16) { it.toByte() }
        val k1 = com.example.webrtccall.security.ProximityVaultGate.derivePbkdf2("Wasl#2026", salt)
        val k2 = com.example.webrtccall.security.ProximityVaultGate.derivePbkdf2("Wasl#2026", salt)
        assertEquals(32, k1.size)
        assertTrue(k1.contentEquals(k2))
    }

    @Test
    fun pureKotlinQrEncoderAndDecoderRoundTripFullOfflineKeyCard() {
        val fullKeyUri = com.example.webrtccall.service.WaslMeshProtocol.buildOfflineKeyUri(
            phone = "+970599123456",
            displayName = "أحمد وصل",
            publicKeyBase64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEabcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ01234567"
        )
        // 1. Matrix-level encode -> decode round-trip (Version 9/10, >150 bytes!)
        val matrix = com.example.webrtccall.security.RealQrCodeEncoder.encode(fullKeyUri)
        val decodedFromMatrix = com.example.webrtccall.security.RealQrCodeDecoder.decodeMatrix(matrix)
        assertEquals(fullKeyUri, decodedFromMatrix)

        // 2. Simulated Camera NV21 grayscale frame -> Finder pattern detection -> decode round-trip!
        val scale = 4
        val quiet = 4
        val dim = (matrix.size + quiet * 2) * scale
        val luma = ByteArray(dim * dim) { 240.toByte() }
        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.get(r, c)) {
                    val sy = (r + quiet) * scale
                    val sx = (c + quiet) * scale
                    for (dy in 0 until scale) {
                        for (dx in 0 until scale) {
                            luma[(sy + dy) * dim + (sx + dx)] = 15.toByte()
                        }
                    }
                }
            }
        }
        val decodedFromCamera = com.example.webrtccall.security.RealQrCodeDecoder.decodeGrayscale(luma, dim, dim)
        assertEquals(fullKeyUri, decodedFromCamera)
    }

    @Test
    fun richChatChecklistsAlbumsVideoNotesAndLanMigrationWork() {
        // 1. Interactive Checklist encode/parse/toggle
        val cl = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeChecklist(
            "مهام الفريق",
            listOf(false to "تجهيز الشبكة", true to "اختبار الأمان")
        )
        val parsedCl = com.example.webrtccall.ui.components.WaslRichChatCodec.parseChecklist(cl)!!
        assertEquals("مهام الفريق", parsedCl.title)
        assertEquals(2, parsedCl.items.size)
        assertFalse(parsedCl.items[0].first)
        val toggled = com.example.webrtccall.ui.components.WaslRichChatCodec.toggleChecklistItem(cl, 0)!!
        assertTrue(com.example.webrtccall.ui.components.WaslRichChatCodec.parseChecklist(toggled)!!.items[0].first)

        // 2. Multi-Photo Media Album encode/parse
        val alb = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeAlbum("رحلة اليوم", listOf("ref1", "ref2", "ref3"))
        val parsedAlb = com.example.webrtccall.ui.components.WaslRichChatCodec.parseAlbum(alb)!!
        assertEquals("رحلة اليوم", parsedAlb.caption)
        assertEquals(listOf("ref1", "ref2", "ref3"), parsedAlb.mediaRefs)

        // 3. Circular Video Note encode/parse
        val vn = com.example.webrtccall.ui.components.WaslRichChatCodec.encodeVideoNote(15, "content://vid/1")
        val parsedVn = com.example.webrtccall.ui.components.WaslRichChatCodec.parseVideoNote(vn)!!
        assertEquals(15, parsedVn.durationSec)
        assertEquals("content://vid/1", parsedVn.mediaRef)

        // 4. Zero-Cloud LAN Migration QR parsing
        val mig = com.example.webrtccall.service.WaslLanMigrationManager.parseMigrationQr(
            "wasl-migrate://lan?ip=192.168.1.44&port=48735&k=AbCdEfGhIjKlMnOpQrStUvWx"
        )!!
        assertEquals("192.168.1.44", mig.ip)
        assertEquals(48735, mig.port)
        assertEquals("AbCdEfGhIjKlMnOpQrStUvWx", mig.passphrase)
    }
}
