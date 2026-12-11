package com.kaushalvasava.apps.instagram.crypto

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Multiplatform cryptographic engine for Volna.
 * Implements RFC 7748 X25519 key agreement, RFC 8439 ChaCha20-Poly1305 AEAD,
 * FIPS 180-4 SHA-256, RFC 2104 HMAC-SHA256, RFC 5869 HKDF-SHA256, and
 * 256-byte bucket traffic padding so servers and network observers cannot read
 * messages or infer message lengths.
 */
@Serializable
data class VolnaEnvelope(
    val ephemeralPubKey: String,
    val nonce: String,
    val ciphertext: String,
)

data class IdentityKeyPair(
    val privateKey: ByteArray,
    val publicKey: ByteArray,
)

object VolnaCrypto {
    private const val PADDING_BUCKET = 256
    private val MSG_INFO = "volna-e2ee-v1".encodeToByteArray()

    fun generateKeyPair(): IdentityKeyPair {
        val priv = secureRandomBytes(32)
        priv[0] = (priv[0].toInt() and 248).toByte()
        priv[31] = ((priv[31].toInt() and 127) or 64).toByte()
        val pub = x25519Base(priv)
        return IdentityKeyPair(priv, pub)
    }

    fun derivePublicKey(privateKey: ByteArray): ByteArray = x25519Base(privateKey)

    fun sealMessage(
        plaintext: String,
        recipientPublicKey: ByteArray,
        associatedData: ByteArray = ByteArray(0),
    ): VolnaEnvelope {
        require(recipientPublicKey.size == 32) { "Invalid X25519 public key length" }
        val ephemeral = generateKeyPair()
        val shared = x25519(ephemeral.privateKey, recipientPublicKey)
        val salt = ephemeral.publicKey + recipientPublicKey
        val aeadKey = hkdfSha256(ikm = shared, salt = salt, info = MSG_INFO, length = 32)
        val nonce = secureRandomBytes(12)
        val padded = padMessage(plaintext.encodeToByteArray())
        val ct = chacha20Poly1305Encrypt(aeadKey, nonce, padded, associatedData)
        // Best-effort zeroization of ephemeral secrets
        ephemeral.privateKey.fill(0)
        shared.fill(0)
        aeadKey.fill(0)
        return VolnaEnvelope(
            ephemeralPubKey = base64UrlEncode(ephemeral.publicKey),
            nonce = base64UrlEncode(nonce),
            ciphertext = base64UrlEncode(ct),
        )
    }

    fun openMessage(
        envelope: VolnaEnvelope,
        recipientPrivateKey: ByteArray,
        recipientPublicKey: ByteArray,
        associatedData: ByteArray = ByteArray(0),
    ): String? {
        return try {
            val ephPub = base64UrlDecode(envelope.ephemeralPubKey)
            val nonce = base64UrlDecode(envelope.nonce)
            val ct = base64UrlDecode(envelope.ciphertext)
            if (ephPub.size != 32 || nonce.size != 12 || ct.size < 16) return null
            val shared = x25519(recipientPrivateKey, ephPub)
            val salt = ephPub + recipientPublicKey
            val aeadKey = hkdfSha256(ikm = shared, salt = salt, info = MSG_INFO, length = 32)
            val padded = chacha20Poly1305Decrypt(aeadKey, nonce, ct, associatedData)
            shared.fill(0)
            aeadKey.fill(0)
            if (padded == null) return null
            unpadMessage(padded)?.decodeToString()
        } catch (_: Throwable) {
            null
        }
    }

    // --- 256-byte bucket padding to resist traffic-size analysis ---

    fun padMessage(raw: ByteArray): ByteArray {
        require(raw.size <= 65535) { "Message too large" }
        val totalMin = raw.size + 2
        val targetLen = ((totalMin + PADDING_BUCKET - 1) / PADDING_BUCKET) * PADDING_BUCKET
        val out = ByteArray(targetLen)
        out[0] = ((raw.size ushr 8) and 0xFF).toByte()
        out[1] = (raw.size and 0xFF).toByte()
        raw.copyInto(out, destinationOffset = 2)
        val padLen = targetLen - totalMin
        if (padLen > 0) {
            secureRandomBytes(padLen).copyInto(out, destinationOffset = totalMin)
        }
        return out
    }

    fun unpadMessage(padded: ByteArray): ByteArray? {
        if (padded.size < 2) return null
        val len = ((padded[0].toInt() and 0xFF) shl 8) or (padded[1].toInt() and 0xFF)
        if (2 + len > padded.size) return null
        return padded.copyOfRange(2, 2 + len)
    }

    // --- RFC 7748 X25519 (TweetNaCl 16-limb constant-time ladder) ---

    fun x25519Base(scalar: ByteArray): ByteArray {
        val base = ByteArray(32)
        base[0] = 9
        return x25519(scalar, base)
    }

    fun x25519(scalar: ByteArray, point: ByteArray): ByteArray {
        require(scalar.size == 32 && point.size == 32)
        val z = scalar.copyOf()
        z[0] = (z[0].toInt() and 248).toByte()
        z[31] = ((z[31].toInt() and 127) or 64).toByte()

        val x = LongArray(16)
        val a = LongArray(16)
        val b = LongArray(16)
        val c = LongArray(16)
        val d = LongArray(16)
        val e = LongArray(16)
        val f = LongArray(16)

        unpack25519(x, point)
        x.copyInto(b)
        a[0] = 1
        d[0] = 1

        for (i in 254 downTo 0) {
            val bit = ((z[i ushr 3].toInt() ushr (i and 7)) and 1).toLong()
            sel25519(a, b, bit)
            sel25519(c, d, bit)
            add25519(e, a, c)
            sub25519(a, a, c)
            add25519(c, b, d)
            sub25519(b, b, d)
            mul25519(d, e, e)
            mul25519(f, a, a)
            mul25519(a, c, a)
            mul25519(c, b, e)
            add25519(e, a, c)
            sub25519(a, a, c)
            mul25519(b, a, a)
            sub25519(c, d, f)
            mul25519(a, c, GF_121665)
            add25519(a, a, d)
            mul25519(c, c, a)
            mul25519(a, d, f)
            mul25519(d, b, x)
            mul25519(b, e, e)
            sel25519(a, b, bit)
            sel25519(c, d, bit)
        }

        val inv = LongArray(16)
        inv25519(inv, c)
        val res = LongArray(16)
        mul25519(res, a, inv)
        return pack25519(res)
    }

    private val GF_121665 = longArrayOf(0xDB41, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

    private fun unpack25519(o: LongArray, n: ByteArray) {
        for (i in 0 until 16) {
            o[i] = ((n[2 * i].toInt() and 0xFF) + ((n[2 * i + 1].toInt() and 0xFF) shl 8)).toLong()
        }
        o[15] = o[15] and 0x7FFF
    }

    private fun carry25519(o: LongArray) {
        for (i in 0 until 16) {
            o[i] += 1L shl 16
            val c = o[i] shr 16
            o[(i + 1) and 15] += (c - 1) * if (i == 15) 38L else 1L
            o[i] -= c shl 16
        }
    }

    private fun sel25519(p: LongArray, q: LongArray, b: Long) {
        val c = -b
        for (i in 0 until 16) {
            val t = c and (p[i] xor q[i])
            p[i] = p[i] xor t
            q[i] = q[i] xor t
        }
    }

    private fun pack25519(n: LongArray): ByteArray {
        val m = LongArray(16)
        val t = n.copyOf()
        carry25519(t)
        carry25519(t)
        carry25519(t)
        for (j in 0 until 2) {
            m[0] = t[0] - 0xFFED
            for (i in 1 until 15) {
                m[i] = t[i] - 0xFFFF - ((m[i - 1] shr 16) and 1)
                m[i - 1] = m[i - 1] and 0xFFFF
            }
            m[15] = t[15] - 0x7FFF - ((m[14] shr 16) and 1)
            val b = (m[15] shr 16) and 1
            m[14] = m[14] and 0xFFFF
            sel25519(t, m, 1 - b)
        }
        val out = ByteArray(32)
        for (i in 0 until 16) {
            out[2 * i] = (t[i] and 0xFF).toByte()
            out[2 * i + 1] = ((t[i] shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun add25519(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0 until 16) o[i] = a[i] + b[i]
    }

    private fun sub25519(o: LongArray, a: LongArray, b: LongArray) {
        for (i in 0 until 16) o[i] = a[i] - b[i]
    }

    private fun mul25519(o: LongArray, a: LongArray, b: LongArray) {
        val t = LongArray(31)
        for (i in 0 until 16) {
            for (j in 0 until 16) {
                t[i + j] += a[i] * b[j]
            }
        }
        for (i in 0 until 15) t[i] += 38L * t[i + 16]
        for (i in 0 until 16) o[i] = t[i]
        carry25519(o)
        carry25519(o)
    }

    private fun inv25519(o: LongArray, i: LongArray) {
        val c = i.copyOf()
        for (a in 253 downTo 0) {
            mul25519(c, c, c)
            if (a != 2 && a != 4) mul25519(c, c, i)
        }
        c.copyInto(o)
    }

    // --- RFC 8439 ChaCha20-Poly1305 AEAD ---

    fun chacha20Poly1305Encrypt(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray {
        require(key.size == 32 && nonce.size == 12)
        val otk = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val ciphertext = chacha20Xor(key, 1, nonce, plaintext)
        val macData = buildPoly1305Input(aad, ciphertext)
        val tag = poly1305Mac(otk, macData)
        otk.fill(0)
        return ciphertext + tag
    }

    fun chacha20Poly1305Decrypt(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray? {
        require(key.size == 32 && nonce.size == 12)
        if (ciphertextAndTag.size < 16) return null
        val ctLen = ciphertextAndTag.size - 16
        val ciphertext = ciphertextAndTag.copyOfRange(0, ctLen)
        val providedTag = ciphertextAndTag.copyOfRange(ctLen, ciphertextAndTag.size)
        val otk = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val macData = buildPoly1305Input(aad, ciphertext)
        val expectedTag = poly1305Mac(otk, macData)
        otk.fill(0)
        if (!constantTimeEquals(expectedTag, providedTag)) return null
        return chacha20Xor(key, 1, nonce, ciphertext)
    }

    private fun chacha20Xor(key: ByteArray, initialCounter: Int, nonce: ByteArray, input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var counter = initialCounter
        var offset = 0
        while (offset < input.size) {
            val block = chacha20Block(key, counter++, nonce)
            val take = minOf(64, input.size - offset)
            for (i in 0 until take) {
                out[offset + i] = (input[offset + i].toInt() xor block[i].toInt()).toByte()
            }
            offset += take
        }
        return out
    }

    private fun chacha20Block(key: ByteArray, counter: Int, nonce: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        for (i in 0 until 8) state[4 + i] = readIntLE(key, i * 4)
        state[12] = counter
        for (i in 0 until 3) state[13 + i] = readIntLE(nonce, i * 4)

        val w = state.copyOf()
        repeat(10) {
            qr(w, 0, 4, 8, 12); qr(w, 1, 5, 9, 13); qr(w, 2, 6, 10, 14); qr(w, 3, 7, 11, 15)
            qr(w, 0, 5, 10, 15); qr(w, 1, 6, 11, 12); qr(w, 2, 7, 8, 13); qr(w, 3, 4, 9, 14)
        }
        val out = ByteArray(64)
        for (i in 0 until 16) writeIntLE(out, i * 4, w[i] + state[i])
        return out
    }

    private fun qr(s: IntArray, a: Int, b: Int, c: Int, d: Int) {
        s[a] += s[b]; s[d] = (s[d] xor s[a]).rotateLeft(16)
        s[c] += s[d]; s[b] = (s[b] xor s[c]).rotateLeft(12)
        s[a] += s[b]; s[d] = (s[d] xor s[a]).rotateLeft(8)
        s[c] += s[d]; s[b] = (s[b] xor s[c]).rotateLeft(7)
    }

    private fun buildPoly1305Input(aad: ByteArray, ct: ByteArray): ByteArray {
        val aadPad = (16 - (aad.size % 16)) % 16
        val ctPad = (16 - (ct.size % 16)) % 16
        val out = ByteArray(aad.size + aadPad + ct.size + ctPad + 16)
        var p = 0
        aad.copyInto(out, p); p += aad.size + aadPad
        ct.copyInto(out, p); p += ct.size + ctPad
        writeLongLE(out, p, aad.size.toLong()); p += 8
        writeLongLE(out, p, ct.size.toLong())
        return out
    }

    private fun poly1305Mac(key: ByteArray, msg: ByteArray): ByteArray {
        val r0 = (readIntLE(key, 0).toLong() and 0x03FFFFFFL)
        val r1 = ((readIntLE(key, 3).toLong() ushr 2) and 0x03FFFF03L)
        val r2 = ((readIntLE(key, 6).toLong() ushr 4) and 0x03FFC0FFL)
        val r3 = ((readIntLE(key, 9).toLong() ushr 6) and 0x03F03FFFL)
        val r4 = ((readIntLE(key, 12).toLong() ushr 8) and 0x000FFFFFL)

        val s1 = r1 * 5L; val s2 = r2 * 5L; val s3 = r3 * 5L; val s4 = r4 * 5L
        var h0 = 0L; var h1 = 0L; var h2 = 0L; var h3 = 0L; var h4 = 0L

        var offset = 0
        while (offset < msg.size) {
            val take = minOf(16, msg.size - offset)
            val block = ByteArray(17)
            msg.copyInto(block, 0, offset, offset + take)
            block[take] = 1

            val t0 = readUIntLE(block, 0)
            val t1 = readUIntLE(block, 4)
            val t2 = readUIntLE(block, 8)
            val t3 = readUIntLE(block, 12)
            val hibit = (block[16].toLong() and 0xFFL) shl 24

            h0 += t0 and 0x03FFFFFFL
            h1 += ((t0 ushr 26) or (t1 shl 6)) and 0x03FFFFFFL
            h2 += ((t1 ushr 20) or (t2 shl 12)) and 0x03FFFFFFL
            h3 += ((t2 ushr 14) or (t3 shl 18)) and 0x03FFFFFFL
            h4 += (t3 ushr 8) or hibit

            val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            var d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            var d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            var d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            var d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0

            var c = d0 ushr 26; h0 = d0 and 0x03FFFFFFL
            d1 += c; c = d1 ushr 26; h1 = d1 and 0x03FFFFFFL
            d2 += c; c = d2 ushr 26; h2 = d2 and 0x03FFFFFFL
            d3 += c; c = d3 ushr 26; h3 = d3 and 0x03FFFFFFL
            d4 += c; c = d4 ushr 26; h4 = d4 and 0x03FFFFFFL
            h0 += c * 5L; c = h0 ushr 26; h0 = h0 and 0x03FFFFFFL
            h1 += c
            offset += take
        }

        var c = h1 ushr 26; h1 = h1 and 0x03FFFFFFL
        h2 += c; c = h2 ushr 26; h2 = h2 and 0x03FFFFFFL
        h3 += c; c = h3 ushr 26; h3 = h3 and 0x03FFFFFFL
        h4 += c; c = h4 ushr 26; h4 = h4 and 0x03FFFFFFL
        h0 += c * 5L; c = h0 ushr 26; h0 = h0 and 0x03FFFFFFL
        h1 += c

        var g0 = h0 + 5L; c = g0 ushr 26; g0 = g0 and 0x03FFFFFFL
        var g1 = h1 + c; c = g1 ushr 26; g1 = g1 and 0x03FFFFFFL
        var g2 = h2 + c; c = g2 ushr 26; g2 = g2 and 0x03FFFFFFL
        var g3 = h3 + c; c = g3 ushr 26; g3 = g3 and 0x03FFFFFFL
        val g4 = h4 + c - (1L shl 26)

        val mask = (g4 shr 63) // -1 if g4 < 0 (keep h), 0 if g4 >= 0 (use g)
        h0 = (h0 and mask) or (g0 and mask.inv())
        h1 = (h1 and mask) or (g1 and mask.inv())
        h2 = (h2 and mask) or (g2 and mask.inv())
        h3 = (h3 and mask) or (g3 and mask.inv())
        h4 = (h4 and mask) or (g4 and mask.inv())

        var f0 = (h0 or (h1 shl 26)) and 0xFFFFFFFFL
        var f1 = ((h1 ushr 6) or (h2 shl 20)) and 0xFFFFFFFFL
        var f2 = ((h2 ushr 12) or (h3 shl 14)) and 0xFFFFFFFFL
        var f3 = ((h3 ushr 18) or (h4 shl 8)) and 0xFFFFFFFFL

        f0 += readUIntLE(key, 16)
        f1 += readUIntLE(key, 20) + (f0 ushr 32)
        f2 += readUIntLE(key, 24) + (f1 ushr 32)
        f3 += readUIntLE(key, 28) + (f2 ushr 32)

        val tag = ByteArray(16)
        writeIntLE(tag, 0, f0.toInt())
        writeIntLE(tag, 4, f1.toInt())
        writeIntLE(tag, 8, f2.toInt())
        writeIntLE(tag, 12, f3.toInt())
        return tag
    }

    // --- FIPS 180-4 SHA-256, RFC 2104 HMAC-SHA256, RFC 5869 HKDF-SHA256 ---

    private val SHA256_K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
        0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
        0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
        0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
        0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
        0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
        0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
    )

    fun sha256(data: ByteArray): ByteArray {
        val bitLen = data.size.toLong() * 8L
        val padLen = ((56 - (data.size + 1) % 64) + 64) % 64
        val padded = ByteArray(data.size + 1 + padLen + 8)
        data.copyInto(padded)
        padded[data.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[padded.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xFF).toByte()
        }

        var h0 = 0x6a09e667; var h1 = 0xbb67ae85.toInt(); var h2 = 0x3c6ef372; var h3 = 0xa54ff53a.toInt()
        var h4 = 0x510e527f; var h5 = 0x9b05688c.toInt(); var h6 = 0x1f83d9ab; var h7 = 0x5be0cd19
        val w = IntArray(64)

        var off = 0
        while (off < padded.size) {
            for (i in 0 until 16) {
                w[i] = ((padded[off + i * 4].toInt() and 0xFF) shl 24) or
                    ((padded[off + i * 4 + 1].toInt() and 0xFF) shl 16) or
                    ((padded[off + i * 4 + 2].toInt() and 0xFF) shl 8) or
                    (padded[off + i * 4 + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = h + s1 + ch + SHA256_K[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                h = g; g = f; f = e; e = d + t1
                d = c; c = b; b = a; a = t1 + t2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            off += 64
        }

        val out = ByteArray(32)
        val hs = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
        for (i in 0 until 8) {
            out[i * 4] = (hs[i] ushr 24).toByte()
            out[i * 4 + 1] = (hs[i] ushr 16).toByte()
            out[i * 4 + 2] = (hs[i] ushr 8).toByte()
            out[i * 4 + 3] = hs[i].toByte()
        }
        return out
    }

    fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val k = if (key.size > 64) sha256(key) else key
        val ipad = ByteArray(64) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x36).toByte() }
        val opad = ByteArray(64) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x5c).toByte() }
        return sha256(opad + sha256(ipad + message))
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(actualSalt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var filled = 0
        var counter = 1
        while (filled < length) {
            t = hmacSha256(prk, t + info + byteArrayOf(counter.toByte()))
            val take = minOf(t.size, length - filled)
            t.copyInto(out, filled, 0, take)
            filled += take
            counter++
        }
        return out
    }

    // --- Helpers ---

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }

    private fun readIntLE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun readUIntLE(b: ByteArray, off: Int): Long = readIntLE(b, off).toLong() and 0xFFFFFFFFL

    private fun writeIntLE(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v ushr 8) and 0xFF).toByte()
        b[off + 2] = ((v ushr 16) and 0xFF).toByte()
        b[off + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun writeLongLE(b: ByteArray, off: Int, v: Long) {
        writeIntLE(b, off, v.toInt())
        writeIntLE(b, off + 4, (v ushr 32).toInt())
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun base64UrlEncode(input: ByteArray): String {
        val sb = StringBuilder((input.size * 4 + 2) / 3)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val has1 = i < input.size
            val b1 = if (has1) input[i++].toInt() and 0xFF else 0
            val has2 = i < input.size
            val b2 = if (has2) input[i++].toInt() and 0xFF else 0
            sb.append(B64_ALPHABET[b0 ushr 2])
            sb.append(B64_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (has1) sb.append(B64_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (has2) sb.append(B64_ALPHABET[b2 and 0x3F])
        }
        return sb.toString()
    }

    fun base64UrlDecode(input: String): ByteArray {
        val clean = input.trimEnd('=')
        val out = ByteArray((clean.length * 3) / 4)
        var outPos = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i++])
            val c1 = if (i < clean.length) decodeChar(clean[i++]) else 0
            val has2 = i < clean.length
            val c2 = if (has2) decodeChar(clean[i++]) else 0
            val has3 = i < clean.length
            val c3 = if (has3) decodeChar(clean[i++]) else 0
            if (outPos < out.size) out[outPos++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
            if (has2 && outPos < out.size) out[outPos++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
            if (has3 && outPos < out.size) out[outPos++] = (((c2 and 0x03) shl 6) or c3).toByte()
        }
        return out
    }

    private fun decodeChar(c: Char): Int = when (c) {
        in 'A'..'Z' -> c - 'A'
        in 'a'..'z' -> c - 'a' + 26
        in '0'..'9' -> c - '0' + 52
        '-', '+' -> 62
        '_', '/' -> 63
        else -> throw IllegalArgumentException("Invalid base64url char: $c")
    }
}
