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

    /**
     * Packages a complete password-protected backup archive (.tvvault) to [destinationOutputStream].
     * Archive includes:
     * - "tele_vault.db" SQLite snapshot
     * - "preferences.json" user configuration, credentials, and settings
     * Encrypted using PBKDF2 + AES-256-GCM streaming encryption derived from [password].
     */
    open suspend fun exportVaultWithPassword(
        destinationOutputStream: java.io.OutputStream,
        password: CharArray,
        preferencesJson: String
    ): Boolean = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "vault_export_${System.currentTimeMillis()}").apply { mkdirs() }
        val rawDbFile = File(tempDir, "temp_snapshot.db")
        val zipFile = File(tempDir, "vault_unencrypted.zip")

        try {
            StructuredLogger.i("DatabaseBackupManager", "Checkpointing DB for password-protected vault export")
            database.checkpoint()
            database.vacuumInto(rawDbFile)

            // Create ZIP archive containing DB and Preferences JSON
            java.util.zip.ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                // Entry 1: tele_vault.db
                val dbEntry = java.util.zip.ZipEntry("tele_vault.db")
                zos.putNextEntry(dbEntry)
                FileInputStream(rawDbFile).use { it.copyTo(zos) }
                zos.closeEntry()

                // Entry 2: preferences.json
                val prefEntry = java.util.zip.ZipEntry("preferences.json")
                zos.putNextEntry(prefEntry)
                zos.write(preferencesJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            // Encrypt the ZIP stream with user passphrase
            FileInputStream(zipFile).use { zipIn ->
                cryptoManager.encryptStreamWithPassword(zipIn, destinationOutputStream, password)
            }
            true
        } catch (e: Exception) {
            StructuredLogger.e("DatabaseBackupManager", "Failed to export password vault: ${e.message}", e)
            false
        } finally {
            tempDir.deleteRecursively()
        }
    }

    data class ExtractedVault(
        val databaseFile: File,
        val preferencesJson: String?
    )

    /**
     * Decrypts and unpacks a password-protected backup archive (.tvvault or .db.enc) from [sourceInputStream].
     * Returns the extracted SQLite database and preferences JSON.
     */
    open suspend fun importVaultWithPassword(
        sourceInputStream: java.io.InputStream,
        password: CharArray,
        targetOutputDir: File
    ): ExtractedVault? = withContext(Dispatchers.IO) {
        val tempDir = File(targetOutputDir, "vault_import_${System.currentTimeMillis()}").apply { mkdirs() }
        val decryptedZip = File(tempDir, "vault_decrypted.zip")

        try {
            FileOutputStream(decryptedZip).use { decOut ->
                cryptoManager.decryptStreamWithPassword(sourceInputStream, decOut, password)
            }

            if (!decryptedZip.exists() || decryptedZip.length() == 0L) {
                return@withContext null
            }

            val targetDbFile = File(tempDir, "tele_vault_restored.db")
            var prefJson: String? = null

            java.util.zip.ZipInputStream(FileInputStream(decryptedZip)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "tele_vault.db" -> {
                            FileOutputStream(targetDbFile).use { out -> zis.copyTo(out) }
                        }
                        "preferences.json" -> {
                            val baos = java.io.ByteArrayOutputStream()
                            zis.copyTo(baos)
                            prefJson = String(baos.toByteArray(), Charsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (targetDbFile.exists() && targetDbFile.length() > 0L) {
                ExtractedVault(
                    databaseFile = targetDbFile,
                    preferencesJson = prefJson
                )
            } else {
                null
            }
        } catch (e: Exception) {
            StructuredLogger.e("DatabaseBackupManager", "Failed to import password vault: ${e.message}", e)
            tempDir.deleteRecursively()
            null
        }
    }
}
