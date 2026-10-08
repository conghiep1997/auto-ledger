package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.parser.GenericNotificationParser
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.backup.EncryptedBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.time.Instant

abstract class ExtendedSourcesContractTest {
    @Test fun learningActivationRecoversOnlyAfterTransactionCommit() = runBlocking {
        settings.saveExtendedSource(source)
        val sample = "Operation completed 42000 VND"
        val rawId = requireNotNull(repo.capture(input("durable-learning",sample)))
        val learned = source.copy(rules = listOf(GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE)))
        val transactionId = repo.confirmNotification(rawId,ManualEntry("EXPENSE","DEBIT",42000,null,"Confirmed",Instant.parse("2026-10-07T01:00:00Z").toEpochMilli()),learned)
        assertTrue(settings.extendedSources.first().single().rules.isEmpty())
        assertEquals(transactionId,db.ledgerDao().pendingLearn().single().id)
        val restarted = NotificationRepository(db,extendedSources = { settings.extendedSources.first() })
        restarted.completeLearnedSources(settings)
        restarted.completeLearnedSources(settings)
        assertTrue(db.ledgerDao().pendingLearn().isEmpty())
        assertEquals(learned,settings.extendedSources.first().single())
        assertEquals(1,restarted.transactions.first().size)
    }
    protected abstract fun context(): Context
    private lateinit var db: AutoLedgerDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var repo: NotificationRepository
    private lateinit var previousSources: Map<TransactionSource,String>
    private lateinit var previousExtended: String
    private lateinit var previousSelection: com.hipeteam.autoledger.settings.LedgerSelection
    private lateinit var previousZone: String
    private var previousRetention = 0
    private var previousHidden = false
    private val source = ExtendedSource("test.otherbank","Other bank")
    private fun input(key: String,text: String,time: Instant = Instant.parse("2026-10-07T01:00:00Z")) =
        NotificationInput(source.packageName,key,1000,time,TransactionSource.GENERIC,text = text)
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        settings = SettingsRepository(context())
        previousSources = settings.sources.first()
        previousExtended = ExtendedSourceCodec.encode(settings.extendedSources.first())
        previousSelection = settings.ledgerSelection.first()
        previousZone = settings.reportingZone.first()
        previousRetention = settings.retentionDays.first()
        previousHidden = settings.amountsHidden.first()
        settings.reset()
        repo = NotificationRepository(db,extendedSources = { settings.extendedSources.first() })
    }
    @After fun close() = runBlocking {
        settings.reset()
        settings.restoreSources(previousSources)
        settings.restoreExtendedSources(previousExtended)
        settings.saveLedgerSelection(previousSelection)
        settings.setZone(previousZone)
        settings.setRetention(previousRetention)
        settings.setAmountsHidden(previousHidden)
        db.close()
    }

    @Test fun sourceRulesPersistDisableAndResetWithoutChangingStandardSources() = runBlocking {
        settings.setPackage(TransactionSource.VIB,"test.vib")
        val learned = source.copy(rules = listOf(GenericNotificationParser.learn("Operation completed 42000 VND","42000",TransactionType.EXPENSE)))
        settings.saveExtendedSource(learned)
        assertEquals(listOf(learned),SettingsRepository(context()).extendedSources.first())
        assertEquals("test.vib",settings.sources.first()[TransactionSource.VIB])
        settings.disableSources()
        assertEquals(learned.copy(enabled = false),settings.extendedSources.first().single())
        assertTrue(settings.sources.first().values.all { it.isBlank() })
        settings.removeExtendedSource(source.packageName)
        assertTrue(settings.extendedSources.first().isEmpty())
    }
    @Test fun flexiblePreviewIsScopedReadOnlyAndPersistsWithoutSampleText() = runBlocking {
        val sample = "Operation complete: 42000 VND; Merchant: Test Shop"
        val configured = source.copy(rules = listOf(GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE,true)))
        settings.saveExtendedSource(source)
        repo.ingest(input("preview","Operation complete: 55000 VND; Merchant: Other Shop"))
        repo.ingest(input("failed","Operation failed: 55000 VND; Merchant: Other Shop"))
        repo.ingest(input("other","Operation complete: 66000 VND; Merchant: Other Shop").copy(packageName = "test.anotherbank"))
        val preview = repo.previewTemplate(configured)
        assertEquals(2,preview.size)
        assertEquals(1,preview.count { it.second is com.hipeteam.autoledger.parser.ParseResult.Success })
        assertTrue(repo.transactions.first().isEmpty())
        assertTrue(settings.extendedSources.first().single().rules.isEmpty())
        settings.saveExtendedSource(configured)
        assertEquals(configured,SettingsRepository(context()).extendedSources.first().single())
        assertFalse(ExtendedSourceCodec.encode(listOf(configured)).contains("Test Shop"))
    }
    @Test fun pipelineBooksRefundKeepsAmbiguityInReviewAndReplaysUpdatesOnce() = runBlocking {
        settings.saveExtendedSource(source)
        repo.ingest(input("refund","Refund completed +42000 VND"))
        val first = repo.transactions.first().single()
        assertEquals("REFUND",first.type)
        assertEquals("GENERIC",first.source)
        assertEquals("PARSER",db.ledgerDao().transaction(first.id)?.entryOrigin)
        repo.ingest(input("refund","Refund completed +42000 VND",Instant.parse("2026-10-07T01:01:00Z")))
        assertEquals(first.id,repo.transactions.first().single().id)
        repo.ingest(input("unclear","Transaction 42000 VND"))
        assertEquals(1,repo.reviewCount.first())
        assertEquals(1,repo.transactions.first().size)
        settings.saveExtendedSource(source.copy(rules = listOf(GenericNotificationParser.learn("Transaction 42000 VND","42000",TransactionType.EXPENSE))))
        repo.reprocess(ReprocessFilter(source = "GENERIC",status = "AMBIGUOUS"))
        assertEquals(2,repo.transactions.first().size)
        assertEquals(0,repo.reviewCount.first())
        repo.reprocess(ReprocessFilter(source = "GENERIC"))
        assertEquals(2,repo.transactions.first().size)
    }
    @Test fun backupRestoresGenericHistoryAndJournalRestoresExtendedConfiguration() = runBlocking {
        settings.saveExtendedSource(source)
        repo.ingest(input("expense","Payment successful 42000 VND"))
        val backup = EncryptedBackup(db,repo,settings,context().cacheDir)
        val output = java.io.ByteArrayOutputStream()
        backup.export(output,"synthetic-password123".toCharArray())
        run {
            backup.restore(java.io.ByteArrayInputStream(output.toByteArray()),"synthetic-password123".toCharArray())
            assertEquals("GENERIC",repo.transactions.first().single().source)
            assertFalse(settings.extendedSources.first().single().enabled)
            backup.writeRestoreJournal(settings.sources.first(),ExtendedSourceCodec.encode(listOf(source)))
            backup.recoverInterruptedRestore()
            assertEquals(listOf(source),settings.extendedSources.first())
        }
    }
}
