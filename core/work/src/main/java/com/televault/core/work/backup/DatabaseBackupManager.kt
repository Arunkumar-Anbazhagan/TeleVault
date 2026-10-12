package com.televault.core.work.backup

import android.content.Context
import com.televault.core.common.util.StructuredLogger
import com.televault.core.crypto.CryptoManager
import com.televault.core.data.database.TeleVaultDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class DatabaseBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: TeleVaultDatabase,
    private val cryptoManager: CryptoManager
) {

    companion object {
        const val BACKUP_PREFIX = "televault_backup_"
        const val BACKUP_EXTENSION = ".db.enc"
    }

    /**
     * Creates an encrypted SQLite snapshot of the TeleVault database.
     * 1. Flushes WAL buffers using PRAGMA wal_checkpoint(FULL).
     * 2. Extracts an atomic, uncorrupted SQLite copy via VACUUM INTO.
     * 3. Streams the raw copy through Tink AES-256-GCM Streaming AEAD encryption.
     * 4. Deletes the unencrypted raw copy and returns the .db.enc file.
     */
    open suspend fun createEncryptedBackupFile(): File = withContext(Dispatchers.IO) {
        val backupsDir = File(context.filesDir, "backups").apply {
            if (!exists()) mkdirs()
        }

        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val rawSnapshotFile = File(backupsDir, "temp_snapshot_${System.currentTimeMillis()}_$timeStamp.db")
        val encryptedBackupFile = File(backupsDir, "$BACKUP_PREFIX$timeStamp$BACKUP_EXTENSION")

        try {
            StructuredLogger.i("DatabaseBackupManager", "Checkpointing WAL and creating VACUUM snapshot")
            database.checkpoint()
            database.vacuumInto(rawSnapshotFile)

            StructuredLogger.i("DatabaseBackupManager", "Encrypting database snapshot with Tink AEAD")
            FileInputStream(rawSnapshotFile).use { input ->
                FileOutputStream(encryptedBackupFile).use { output ->
                    cryptoManager.encryptStream(input, output)
                }
            }

            StructuredLogger.i(
                "DatabaseBackupManager",
                "Encrypted database backup created: ${encryptedBackupFile.name} (${encryptedBackupFile.length()} bytes)"
            )
            encryptedBackupFile
        } finally {
            if (rawSnapshotFile.exists()) {
                rawSnapshotFile.delete()
            }
        }
    }

    /**
     * Decrypts an encrypted .db.enc backup file into a target SQLite destination file using Tink AEAD.
     */
    open suspend fun decryptBackupFile(
        encryptedFile: File,
        decryptedDestination: File
    ): Boolean = withContext(Dispatchers.IO) {
        if (!encryptedFile.exists() || encryptedFile.length() == 0L) {
            return@withContext false
        }

        try {
            FileInputStream(encryptedFile).use { input ->
                FileOutputStream(decryptedDestination).use { output ->
                    cryptoManager.decryptStream(input, output)
                }
            }
            decryptedDestination.exists() && decryptedDestination.length() > 0L
        } catch (e: Exception) {
            StructuredLogger.e("DatabaseBackupManager", "Decryption failed: ${e.message}", e)
            if (decryptedDestination.exists()) {
                decryptedDestination.delete()
            }
            false
        }
    }
}
