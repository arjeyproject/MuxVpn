package com.cybermux.muxvpn.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Official RFC 7748 section 6.1 X25519 test vectors. */
class Curve25519Test {

    private fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    @Test
    fun `alice public key matches RFC 7748`() {
        val alicePriv = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val expected = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        assertEquals(expected, Curve25519.scalarMult(alicePriv, ByteArray(32).also { it[0] = 9 }).toHex())
    }

    @Test
    fun `bob public key matches RFC 7748`() {
        val bobPriv = hex("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val expected = "de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f"
        assertEquals(expected, Curve25519.scalarMult(bobPriv, ByteArray(32).also { it[0] = 9 }).toHex())
    }

    @Test
    fun `shared secret matches RFC 7748 both directions`() {
        val alicePriv = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val bobPriv = hex("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val alicePub = hex("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a")
        val bobPub = hex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expected = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"
        assertEquals(expected, Curve25519.scalarMult(alicePriv, bobPub).toHex())
        assertEquals(expected, Curve25519.scalarMult(bobPriv, alicePub).toHex())
    }

    @Test
    fun `generated keypair produces a valid shared secret`() {
        val (privA, pubA) = Curve25519.generateKeyPair()
        val (privB, pubB) = Curve25519.generateKeyPair()
        assertArrayEquals(Curve25519.scalarMult(privA, pubB), Curve25519.scalarMult(privB, pubA))
        assertEquals(32, pubA.size)
        assertEquals(32, privA.size)
    }
}
