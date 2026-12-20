package com.example.webrtccall.security

import java.security.MessageDigest

/**
 * Generates a Signal-style 60-digit Safety Number (12 groups of 5 digits)
 * and a deterministic 15x15 visual verification matrix from both peers' public keys
 * (or phone fallback when peer key hasn't synced yet).
 */
object SafetyNumberHelper {

    data class SafetyNumberBundle(
        val groups: List<String>,          // 12 groups of 5 digits
        val matrixSize: Int,               // 15x15 visual matrix
        val matrixBits: BooleanArray,      // length = matrixSize * matrixSize
        val hasHardwareKeys: Boolean
    )

    fun compute(
        myPhone: String,
        myPublicKeyB64: String,
        peerPhone: String,
        peerPublicKeyB64: String?
    ): SafetyNumberBundle {
        val hasKeys = !peerPublicKeyB64.isNullOrBlank() && myPublicKeyB64.isNotBlank()
        val left = if (hasKeys) myPublicKeyB64.trim() else myPhone.trim()
        val right = if (hasKeys) peerPublicKeyB64!!.trim() else peerPhone.trim()

        // Sort lexicographically so both devices produce the exact same Safety Number
        val pair = listOf(left, right).sorted()
        val seed = "WASL_SAFETY_V1:${pair[0]}::${pair[1]}".toByteArray(Charsets.UTF_8)

        val digest1 = sha256(seed)
        val digest2 = sha256(digest1 + seed)
        val combined = digest1 + digest2 // 64 bytes

        // 12 groups of 5 digits (60 digits total)
        val groups = List(12) { idx ->
            val offset = idx * 5
            var acc = 0L
            for (b in 0 until 5) {
                acc = (acc shl 8) or (combined[(offset + b) % combined.size].toLong() and 0xFFL)
            }
            val fiveDigits = (acc and 0x7FFFFFFFFFFFFFFFL) % 100_000L
            "%05d".format(fiveDigits)
        }

        // Deterministic 15x15 QR-like visual verification matrix with corner finder squares
        val size = 15
        val bits = BooleanArray(size * size)
        var bitIdx = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                bits[r * size + c] = when {
                    isFinderSquare(r, c, 0, 0) -> isFinderFilled(r, c, 0, 0)
                    isFinderSquare(r, c, 0, size - 4) -> isFinderFilled(r, c, 0, size - 4)
                    isFinderSquare(r, c, size - 4, 0) -> isFinderFilled(r, c, size - 4, 0)
                    else -> {
                        val byteVal = combined[(bitIdx / 8) % combined.size].toInt() and 0xFF
                        val bit = ((byteVal shr (bitIdx % 8)) and 1) == 1
                        bitIdx++
                        bit
                    }
                }
            }
        }

        return SafetyNumberBundle(
            groups = groups,
            matrixSize = size,
            matrixBits = bits,
            hasHardwareKeys = hasKeys
        )
    }

    private fun isFinderSquare(r: Int, c: Int, top: Int, left: Int): Boolean {
        return r in top until (top + 4) && c in left until (left + 4)
    }

    private fun isFinderFilled(r: Int, c: Int, top: Int, left: Int): Boolean {
        val dr = r - top
        val dc = c - left
        return dr == 0 || dr == 3 || dc == 0 || dc == 3 || (dr in 1..2 && dc in 1..2 && (dr == dc))
    }

    private fun sha256(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input)
    }
}
