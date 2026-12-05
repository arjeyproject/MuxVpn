package com.cybermux.muxvpn.crypto

import java.math.BigInteger
import java.security.SecureRandom

/**
 * Pure-Kotlin X25519 (RFC 7748) key agreement for on-device Cloudflare WARP
 * account registration. Implemented with a Montgomery ladder over BigInteger
 * (key generation runs once, performance is not critical).
 * Verified against the official RFC 7748 section 6.1 test vectors in
 * Curve25519Test.
 */
object Curve25519 {

    private val P = BigInteger.TWO.pow(255).subtract(BigInteger.valueOf(19))
    private const val KEY_BYTES = 32

    /** Curve25519 base point u = 9. */
    private val BASE_POINT: ByteArray = ByteArray(KEY_BYTES).also { it[0] = 9 }

    /** (A - 2) / 4 for curve25519 with A = 486662. */
    private val A24 = BigInteger.valueOf(121665)

    /** X25519 scalar multiplication: k * u on Curve25519. */
    fun scalarMult(scalar: ByteArray, point: ByteArray): ByteArray {
        require(scalar.size == KEY_BYTES) { "X25519 scalar must be 32 bytes" }
        require(point.size == KEY_BYTES) { "X25519 point must be 32 bytes" }

        val k = decodeScalar(scalar)
        val x1 = decodeUCoordinate(point)

        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = false

        for (t in 254 downTo 0) {
            val kt = k.testBit(t)
            if (swap != kt) {
                var tmp = x2; x2 = x3; x3 = tmp
                tmp = z2; z2 = z3; z3 = tmp
            }
            swap = kt

            val a = x2.add(z2).mod(P)
            val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P)
            val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P)
            val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P)
            val cb = c.multiply(b).mod(P)
            val t0 = da.add(cb).mod(P)
            x3 = t0.multiply(t0).mod(P)
            val t1 = da.subtract(cb).mod(P)
            z3 = x1.multiply(t1.multiply(t1).mod(P)).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
        }
        if (swap) {
            val tmp = x2; x2 = x3; x3 = tmp
            val tmpZ = z2; z2 = z3; z3 = tmpZ
        }
        return encodeUCoordinate(x2.multiply(z2.modPow(P.subtract(BigInteger.TWO), P)).mod(P))
    }

    /** Generates a clamped X25519 private key and its public key. */
    fun generateKeyPair(random: SecureRandom = SecureRandom()): Pair<ByteArray, ByteArray> {
        val priv = ByteArray(KEY_BYTES).also { random.nextBytes(it) }
        priv[0] = (priv[0].toInt() and 248).toByte()
        priv[31] = ((priv[31].toInt() and 127) or 64).toByte()
        return priv to scalarMult(priv, BASE_POINT)
    }

    private fun decodeScalar(scalar: ByteArray): BigInteger {
        val clamped = scalar.copyOf()
        clamped[0] = (clamped[0].toInt() and 248).toByte()
        clamped[31] = ((clamped[31].toInt() and 127) or 64).toByte()
        return BigInteger(1, clamped.reversedArray())
    }

    private fun decodeUCoordinate(u: ByteArray): BigInteger {
        val masked = u.copyOf()
        masked[31] = (masked[31].toInt() and 127).toByte()
        return BigInteger(1, masked.reversedArray())
    }

    private fun encodeUCoordinate(value: BigInteger): ByteArray {
        val bytes = ByteArray(KEY_BYTES)
        var v = value
        for (i in 0 until KEY_BYTES) {
            // byteValueExact() throws for 128..255; low byte is a plain wrap.
            bytes[i] = v.and(BigInteger.valueOf(0xFF)).toInt().toByte()
            v = v.shiftRight(8)
        }
        return bytes
    }
}
