package com.televault.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random

class CryptoManagerTest {

    private val cryptoManager = CryptoManager()

    @Test
    fun testStreamingAeadRoundtripSmallPayload() {
        val originalText = "Hello, TeleVault encrypted Telegram backup! Confidential document."
        val originalBytes = originalText.toByteArray(Charsets.UTF_8)
        val associatedData = "metadata:photo_123".toByteArray(Charsets.UTF_8)

        // Encrypt
        val cipherOutputStream = ByteArrayOutputStream()
        cryptoManager.encryptStream(
            input = ByteArrayInputStream(originalBytes),
            output = cipherOutputStream,
            associatedData = associatedData
        )
        val cipherBytes = cipherOutputStream.toByteArray()

        // Decrypt
        val decryptedOutputStream = ByteArrayOutputStream()
        cryptoManager.decryptStream(
            input = ByteArrayInputStream(cipherBytes),
            output = decryptedOutputStream,
            associatedData = associatedData
        )
        val decryptedBytes = decryptedOutputStream.toByteArray()

        assertArrayEquals(originalBytes, decryptedBytes)
        assertEquals(originalText, String(decryptedBytes, Charsets.UTF_8))
    }

    @Test
    fun testStreamingAeadRoundtripLargePayload() {
        // Test with 512 KB of pseudo-random data to verify multi-chunk streaming
        val largeBytes = ByteArray(512 * 1024)
        Random(42).nextBytes(largeBytes)

        val cipherOutputStream = ByteArrayOutputStream()
        cryptoManager.encryptStream(
            input = ByteArrayInputStream(largeBytes),
            output = cipherOutputStream
        )
        val cipherBytes = cipherOutputStream.toByteArray()

        val decryptedOutputStream = ByteArrayOutputStream()
        cryptoManager.decryptStream(
            input = ByteArrayInputStream(cipherBytes),
            output = decryptedOutputStream
        )
        val decryptedBytes = decryptedOutputStream.toByteArray()

        assertArrayEquals(largeBytes, decryptedBytes)
    }

    @Test
    fun testPassphraseDerivation() {
        val passphrase = "MasterPassword123!".toCharArray()
        val salt = cryptoManager.generateSalt(16)
        val key1 = cryptoManager.deriveKeyFromPassphrase(passphrase, salt, 10_000)
        val key2 = cryptoManager.deriveKeyFromPassphrase(passphrase, salt, 10_000)

        assertEquals(32, key1.size) // 256 bits
        assertArrayEquals(key1, key2)
    }

    @Test
    fun testPasswordStreamEncryptionRoundtrip() {
        val payload = "Confidential TeleVault Backup DB Payload with Credentials and Topics".toByteArray(Charsets.UTF_8)
        val password = "MySecureSuperSecretPassword".toCharArray()

        val encryptedOut = ByteArrayOutputStream()
        cryptoManager.encryptStreamWithPassword(
            input = ByteArrayInputStream(payload),
            output = encryptedOut,
            passphrase = password
        )

        val encryptedBytes = encryptedOut.toByteArray()

        val decryptedOut = ByteArrayOutputStream()
        cryptoManager.decryptStreamWithPassword(
            input = ByteArrayInputStream(encryptedBytes),
            output = decryptedOut,
            passphrase = password
        )

        assertArrayEquals(payload, decryptedOut.toByteArray())
    }

    @Test(expected = Exception::class)
    fun testPasswordStreamDecryptionWithWrongPasswordFails() {
        val payload = "Protected Data".toByteArray(Charsets.UTF_8)
        val correctPassword = "CorrectPassword123".toCharArray()
        val wrongPassword = "WrongPassword999".toCharArray()

        val encryptedOut = ByteArrayOutputStream()
        cryptoManager.encryptStreamWithPassword(
            input = ByteArrayInputStream(payload),
            output = encryptedOut,
            passphrase = correctPassword
        )

        val decryptedOut = ByteArrayOutputStream()
        cryptoManager.decryptStreamWithPassword(
            input = ByteArrayInputStream(encryptedOut.toByteArray()),
            output = decryptedOut,
            passphrase = wrongPassword
        )
    }
}
