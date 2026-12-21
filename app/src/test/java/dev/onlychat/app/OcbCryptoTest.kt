package dev.onlychat.app

import dev.onlychat.app.data.backup.Argon2Params
import dev.onlychat.app.data.backup.OcbCrypto
import dev.onlychat.app.data.backup.OcbCryptoException
import dev.onlychat.app.data.backup.OcbDecryptInputStream
import dev.onlychat.app.data.backup.OcbEncryptOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.util.Random

class OcbCryptoTest {

    private val fastArgon2 = Argon2Params(memKiB = 4096, iterations = 1, parallelism = 1)

    private fun encryptBytes(data: ByteArray, passphrase: String, params: Argon2Params = fastArgon2): ByteArray {
        val out = ByteArrayOutputStream()
        val header = OcbCrypto.newArgon2Header(params)
        OcbEncryptOutputStream(out, passphrase.toCharArray(), header).use { enc ->
            enc.write(data)
        }
        return out.toByteArray()
    }

    private fun decryptBytes(cipher: ByteArray, passphrase: String): ByteArray {
        return OcbDecryptInputStream(ByteArrayInputStream(cipher), passphrase.toCharArray()).use { dec ->
            dec.readBytes()
        }
    }

    @Test
    fun roundTripWorksAcrossChunkBoundaries() {
        val rng = Random(42L)
        val sizes = listOf(0, 1, 65_536, 65_537, 250_000)
        for (size in sizes) {
            val plain = ByteArray(size).also(rng::nextBytes)
            val encrypted = encryptBytes(plain, "correct-horse-battery-staple")
            val pb = PushbackInputStream(ByteArrayInputStream(encrypted), 4)
            assertTrue("Should detect OCBE magic for size=$size", OcbCrypto.isOcbeMagic(pb))
            val decrypted = decryptBytes(encrypted, "correct-horse-battery-staple")
            assertArrayEquals("Mismatch for size=$size", plain, decrypted)
        }
    }

    @Test
    fun wrongPassphraseRejected() {
        val encrypted = encryptBytes("secret backup payload".toByteArray(), "right-pass")
        try {
            decryptBytes(encrypted, "wrong-pass")
            fail("Expected OcbCryptoException for wrong passphrase")
        } catch (_: OcbCryptoException) {
            // expected
        }
    }

    @Test
    fun tamperedHeaderCiphertextTruncationAndReorderRejected() {
        val plain = ByteArray(140_000) { (it * 31).toByte() }
        val encrypted = encryptBytes(plain, "strong-passphrase")

        // 1. Tamper header reserved byte (bound via AAD)
        val badHeader = encrypted.clone()
        badHeader[43] = (badHeader[43].toInt() xor 0x01).toByte()
        assertFailsDecrypt(badHeader, "tampered header")

        // 2. Tamper ciphertext byte
        val badBody = encrypted.clone()
        badBody[badBody.size - 10] = (badBody[badBody.size - 10].toInt() xor 0x80).toByte()
        assertFailsDecrypt(badBody, "tampered ciphertext")

        // 3. Truncate last chunk (simulate interrupted download)
        val truncated = encrypted.copyOf(encrypted.size - 32)
        assertFailsDecrypt(truncated, "truncated stream")

        // 4. Truncate entire final frame cleanly (still must fail because chunk 0 had isFinal=0)
        val chunk0Len = ByteBuffer.wrap(encrypted, OcbCrypto.HEADER_SIZE, 4).int
        val droppedLastFrame = encrypted.copyOf(OcbCrypto.HEADER_SIZE + 4 + chunk0Len)
        assertFailsDecrypt(droppedLastFrame, "dropped final frame")

        // 5. Swap chunk 0 and chunk 1
        val chunk1Start = OcbCrypto.HEADER_SIZE + 4 + chunk0Len
        val chunk1Len = ByteBuffer.wrap(encrypted, chunk1Start, 4).int
        val chunk2Start = chunk1Start + 4 + chunk1Len
        val swapped = ByteArrayOutputStream()
        swapped.write(encrypted, 0, OcbCrypto.HEADER_SIZE)
        swapped.write(encrypted, chunk1Start, 4 + chunk1Len)
        swapped.write(encrypted, OcbCrypto.HEADER_SIZE, 4 + chunk0Len)
        swapped.write(encrypted, chunk2Start, encrypted.size - chunk2Start)
        assertFailsDecrypt(swapped.toByteArray(), "reordered chunks")
    }

    @Test
    fun dosHeaderMemoryLimitRejectedBeforeAllocation() {
        val header = OcbCrypto.newArgon2Header(fastArgon2).toBytes()
        // Overwrite memKiB to 256 MiB (262144 KiB), above 128 MiB cap
        ByteBuffer.wrap(header, 8, 4).putInt(262_144)
        try {
            OcbCrypto.parseHeader(header)
            fail("Expected DoS header rejection")
        } catch (_: OcbCryptoException) {
            // expected
        }
        assertFalse(OcbCrypto.isOcbeMagic(PushbackInputStream(ByteArrayInputStream("PK\u0003\u0004".toByteArray()), 4)))
    }

    @Test
    fun benchmarkArgon2id32MiBVs64MiB() {
        val pw = "benchmark-passphrase-2026".toCharArray()
        val p32 = OcbCrypto.newArgon2Header(Argon2Params(memKiB = 32_768, iterations = 3, parallelism = 1))
        val p64 = OcbCrypto.newArgon2Header(Argon2Params(memKiB = 65_536, iterations = 3, parallelism = 1))

        val t32Start = System.nanoTime()
        val k32 = OcbCrypto.deriveKey(pw, p32)
        val ms32 = (System.nanoTime() - t32Start) / 1_000_000

        val t64Start = System.nanoTime()
        val k64 = OcbCrypto.deriveKey(pw, p64)
        val ms64 = (System.nanoTime() - t64Start) / 1_000_000

        println("Argon2id JVM Benchmark -> 32 MiB/t=3: ${ms32} ms, 64 MiB/t=3: ${ms64} ms")
        assertEquals(32, k32.size)
        assertEquals(32, k64.size)
    }

    private fun assertFailsDecrypt(data: ByteArray, label: String) {
        try {
            decryptBytes(data, "strong-passphrase")
            fail("Expected failure for $label")
        } catch (_: OcbCryptoException) {
            // expected
        } catch (_: java.io.EOFException) {
            // expected for hard mid-frame truncation
        }
    }
}
