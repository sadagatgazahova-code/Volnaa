package com.kaushalvasava.apps.instagram.crypto

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VolnaCryptoTest {
    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    @Test
    fun rfc7748X25519TestVector() {
        val alicePriv = hexToBytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val bobPub = hexToBytes("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expectedShared = hexToBytes("4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742")
        val actual = VolnaCrypto.x25519(alicePriv, bobPub)
        assertContentEquals(expectedShared, actual)
    }

    @Test
    fun sealAndOpenRoundTripAndTamperRejection() {
        val bob = VolnaCrypto.generateKeyPair()
        val aad = "12340:12341".encodeToByteArray()
        val envelope = VolnaCrypto.sealMessage("Привет из Волны", bob.publicKey, aad)
        val opened = VolnaCrypto.openMessage(envelope, bob.privateKey, bob.publicKey, aad)
        assertEquals("Привет из Волны", opened)

        // Tampered AAD must fail Poly1305 authentication
        val wrongAad = VolnaCrypto.openMessage(envelope, bob.privateKey, bob.publicKey, "wrong".encodeToByteArray())
        assertNull(wrongAad)
    }

    @Test
    fun bucketPaddingHidesMessageLength() {
        val shortPad = VolnaCrypto.padMessage("hi".encodeToByteArray())
        val mediumPad = VolnaCrypto.padMessage("a".repeat(200).encodeToByteArray())
        assertEquals(256, shortPad.size)
        assertEquals(256, mediumPad.size)
        assertEquals("hi", VolnaCrypto.unpadMessage(shortPad)?.decodeToString())
    }
}
