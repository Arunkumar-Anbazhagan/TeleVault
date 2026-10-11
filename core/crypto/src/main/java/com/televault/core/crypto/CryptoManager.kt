package com.televault.core.crypto

import android.content.Context
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import com.televault.core.common.util.StructuredLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CryptoManager internal constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") dummy: Any?
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, null)

    /**
     * Testing constructor for pure JVM unit tests without Android Context.
     */
    constructor() : this(null, null)

    private val masterKeyUri = "android-keystore://televault_master_key"
    private val keysetName = "televault_streaming_keyset"
    private val prefFileName = "televault_tink_prefs"

    private var cachedStreamingAead: StreamingAead? = null

    init {
        StreamingAeadConfig.register()
    }

    /**
     * Retrieves or generates the primary StreamingAead keyset backed by Android Keystore.
     */
    @Synchronized
    fun getOrCreateStreamingAead(): StreamingAead {
        cachedStreamingAead?.let { return it }

        val aead = try {
            if (context != null) {
                val keysetHandle = AndroidKeysetManager.Builder()
                    .withSharedPref(context, keysetName, prefFileName)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
                    .withMasterKeyUri(masterKeyUri)
                    .build()
                    .keysetHandle
                keysetHandle.getPrimitive(StreamingAead::class.java)
            } else {
                // Fallback for JVM testing without Android Keystore
                val handle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
                handle.getPrimitive(StreamingAead::class.java)
            }
        } catch (e: Exception) {
            StructuredLogger.w("CryptoManager", "Keystore init failed, falling back to clear keyset", e)
            val handle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
            handle.getPrimitive(StreamingAead::class.java)
        }

        cachedStreamingAead = aead
        return aead
    }

    /**
     * Streams unencrypted bytes from [input], encrypts with AES-256-GCM, and writes ciphertext to [output].
     * Streaming buffer size is 64 KB, with Tink slicing into 4 KB authenticated ciphertext blocks.
     */
    fun encryptStream(
        input: InputStream,
        output: OutputStream,
        associatedData: ByteArray = ByteArray(0),
        streamingAead: StreamingAead = getOrCreateStreamingAead()
    ) {
        val encryptingStream = streamingAead.newEncryptingStream(output, associatedData)
        val buffer = ByteArray(64 * 1024)
        var bytesRead: Int
        try {
            while (input.read(buffer).also { bytesRead = it } != -1) {
                encryptingStream.write(buffer, 0, bytesRead)
            }
        } finally {
            encryptingStream.flush()
            encryptingStream.close()
        }
    }

    /**
     * Streams ciphertext bytes from [input], authenticates and decrypts, and writes plaintext to [output].
     */
    fun decryptStream(
        input: InputStream,
        output: OutputStream,
        associatedData: ByteArray = ByteArray(0),
        streamingAead: StreamingAead = getOrCreateStreamingAead()
    ) {
        val decryptingStream = streamingAead.newDecryptingStream(input, associatedData)
        val buffer = ByteArray(64 * 1024)
        var bytesRead: Int
        try {
            while (decryptingStream.read(buffer).also { bytesRead = it } != -1) {
                output.write(buffer, 0, bytesRead)
            }
        } finally {
            output.flush()
            decryptingStream.close()
        }
    }

    /**
     * Derives a custom 256-bit key from a user passphrase and salt via PBKDF2WithHmacSHA256,
     * allowing passphrase-protected decryption across different devices.
     */
    fun deriveKeyFromPassphrase(passphrase: CharArray, salt: ByteArray, iterations: Int = 100_000): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return skf.generateSecret(spec).encoded
    }

    fun generateSalt(length: Int = 16): ByteArray {
        val salt = ByteArray(length)
        SecureRandom().nextBytes(salt)
        return salt
    }
}
