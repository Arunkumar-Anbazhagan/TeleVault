package com.televault.core.media.util

import java.io.InputStream
import java.security.MessageDigest

object FileHashUtil {

    /**
     * Computes the SHA-256 hash of an InputStream in a streaming fashion (64 KB chunks).
     * Does NOT load the entire file into memory.
     */
    fun computeSha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var bytesRead: Int
        try {
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        } finally {
            inputStream.close()
        }

        val hashBytes = digest.digest()
        val hexString = StringBuilder(hashBytes.size * 2)
        for (b in hashBytes) {
            val hex = Integer.toHexString(0xff and b.toInt())
            if (hex.length == 1) hexString.append('0')
            hexString.append(hex)
        }
        return hexString.toString()
    }
}
