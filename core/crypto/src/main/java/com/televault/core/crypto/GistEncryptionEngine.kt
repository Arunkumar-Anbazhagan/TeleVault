package com.televault.core.crypto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GistKdfParams(
    val algorithm: String = "PBKDF2-HMAC-SHA256",
    val iterations: Int = 600_000,
    @SerialName("key_length_bits")
    val keyLengthBits: Int = 256
)

@Serializable
data class EncryptedGistEnvelope(
    val version: Int = 1,
    @SerialName("kdf_params")
    val kdfParams: GistKdfParams = GistKdfParams(),
    val salt: String, // Base64
    val nonce: String, // Base64
    val ciphertext: String, // Base64
    val tag: String // Base64
)

sealed class GistCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)
class WrongPassphraseException(message: String = "Incorrect passphrase or authentication tag failure", cause: Throwable? = null) : GistCryptoException(message, cause)
class TamperedDataException(message: String = "Backup payload integrity check failed. Data has been tampered with.", cause: Throwable? = null) : GistCryptoException(message, cause)
class CorruptEnvelopeException(message: String, cause: Throwable? = null) : GistCryptoException(message, cause)

@Singleton
class GistEncryptionEngine @Inject constructor() {

    companion object {
        const val DEFAULT_ITERATIONS = 600_000
        const val SALT_LENGTH_BYTES = 16
        const val NONCE_LENGTH_BYTES = 12
        const val TAG_LENGTH_BYTES = 16
        const val TAG_LENGTH_BITS = 128
        const val KEY_LENGTH_BITS = 256

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }

    private val secureRandom = SecureRandom()

    fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_LENGTH_BITS)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return skf.generateSecret(spec).encoded
    }

    /**
     * Encrypts plaintext JSON into an authenticated EncryptedGistEnvelope using AES-256-GCM.
     */
    fun encrypt(
        plaintext: String,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): EncryptedGistEnvelope {
        require(iterations >= 600_000) { "KDF iterations must be at least 600,000 for credential backup security" }
        require(passphrase.isNotEmpty()) { "Backup passphrase cannot be empty" }

        val salt = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val nonce = ByteArray(NONCE_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val derivedKey = deriveKey(passphrase, salt, iterations)
        val secretKey = SecretKeySpec(derivedKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, nonce))

        val cipherWithTag = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ciphertextLength = cipherWithTag.size - TAG_LENGTH_BYTES
        val ciphertextBytes = cipherWithTag.copyOfRange(0, ciphertextLength)
        val tagBytes = cipherWithTag.copyOfRange(ciphertextLength, cipherWithTag.size)

        return EncryptedGistEnvelope(
            version = 1,
            kdfParams = GistKdfParams(
                algorithm = "PBKDF2-HMAC-SHA256",
                iterations = iterations,
                keyLengthBits = KEY_LENGTH_BITS
            ),
            salt = Base64.getEncoder().encodeToString(salt),
            nonce = Base64.getEncoder().encodeToString(nonce),
            ciphertext = Base64.getEncoder().encodeToString(ciphertextBytes),
            tag = Base64.getEncoder().encodeToString(tagBytes)
        )
    }

    /**
     * Decrypts an EncryptedGistEnvelope into the original plaintext JSON, verifying integrity.
     */
    fun decrypt(envelope: EncryptedGistEnvelope, passphrase: CharArray): String {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }

        val salt = try {
            Base64.getDecoder().decode(envelope.salt)
        } catch (e: Exception) {
            throw CorruptEnvelopeException("Corrupt salt Base64 encoding", e)
        }

        val nonce = try {
            Base64.getDecoder().decode(envelope.nonce)
        } catch (e: Exception) {
            throw CorruptEnvelopeException("Corrupt nonce Base64 encoding", e)
        }

        val ciphertextBytes = try {
            Base64.getDecoder().decode(envelope.ciphertext)
        } catch (e: Exception) {
            throw CorruptEnvelopeException("Corrupt ciphertext Base64 encoding", e)
        }

        val tagBytes = try {
            Base64.getDecoder().decode(envelope.tag)
        } catch (e: Exception) {
            throw CorruptEnvelopeException("Corrupt authentication tag Base64 encoding", e)
        }

        if (tagBytes.size != TAG_LENGTH_BYTES) {
            throw TamperedDataException("Invalid authentication tag size: expected $TAG_LENGTH_BYTES bytes, got ${tagBytes.size}")
        }

        val iterations = envelope.kdfParams.iterations.coerceAtLeast(10_000)
        val derivedKey = deriveKey(passphrase, salt, iterations)
        val secretKey = SecretKeySpec(derivedKey, "AES")

        val combinedCiphertextWithTag = ByteArray(ciphertextBytes.size + tagBytes.size)
        System.arraycopy(ciphertextBytes, 0, combinedCiphertextWithTag, 0, ciphertextBytes.size)
        System.arraycopy(tagBytes, 0, combinedCiphertextWithTag, ciphertextBytes.size, tagBytes.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, nonce))
            val plaintextBytes = cipher.doFinal(combinedCiphertextWithTag)
            return String(plaintextBytes, Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw TamperedDataException("Authentication tag mismatch: data is corrupted, tampered, or passphrase is incorrect", e)
        } catch (e: Exception) {
            throw WrongPassphraseException("Failed to decrypt backup: ${e.message}", e)
        }
    }

    fun serializeEnvelope(envelope: EncryptedGistEnvelope): String {
        return json.encodeToString(EncryptedGistEnvelope.serializer(), envelope)
    }

    fun deserializeEnvelope(jsonString: String): EncryptedGistEnvelope {
        return try {
            json.decodeFromString(EncryptedGistEnvelope.serializer(), jsonString)
        } catch (e: Exception) {
            throw CorruptEnvelopeException("Failed to parse encrypted gist JSON envelope: ${e.message}", e)
        }
    }
}
