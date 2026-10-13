package com.televault.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class GistEncryptionEngineTest {

    private val engine = GistEncryptionEngine()

    @Test
    fun testEncryptDecryptRoundTrip() {
        val plaintext = """{"telegramApiId":12345,"telegramApiHash":"abcdef","botTokens":["123:ABC"]}"""
        val passphrase = "MySuperSecretBackupPassword123!".toCharArray()

        val envelope = engine.encrypt(plaintext, passphrase, iterations = 600_000)

        assertNotNull(envelope.salt)
        assertNotNull(envelope.nonce)
        assertNotNull(envelope.ciphertext)
        assertNotNull(envelope.tag)
        assertEquals(600_000, envelope.kdfParams.iterations)
        assertEquals("PBKDF2-HMAC-SHA256", envelope.kdfParams.algorithm)

        val decrypted = engine.decrypt(envelope, passphrase)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun testSerializationAndDeserialization() {
        val plaintext = "Test backup payload string"
        val passphrase = "Password".toCharArray()
        val envelope = engine.encrypt(plaintext, passphrase, iterations = 600_000)

        val json = engine.serializeEnvelope(envelope)
        val parsedEnvelope = engine.deserializeEnvelope(json)

        val decrypted = engine.decrypt(parsedEnvelope, passphrase)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun testWrongPassphraseThrowsException() {
        val plaintext = "Secret payload"
        val correctPass = "CorrectPassword".toCharArray()
        val wrongPass = "WrongPassword".toCharArray()

        val envelope = engine.encrypt(plaintext, correctPass, iterations = 600_000)

        try {
            engine.decrypt(envelope, wrongPass)
            fail("Expected decryption to fail with wrong passphrase")
        } catch (e: GistCryptoException) {
            // Success: expected failure
        }
    }

    @Test
    fun testTamperedCiphertextThrowsTamperedDataException() {
        val plaintext = "Critical credentials to protect"
        val passphrase = "Passphrase123".toCharArray()
        val envelope = engine.encrypt(plaintext, passphrase, iterations = 600_000)

        // Corrupt ciphertext
        val cipherBytes = Base64.getDecoder().decode(envelope.ciphertext)
        cipherBytes[0] = (cipherBytes[0].toInt() xor 0xFF).toByte()
        val tamperedCiphertext = Base64.getEncoder().encodeToString(cipherBytes)

        val tamperedEnvelope = envelope.copy(ciphertext = tamperedCiphertext)

        try {
            engine.decrypt(tamperedEnvelope, passphrase)
            fail("Expected TamperedDataException for corrupted ciphertext")
        } catch (e: TamperedDataException) {
            // Success: tamper detected
        }
    }

    @Test
    fun testTamperedTagThrowsTamperedDataException() {
        val plaintext = "Critical credentials to protect"
        val passphrase = "Passphrase123".toCharArray()
        val envelope = engine.encrypt(plaintext, passphrase, iterations = 600_000)

        // Corrupt auth tag
        val tagBytes = Base64.getDecoder().decode(envelope.tag)
        tagBytes[tagBytes.size - 1] = (tagBytes[tagBytes.size - 1].toInt() xor 0xFF).toByte()
        val tamperedTag = Base64.getEncoder().encodeToString(tagBytes)

        val tamperedEnvelope = envelope.copy(tag = tamperedTag)

        try {
            engine.decrypt(tamperedEnvelope, passphrase)
            fail("Expected TamperedDataException for corrupted tag")
        } catch (e: TamperedDataException) {
            // Success: tamper detected
        }
    }

    @Test
    fun testRandomSaltAndNoncePerRun() {
        val plaintext = "Same plaintext"
        val passphrase = "Pass".toCharArray()

        val env1 = engine.encrypt(plaintext, passphrase, iterations = 600_000)
        val env2 = engine.encrypt(plaintext, passphrase, iterations = 600_000)

        assertNotEquals(env1.salt, env2.salt)
        assertNotEquals(env1.nonce, env2.nonce)
        assertNotEquals(env1.ciphertext, env2.ciphertext)
    }
}
