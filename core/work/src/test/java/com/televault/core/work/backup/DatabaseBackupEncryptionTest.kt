package com.televault.core.work.backup

import android.content.Context
import com.televault.core.crypto.CryptoManager
import com.televault.core.data.database.TeleVaultDatabase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DatabaseBackupEncryptionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockContext: Context
    private lateinit var mockDatabase: TeleVaultDatabase
    private lateinit var cryptoManager: CryptoManager
    private lateinit var backupManager: DatabaseBackupManager
    private lateinit var filesDir: File

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("files")
        mockContext = mockk(relaxed = true)
        every { mockContext.filesDir } returns filesDir

        mockDatabase = mockk(relaxed = true)
        // Use genuine CryptoManager in JVM test mode
        cryptoManager = CryptoManager()

        backupManager = DatabaseBackupManager(
            context = mockContext,
            database = mockDatabase,
            cryptoManager = cryptoManager
        )
    }

    @Test
    fun testCreateEncryptedBackupExecutesCheckpointVacuumAndEncrypts() = runTest {
        val sampleSqliteBytes = "SQLite format 3\u0000dummy SQLite test data for database snapshot".toByteArray()

        // Mock database.vacuumInto to populate the target snapshot file with sample sqlite bytes
        every { mockDatabase.vacuumInto(any()) } answers {
            val destination = firstArg<File>()
            destination.writeBytes(sampleSqliteBytes)
        }

        val encryptedBackup = backupManager.createEncryptedBackupFile()

        // Verify WAL checkpoint and vacuumInto were called
        verify(exactly = 1) { mockDatabase.checkpoint() }
        verify(exactly = 1) { mockDatabase.vacuumInto(any()) }

        assertTrue("Encrypted backup file should exist", encryptedBackup.exists())
        assertTrue("Encrypted backup filename should start with televault_backup_", encryptedBackup.name.startsWith("televault_backup_"))
        assertTrue("Encrypted backup filename should end with .db.enc", encryptedBackup.name.endsWith(".db.enc"))
        assertTrue("Encrypted backup file size should be > 0", encryptedBackup.length() > 0)

        // Verify round-trip decryption restores exact original bytes
        val decryptedFile = tempFolder.newFile("decrypted_restored.db")
        val success = backupManager.decryptBackupFile(encryptedBackup, decryptedFile)

        assertTrue("Decryption should succeed", success)
        assertTrue("Decrypted file should exist", decryptedFile.exists())
        assertEquals("Decrypted file length should match original", sampleSqliteBytes.size.toLong(), decryptedFile.length())
        assertArrayEquals("Decrypted bytes should match original SQLite data", sampleSqliteBytes, decryptedFile.readBytes())
    }

    @Test
    fun testDecryptInvalidFileFailsGracefully() = runTest {
        val corruptFile = tempFolder.newFile("corrupt.db.enc").apply {
            writeBytes("not a valid tink ciphertext".toByteArray())
        }
        val targetFile = File(tempFolder.root, "target.db")

        val success = backupManager.decryptBackupFile(corruptFile, targetFile)

        assertFalse("Decryption of corrupted file should return false", success)
        assertFalse("Corrupted target file should be cleaned up", targetFile.exists())
    }
}
