package com.hipeteam.autoledger

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hipeteam.autoledger.notification.CaptureInbox
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class CaptureInboxNativeTest {
    @Test fun damagedCiphertextIsPreservedOutsideIntakeAndNewEventsRecover() = kotlinx.coroutines.runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.noBackupFilesDir,"quarantine-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getNoBackupFilesDir() = directory }
        val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
        try {
            val input = NotificationInput("test.vib","damaged",123,Instant.ofEpochMilli(456),TransactionSource.VIB,text = "Synthetic unsupported transaction")
            val inbox = CaptureInbox(context,capacity = 1)
            val id = requireNotNull(inbox.store(input))
            val file = File(directory,"capture-inbox/$id")
            val damaged = file.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            file.writeBytes(damaged)
            val repository = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
            val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(inbox,repository,
                sources = { com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.VIB to "test.vib"),emptyList()) })
            recovery.recover()
            assertTrue(inbox.pending().isEmpty())
            assertEquals(listOf(id),CaptureInbox(context).quarantined())
            assertArrayEquals(damaged,File(directory,"capture-quarantine/$id").readBytes())
            val next = input.copy(notificationKey = "healthy")
            assertNotNull(inbox.store(next))
            recovery.recover()
            assertNotNull(db.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(next)))
        } finally { db.close(); directory.deleteRecursively() }
    }
    @Test fun encryptedBacklogCanRecoverIntoRoomWithoutTheListener() = kotlinx.coroutines.runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.noBackupFilesDir,"recovery-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getNoBackupFilesDir() = directory }
        val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
        try {
            val input = NotificationInput("test.vib","synthetic",123,Instant.ofEpochMilli(456),
                TransactionSource.VIB,text = "Synthetic unsupported transaction")
            val id = requireNotNull(CaptureInbox(context).store(input))
            val reopened = CaptureInbox(context)
            assertEquals(id,reopened.store(input.copy(receivedAt = Instant.now())))
            assertEquals(1,reopened.pending().size)
            val repository = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
            val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(reopened,repository,
                sources = { com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.VIB to "test.vib"),emptyList()) })
            recovery.recover()
            assertTrue(reopened.pending().isEmpty())
            assertEquals("UNKNOWN_VIB_FORMAT",db.ledgerDao().rawByIdentity(
                com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(input))?.reason)
        } finally { db.close(); directory.deleteRecursively() }
    }

    @Test fun deviceKeystoreProtectsReplayAndInvalidationWithoutTouchingFinancialFiles() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.noBackupFilesDir,"intake-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getNoBackupFilesDir() = directory }
        val input = NotificationInput("test.bank","synthetic",123,Instant.ofEpochMilli(456),
            TransactionSource.TPBANK,text = "Đã chi 100.000đ")
        try {
            val id = requireNotNull(CaptureInbox(context).store(input))
            val encrypted = File(directory,"capture-inbox/$id").readBytes()
            assertFalse(String(encrypted,Charsets.UTF_8).contains(input.text!!))
            assertEquals(input,CaptureInbox(context).read(id))
            CaptureInbox(context).clear()
            assertNull(CaptureInbox(context).read(id))
            assertTrue(CaptureInbox(context).pending().isEmpty())
        } finally { directory.deleteRecursively() }
    }
}
