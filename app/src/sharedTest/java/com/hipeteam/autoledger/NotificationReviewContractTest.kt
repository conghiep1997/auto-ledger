package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.time.Instant

abstract class NotificationReviewContractTest {
    protected abstract fun context(): Context
    private lateinit var db: AutoLedgerDatabase
    private lateinit var repo: NotificationRepository
    private val now = Instant.parse("2026-10-03T07:00:00Z")
    private fun sample(key: String = "unclear") = NotificationInput("test.bank",key,1L,now,TransactionSource.TPBANK,
        title = "Thông báo thử nghiệm",text = "Nội dung thử nghiệm chưa đủ thông tin để ghi nhận.")
    private fun entry() = ManualEntry("EXPENSE","DEBIT",50000L,"FOOD","Ăn trưa")
    private fun futureParser() = ParserRegistry(listOf(object : TransactionParser {
        override val source = TransactionSource.TPBANK
        override val version = 99
        override fun parse(notification: NotificationInput) = ParseResult.Success(Transaction(source = source,
            accountType = AccountType.BANK_ACCOUNT,accountIdentifier = "masked",transactionTime = now,
            direction = Direction.CREDIT,amount = 999999L,description = "new interpretation",rawText = notification.rawText,
            parserVersion = version,createdAt = now))
    }))
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        repo = NotificationRepository(db)
        db.ledgerDao().seedCategories(DefaultCategories.values)
    }
    @After fun close() { db.close() }
    @Test fun previewsAreBoundedButOpeningPreservesFullEvidence() = runBlocking {
        val input = sample().copy(title = "T".repeat(1000),text = "x".repeat(12000))
        repo.capture(input)
        val preview = repo.rawPreviews.first().single()
        assertEquals(200,preview.title?.length)
        assertEquals(500,preview.preview.length)
        val full = repo.rawDetail(preview.id)
        assertEquals(input.title,full.title)
        assertEquals(input.text,full.text)
        assertEquals(500,repo.reviewPreviews(false,0).first().single().preview.length)
    }

    @Test fun previewPagesKeepReviewAndOfficialMoMoFilters() = runBlocking {
        repo.capture(sample())
        val original = repo.raw.first().single()
        val dao = db.ledgerDao()
        for (index in 1..51) dao.insertRaw(original.copy(id = 0,
            deliveryIdentity = "preview-$index",receivedAt = original.receivedAt + index))
        val first = repo.reviewPreviews(false,0).first()
        val second = repo.reviewPreviews(false,1).first()
        assertEquals(50,first.size)
        assertEquals(2,second.size)
        assertTrue(first.map { it.id }.intersect(second.map { it.id }.toSet()).isEmpty())
        assertTrue(first.first().id > first.last().id)
        dao.updateRaw(original.copy(reviewState = "DISMISSED"))
        assertEquals(original.id,repo.reviewPreviews(true,0).first().single().id)
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "official-momo",source = "MOMO",
            packageName = com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME))
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "wrong-momo",source = "MOMO"))
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "wrong-source",
            packageName = com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME))
        assertEquals(com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,
            repo.momoPreviews.first().single().packageName)
        assertTrue(runCatching { repo.rawDetail(Long.MAX_VALUE) }.isFailure)
    }

    @Test fun explicitBookingKeepsEvidenceAndSurvivesNewParserReplay() = runBlocking {
        repo.ingest(sample())
        assertEquals(1,repo.reviewCount.first())
        assertTrue(repo.transactions.first().isEmpty())
        val raw = repo.reviewNotifications(false,0).first().single()
        val chosenTime = now.minusSeconds(86400).toEpochMilli()
        val id = repo.confirmNotification(raw.id,entry().copy(occurredAt = chosenTime))
        val ledger = LedgerRepository(db)
        val t = ledger.detail(id).transaction
        assertEquals("MANUAL",t.entryOrigin); assertEquals("USER_ENTERED",t.timestampOrigin)
        assertEquals(chosenTime,t.transactionTime); assertEquals("DEBIT",t.direction)
        assertEquals(50000L,t.amount); assertEquals("FOOD",t.categoryOverride)
        assertNull(t.transactionId); assertNull(t.accountIdentifier); assertNull(t.balance)
        assertEquals(raw.rawText,ledger.detail(id).raw.single().rawText)
        ledger.edit(id,"EXPENSE","SHOPPING","Edited",true,60000L)
        NotificationRepository(db,futureParser()).reprocess()
        repo.ingest(sample())
        assertEquals(1,repo.transactions.first().size)
        val edited = ledger.detail(id).transaction
        assertEquals(60000L,edited.amount); assertEquals("IGNORED",edited.status)
        assertEquals("Edited",edited.descriptionOverride); assertEquals("SHOPPING",edited.categoryOverride)
        assertEquals(0,repo.reviewCount.first())
        assertEquals("CONFIRMED",db.ledgerDao().raw(raw.id)?.reviewState)
        assertTrue(runCatching { repo.confirmNotification(raw.id,entry()) }.isFailure)
    }
    @Test fun manualCorrectionsRequireOwnershipAndProtectParserValues() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        val ledger = LedgerRepository(db)
        assertTrue(runCatching { ledger.edit(id,"TRANSFER",null,"",false) }.isFailure)
        ledger.edit(id,"INCOME",null,"Correction",false,70000L,manualDirection = "CREDIT")
        assertEquals("CREDIT",ledger.detail(id).transaction.direction)
        assertEquals("INCOME",ledger.detail(id).transaction.effectiveType())
        assertTrue(runCatching { ledger.resetOverrides(id) }.isFailure)
        NotificationRepository(db,futureParser()).ingest(sample("parsed-values"))
        val parsed = repo.transactions.first().single { it.id != id }
        assertTrue(runCatching { ledger.edit(parsed.id,"INCOME",null,"",false,1L) }.isFailure)
        assertTrue(runCatching { ledger.edit(parsed.id,"EXPENSE",null,"",false,manualDirection = "DEBIT") }.isFailure)
        assertEquals(999999L,ledger.detail(parsed.id).transaction.amount)
    }
    @Test fun ignoredRawIsReversibleAndExcludedFromAutomaticReplay() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        repo.dismissNotification(raw.id,true)
        NotificationRepository(db,futureParser()).reprocess()
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(0,repo.reviewCount.first())
        assertEquals(raw.id,repo.reviewNotifications(true,0).first().single().id)
        repo.dismissNotification(raw.id,false)
        assertEquals(1,repo.reviewCount.first())
        repo.confirmNotification(raw.id,entry())
        assertEquals("RECEIVED_FALLBACK",db.ledgerDao().linkedTransaction(raw.id)?.timestampOrigin)
        assertTrue(runCatching { repo.dismissNotification(raw.id,true) }.isFailure)
    }
    @Test fun concurrentConfirmationsBookOnlyOnce() = runBlocking {
        repo.ingest(sample())
        val id = repo.reviewNotifications(false,0).first().single().id
        val first = async { runCatching { repo.confirmNotification(id,entry()) }.isSuccess }
        val second = async { runCatching { repo.confirmNotification(id,entry()) }.isSuccess }
        assertEquals(1,listOf(first.await(),second.await()).count { it })
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun exactRecaptureAfterRawDeletionRestoresEvidenceWithoutBookingAgain() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        repo.deleteRaw(raw.id)
        assertEquals("",LedgerRepository(db).detail(id).transaction.rawText)
        repo.ingest(sample().copy(receivedAt = now.plusSeconds(1)))
        assertEquals(1,repo.transactions.first().size)
        assertEquals(id,repo.reviewDetail(repo.raw.first().single().id).relatedTransaction?.id)
        assertEquals(raw.rawText,LedgerRepository(db).detail(id).transaction.rawText)
        assertEquals(0,repo.reviewCount.first())
    }
    @Test fun changedRevisionDoesNotOverrideOrCreateDuplicateManualBooking() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        NotificationRepository(db,futureParser()).ingest(sample().copy(text = "Updated synthetic notification"))
        val revision = repo.reviewNotifications(false,0).first().single()
        assertEquals("MANUAL_REVISION_REVIEW",revision.reason)
        assertEquals(id,repo.reviewDetail(revision.id).relatedTransaction?.id)
        assertEquals(1,repo.transactions.first().size)
        assertTrue(runCatching { repo.confirmNotification(revision.id,entry()) }.isFailure)
        assertEquals(50000L,db.ledgerDao().transaction(id)?.amount)
        repo.acknowledgeReview(revision.id)
        assertEquals(0,repo.reviewCount.first())
        assertEquals(id,db.ledgerDao().linkedTransaction(revision.id)?.id)
        assertEquals(2,db.ledgerDao().evidence(id).size)
    }
    @Test fun changedRevisionAfterEvidenceCleanupKeepsManualEventAssociation() = runBlocking {
        for(cleanup in listOf(false,true)) {
            val input = sample("retained-event-$cleanup")
            repo.ingest(input)
            val raw = repo.reviewNotifications(false,0).first().single()
            val id = repo.confirmNotification(raw.id,entry())
            if(cleanup) repo.cleanupRaw(now.plusSeconds(1).toEpochMilli()) else repo.deleteRaw(raw.id)
            NotificationRepository(db,futureParser()).ingest(input.copy(text = "Updated synthetic notification"))
            val revision = repo.reviewNotifications(false,0).first().single()
            assertEquals("MANUAL_REVISION_REVIEW",revision.reason)
            assertEquals(id,repo.reviewDetail(revision.id).relatedTransaction?.id)
            assertTrue(runCatching { repo.confirmNotification(revision.id,entry()) }.isFailure)
            repo.acknowledgeReview(revision.id)
            assertEquals(50000L,db.ledgerDao().transaction(id)?.amount)
        }
        assertEquals(2,repo.transactions.first().size)
        repo.clearAll()
        repo.ingest(sample("retained-event-false"))
        val raw = repo.reviewNotifications(false,0).first().single()
        repo.confirmNotification(raw.id,entry())
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun parsedHistoryThatBecomesUnsupportedRemainsVisibleForReview() = runBlocking {
        NotificationRepository(db,futureParser()).ingest(sample())
        val transaction = repo.transactions.first().single()
        repo.reprocess()
        val raw = repo.reviewNotifications(false,0).first().single()
        assertEquals(transaction.id,repo.reviewDetail(raw.id).relatedTransaction?.id)
        assertEquals(1,repo.reviewCount.first())
        assertTrue(runCatching { repo.confirmNotification(raw.id,entry()) }.isFailure)
        repo.acknowledgeReview(raw.id)
        assertEquals(0,repo.reviewCount.first())
        assertEquals(999999L,db.ledgerDao().transaction(transaction.id)?.amount)
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun validationAndOwnershipFailuresNeverWritePartialTransactions() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        listOf(entry().copy(amount = 0L),entry().copy(amount = -1L),entry().copy(direction = "CREDIT"),
            entry().copy(category = "missing"),entry().copy(type = "UNKNOWN"),entry().copy(type = "TRANSFER"),
            entry().copy(occurredAt = -1L)).forEach {
            assertTrue(runCatching { repo.confirmNotification(raw.id,it) }.isFailure)
        }
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(1,repo.reviewCount.first())
        val id = repo.confirmNotification(raw.id,entry().copy(type = "TRANSFER",ownershipConfirmed = true))
        assertEquals("TRANSFER",db.ledgerDao().transaction(id)?.effectiveType())
        assertEquals(0L,AccountingTotals.fromTotals(db.ledgerDao().observeTotals().first()).net)
    }
    @Test fun summaryAlreadyParsedAndErasedInputsCannotBeBookedManually() = runBlocking {
        repo.ingest(sample().copy(groupSummary = true))
        val summary = repo.raw.first().single()
        assertTrue(runCatching { repo.confirmNotification(summary.id,entry()) }.isFailure)
        repo.dismissNotification(summary.id,true)
        NotificationRepository(db,futureParser()).ingest(sample("parsed"))
        val parsed = repo.raw.first().single { !it.groupSummary }
        assertTrue(runCatching { repo.confirmNotification(parsed.id,entry()) }.isFailure)
        repo.clearAll()
        assertTrue(runCatching { repo.confirmNotification(parsed.id,entry()) }.isFailure)
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(0,repo.reviewCount.first())
    }
    @Test fun reviewPagesAreBoundedAndIndependentOfDebugInboxLimit() = runBlocking {
        repeat(105) { repo.ingest(sample("sample-$it")) }
        assertEquals(100,repo.raw.first().size)
        assertEquals(105,repo.reviewCount.first())
        val first = repo.reviewNotifications(false,0).first()
        val second = repo.reviewNotifications(false,1).first()
        assertEquals(50,first.size); assertEquals(50,second.size)
        assertEquals(5,repo.reviewNotifications(false,2).first().size)
        assertTrue(first.map { it.id }.toSet().intersect(second.map { it.id }.toSet()).isEmpty())
    }
}
