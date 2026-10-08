package com.hipeteam.autoledger

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.security.EncryptedDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class EncryptedStorageTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val suffix = System.nanoTime().toString()
    private val name = "encryption-test-$suffix.db"
    private val legacy = "encryption-legacy-$suffix.db"
    private var opened: AutoLedgerDatabase? = null
    private val fixture = NotificationInput("test.bank","encryption-fixture",1,Instant.EPOCH,TransactionSource.TPBANK,
        title = "Sensitive synthetic evidence",text = "Unrecognized financial fixture")
    @After fun cleanup() {
        opened?.close()
        context.deleteDatabase(name); context.deleteDatabase(legacy)
        File(context.noBackupFilesDir,"$name.key").delete()
        File(context.noBackupFilesDir,"$name.key.bak").delete()
        context.deleteDatabase("$name.migrating")
    }
    @Test fun freshDatabaseIsEncryptedAndReopensWithWrappedKey() = runBlocking {
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        NotificationRepository(db).capture(fixture)
        db.close(); opened = null
        val header = context.getDatabasePath(name).inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        assertFalse(String(header,Charsets.US_ASCII).startsWith("SQLite format 3"))
        val wrapped = File(context.noBackupFilesDir,"$name.key").readBytes()
        assertEquals(93,wrapped.size)
        val reopened = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        assertEquals(fixture.text,NotificationRepository(reopened).raw.first().single().text)
    }
    @Test fun plaintextMigrationPreservesEvidenceAndRemovesLegacyOnlyAfterValidation() = runBlocking {
        val old = Room.databaseBuilder(context,AutoLedgerDatabase::class.java,legacy).build()
        old.ledgerDao().seedCategories(DefaultCategories.values)
        NotificationRepository(old).capture(fixture)
        old.close()
        assertTrue(context.getDatabasePath(legacy).exists())
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        assertEquals(fixture.text,NotificationRepository(db).raw.first().single().text)
        assertEquals(DefaultCategories.values.size,db.ledgerDao().observeCategories().first().size)
        assertFalse(context.getDatabasePath(legacy).exists())
    }
    @Test fun missingKeyDoesNotReplaceOrDeleteEncryptedDatabase() = runBlocking {
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        NotificationRepository(db).capture(fixture); db.close(); opened = null
        val before = context.getDatabasePath(name).readBytes()
        val keyFile = File(context.noBackupFilesDir,"$name.key")
        val savedKey = keyFile.readBytes()
        assertTrue(keyFile.delete())
        try {
            val broken = EncryptedDatabase.create(context,name,legacy).also { opened = it }
            try { NotificationRepository(broken).raw.first(); fail("Missing key was accepted") }
            catch (_: IllegalStateException) { }
            assertArrayEquals(before,context.getDatabasePath(name).readBytes())
            assertFalse(keyFile.exists())
        } finally { keyFile.writeBytes(savedKey) }
    }
    @Test fun invalidLegacyDatabaseIsPreservedOnMigrationFailure() = runBlocking {
        val file = context.getDatabasePath(legacy)
        file.parentFile?.mkdirs(); file.writeText("not a database")
        val before = file.readBytes()
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        try { NotificationRepository(db).raw.first(); fail("Invalid database was accepted") }
        catch (_: Exception) { }
        assertArrayEquals(before,file.readBytes())
        assertFalse(context.getDatabasePath(name).exists())
    }
    @Test fun tamperedWrappedKeyCannotOpenOrReplaceHistory() = runBlocking {
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        NotificationRepository(db).capture(fixture); db.close(); opened = null
        val before = context.getDatabasePath(name).readBytes()
        val keyFile = File(context.noBackupFilesDir,"$name.key")
        val original = keyFile.readBytes()
        keyFile.writeBytes(original.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() })
        try {
            val reopened = EncryptedDatabase.create(context,name,legacy).also { opened = it }
            try { NotificationRepository(reopened).raw.first(); fail("Tampered key accepted") }
            catch (_: javax.crypto.AEADBadTagException) { }
            assertArrayEquals(before,context.getDatabasePath(name).readBytes())
        } finally { keyFile.writeBytes(original) }
    }
    @Test fun interruptedExportCanRestartWithoutDuplicatingOrLosingEvidence() = runBlocking {
        val old = Room.databaseBuilder(context,AutoLedgerDatabase::class.java,legacy).build()
        NotificationRepository(old).capture(fixture); old.close()
        context.getDatabasePath("$name.migrating").writeText("interrupted output")
        val db = EncryptedDatabase.create(context,name,legacy).also { opened = it }
        val rows = NotificationRepository(db).raw.first()
        assertEquals(1,rows.size); assertEquals(fixture.text,rows.single().text)
        assertFalse(context.getDatabasePath("$name.migrating").exists())
    }
}
