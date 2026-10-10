package com.hipeteam.autoledger

import android.app.Application
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.notification.CaptureInbox
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CaptureInboxTest {
    @Test fun sourceEnabledWhileRecoveryReadsSettingsDoesNotLoseTheNewDelivery() = withInbox { inbox,_,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                inbox.store(fixture())
                val vib = fixture().copy(packageName = "test.vib",source = TransactionSource.VIB,notificationKey = "new-vib")
                var selection = com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.TPBANK to "test.bank"),emptyList())
                var inserted = false
                val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(inbox,repo,sources = {
                    val observed = selection
                    if(!inserted) {
                        inserted = true
                        selection = selection.copy(selected = selection.selected + (TransactionSource.VIB to "test.vib"))
                        // A callback reaches intake after this settings read began.
                        assertNotNull(inbox.store(vib))
                    }
                    observed
                })
                recovery.recover()
                assertTrue("New delivery must remain in intake or Room",
                    inbox.pending().any { inbox.read(it)?.notificationKey == "new-vib" } ||
                        repo.raw.first().any { it.notificationKey == "new-vib" })
                recovery.recover()
                assertEquals(setOf("test-key","new-vib"),repo.raw.first().map { it.notificationKey }.toSet())
                assertTrue(inbox.pending().isEmpty())
            } finally { db.close() }
        }
    }

    @Test fun disabledSourceIsCheckedAgainBeforeDiscardingItsIntakeFile() = withInbox { inbox,_,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                val id = requireNotNull(inbox.store(fixture()))
                var reads = 0
                val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(inbox,repo,sources = {
                    reads++
                    com.hipeteam.autoledger.notification.CaptureSources(
                        if(reads == 1) emptyMap() else mapOf(TransactionSource.TPBANK to "test.bank"),emptyList())
                })
                assertTrue(recovery.replay(id,repo.captureEpoch))
                assertEquals(1,repo.raw.first().size)
                assertTrue(inbox.pending().isEmpty())
            } finally { db.close() }
        }
    }

    private fun fixture() = NotificationInput("test.bank","test-key",123,Instant.ofEpochMilli(456),
        TransactionSource.TPBANK,"Giao dịch","Đã chi 100.000đ",textLines = listOf("Một dòng"))
    private fun withInbox(block: (CaptureInbox, () -> CaptureInbox, File) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val directory = File(app.cacheDir,"capture-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) { override fun getNoBackupFilesDir() = directory }
        val key = SecretKeySpec(ByteArray(32) { it.toByte() },"AES")
        fun reopen() = CaptureInbox(context,capacity = 2,loadKey = { key })
        try { block(reopen(),::reopen,directory) } finally { directory.deleteRecursively() }
    }
    @Test fun encryptedInputSurvivesRecreationUntilAcknowledged() = withInbox { inbox,reopen,directory ->
        val input = fixture()
        val id = requireNotNull(inbox.store(input))
        assertFalse(File(directory,"capture-inbox/$id").readBytes().toString(Charsets.UTF_8).contains(input.text!!))
        assertEquals(listOf(id),reopen().pending())
        assertEquals(input,reopen().read(id))
        reopen().acknowledge(id)
        assertNull(reopen().read(id))
        assertTrue(reopen().pending().isEmpty())
    }
    @Test fun repeatedCallbacksReuseThePendingFileEvenAfterRestartAndWhenFull() = withInbox { inbox,reopen,_ ->
        val input = fixture()
        val first = requireNotNull(inbox.store(input))
        assertEquals(first,inbox.store(input.copy(receivedAt = input.receivedAt.plusSeconds(10))))
        val revision = requireNotNull(inbox.store(input.copy(text = "Updated transaction")))
        assertNotEquals(first,revision)
        assertEquals(first,reopen().store(input))
        assertEquals(2,reopen().pending().size)
        inbox.acknowledge(first)
        assertNotEquals(first,inbox.store(input))
    }

    @Test fun recoveryDrainsIntakeWithoutAListenerAndMakesSpaceForRejectedEvents() = withInbox { inbox,reopen,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                var waiting = -1
                val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(reopen(),repo,
                    sources = { com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.TPBANK to "test.bank"),emptyList()) },
                    waiting = { waiting = it })
                inbox.store(fixture())
                inbox.store(fixture().copy(notificationKey = "second"))
                val rejected = fixture().copy(notificationKey = "third")
                assertNull(inbox.store(rejected))
                recovery.recover()
                assertEquals(0,waiting)
                assertEquals(2,repo.reviewCount.first())
                assertTrue(inbox.pending().isEmpty())
                assertNotNull(inbox.store(rejected))
                recovery.recover()
                assertEquals(3,repo.raw.first().size)
                assertEquals(3,repo.reviewCount.first())
            } finally { db.close() }
        }
    }

    @Test fun damagedIntakeDoesNotBlockHealthyEventsDuringRecovery() = withInbox { inbox,_,directory ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                val damaged = requireNotNull(inbox.store(fixture()))
                File(directory,"capture-inbox/$damaged").writeBytes(byteArrayOf(0))
                inbox.store(fixture().copy(notificationKey = "healthy"))
                val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(inbox,repo,
                    sources = { com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.TPBANK to "test.bank"),emptyList()) })
                recovery.recover()
                assertTrue(inbox.pending().isEmpty())
                assertEquals(listOf(damaged),inbox.quarantined())
                assertEquals("healthy",repo.raw.first().single().notificationKey)
                assertEquals(1,repo.reviewCount.first())
            } finally { db.close() }
        }
    }
    @Test fun boundedInboxNeverEvictsEarlierEvidenceAndClearInvalidatesPendingIds() = withInbox { inbox,reopen,_ ->
        val first = requireNotNull(inbox.store(fixture()))
        val second = requireNotNull(inbox.store(fixture().copy(notificationKey = "second")))
        assertNull(inbox.store(fixture().copy(notificationKey = "overflow")))
        assertEquals(setOf(first,second),reopen().pending().toSet())
        inbox.clear()
        assertNull(reopen().read(first))
        assertNotNull(reopen().store(fixture()))
    }
    @Test fun fullDamagedIntakeIsQuarantinedWithoutChangingCiphertextAndNewEventsCanProgress() = withInbox { inbox,reopen,directory ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                val ids = (1..2).map { requireNotNull(inbox.store(fixture().copy(notificationKey = "damaged-$it"))) }
                val damaged = ids.associateWith { id ->
                    val file = File(directory,"capture-inbox/$id")
                    file.readBytes().also { bytes -> bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); file.writeBytes(bytes) }
                }
                assertNull(inbox.store(fixture().copy(notificationKey = "new")))
                val recovery = com.hipeteam.autoledger.notification.CaptureRecovery(inbox,repo,
                    sources = { com.hipeteam.autoledger.notification.CaptureSources(mapOf(TransactionSource.TPBANK to "test.bank"),emptyList()) })
                recovery.recover()
                assertTrue(inbox.pending().isEmpty())
                assertEquals(ids.toSet(),reopen().quarantined().toSet())
                damaged.forEach { (id,bytes) -> assertArrayEquals(bytes,File(directory,"capture-quarantine/$id").readBytes()) }
                assertNotNull(inbox.store(fixture().copy(notificationKey = "new")))
                recovery.recover()
                assertEquals("new",repo.raw.first().single().notificationKey)
                inbox.clear()
                assertTrue(reopen().quarantined().isEmpty())
            } finally { db.close() }
        }
    }
    @Test fun databaseFailureRetainsAcceptedIntakeInsteadOfQuarantiningIt() = withInbox { inbox,_,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
            val id = requireNotNull(inbox.store(fixture()))
            db.close()
            assertTrue(runCatching { inbox.replay(id,mapOf(TransactionSource.TPBANK to "test.bank"),emptyList(),repo.captureEpoch,repo) }.isFailure)
            assertEquals(listOf(id),inbox.pending())
            assertTrue(inbox.quarantined().isEmpty())
        }
    }
    @Test fun tamperingFailsClosedAndPreservesEvidence() = withInbox { inbox,reopen,directory ->
        val id = requireNotNull(inbox.store(fixture()))
        val file = File(directory,"capture-inbox/$id")
        val bytes = file.readBytes(); bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); file.writeBytes(bytes)
        try { reopen().read(id); fail("Tampered input accepted") } catch (_: javax.crypto.AEADBadTagException) { }
        assertEquals(listOf(id),reopen().pending())
    }
    @Test fun resetAndHistoryReplacementInvalidateIntakeAndRejectOldCallbacks() = withInbox { inbox,reopen,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db,invalidateIntake = { inbox.clear() })
                inbox.store(fixture())
                val oldEpoch = repo.captureEpoch
                repo.clearAll()
                assertTrue(reopen().pending().isEmpty())
                assertNull(repo.capture(fixture(),oldEpoch))
                inbox.store(fixture())
                repo.replaceHistory { }
                assertTrue(reopen().pending().isEmpty())
                assertNull(repo.capture(fixture(),oldEpoch))
            } finally { db.close() }
        }
    }
    @Test fun replayUsesCurrentParserAssignmentAndDropsOnlyDisabledApps() = withInbox { inbox,reopen,_ ->
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
            try {
                val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
                val extended = listOf(com.hipeteam.autoledger.source.ExtendedSource("test.bank","Test bank"))
                val first = requireNotNull(inbox.store(fixture().copy(source = TransactionSource.GENERIC)))
                assertTrue(reopen().replay(first,mapOf(TransactionSource.TPBANK to "test.bank"),extended,repo.captureEpoch,repo))
                assertEquals("TPBANK",repo.raw.first().single().source)
                val second = requireNotNull(inbox.store(fixture().copy(notificationKey = "second")))
                assertTrue(reopen().replay(second,emptyMap(),extended,repo.captureEpoch,repo))
                assertEquals("GENERIC",repo.raw.first().single { it.notificationKey == "second" }.source)
                val disabled = requireNotNull(inbox.store(fixture().copy(notificationKey = "disabled")))
                assertFalse(reopen().replay(disabled,emptyMap(),emptyList(),repo.captureEpoch,repo))
                assertEquals(2,repo.raw.first().size)
                assertTrue(reopen().pending().isEmpty())
            } finally { db.close() }
        }
    }
}
