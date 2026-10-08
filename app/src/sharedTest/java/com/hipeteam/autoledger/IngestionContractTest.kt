package com.hipeteam.autoledger

import androidx.room.Room
import android.content.Context
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.transfer.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import org.junit.*
import org.junit.Assert.*
import java.time.Instant

abstract class IngestionContractTest {
    protected abstract fun context(): Context
    private lateinit var db: AutoLedgerDatabase
    private lateinit var repo: NotificationRepository
    private val sample = """
        (TPBank): 02/10/26;14:31
        TK: xxxx****
        PS:+500.000VND
        SD: 7.360.370VND
        SD KHA DUNG: 7.360.370VND
        ND: NGUOI GUI MAU chuyen tien
        SO GD: TESTINCOME001
    """.trimIndent()
    private fun input(key: String = "one", text: String = sample) = NotificationInput("test.package", key, 1,
        Instant.parse("2026-10-02T07:32:00Z"), TransactionSource.TPBANK, text = text)
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context(),
            AutoLedgerDatabase::class.java).build()
        repo = NotificationRepository(db)
    }
    @After fun close() = db.close()
    @Test fun captureCommitsBeforeParsingAndRecoveryIsIdempotent() = runBlocking {
        val first = repo.capture(input())
        assertNotNull(first)
        assertEquals(first,repo.capture(input()))
        assertEquals("PENDING",repo.raw.first().single().parseStatus)
        assertTrue(repo.transactions.first().isEmpty())
        // A new repository represents interruption between durable capture and processing.
        val restarted = NotificationRepository(db)
        restarted.resumePending()
        restarted.resumePending()
        assertEquals(1,restarted.transactions.first().size)
        assertEquals("PARSED",restarted.raw.first().single().parseStatus)
    }
    @Test fun captureHealthSeparatesPendingFailedAndReviewedRecords() = runBlocking {
        val dao = db.ledgerDao()
        assertEquals(0L,repo.health.first().stored)
        val pending = repo.capture(input())!!
        val original = dao.raw(pending)!!
        dao.insertRaw(original.copy(id=0,deliveryIdentity="failed",parseStatus="RETRYABLE_ERROR",attempts=3))
        dao.insertRaw(original.copy(id=0,deliveryIdentity="dismissed",reviewState="DISMISSED"))
        val health = repo.health.first()
        assertEquals(3L,health.stored); assertEquals(1L,health.pending)
        assertEquals(1L,health.failed); assertEquals(2L,health.review)
        assertEquals(original.receivedAt,health.lastReceivedAt)
        repo.resumePending()
        assertEquals(0L,repo.health.first().pending)
        assertEquals(1L,repo.health.first().failed)
    }

    @Test fun duplicateCaptureDoesNotAttemptAnotherWrite() = runBlocking {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE capture_write_count (count INTEGER NOT NULL)")
        sql.execSQL("INSERT INTO capture_write_count VALUES (0)")
        sql.execSQL("CREATE TRIGGER capture_insert_probe BEFORE INSERT ON raw_notifications BEGIN UPDATE capture_write_count SET count = count + 1; END")
        val id = repo.capture(input())
        repeat(20) { assertEquals(id,repo.capture(input())) }
        sql.query("SELECT count FROM capture_write_count").use {
            assertTrue(it.moveToFirst()); assertEquals(1,it.getInt(0))
        }
        // A changed revision still writes independent evidence.
        repo.capture(input(text = sample + "\nChanged revision"))
        sql.query("SELECT count FROM capture_write_count").use {
            assertTrue(it.moveToFirst()); assertEquals(2,it.getInt(0))
        }
    }

    @Test fun captureBurstKeepsEveryIndependentEventUntilRecovery() = runBlocking {
        repeat(60) { index ->
            repo.capture(input("burst-$index",sample.replace("TESTINCOME001","BURST$index")))
        }
        assertTrue(repo.transactions.first().isEmpty())
        repo.resumePending()
        assertEquals(60,repo.transactions.first().size)
        repo.resumePending()
        assertEquals(60,repo.transactions.first().size)
    }
    @Test fun momoRealSamplePersistsCompleteFieldsAndReplaysOnce() = runBlocking {
        val title = "Nhận tiền chuyển khoản vào Túi Thần Tài"
        val text = "Bạn đã nhận 10.000đ vào Túi Thần Tài bằng phương thức chuyển khoản từ ngân hàng."
        val n = input().copy(packageName = com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,
            source = TransactionSource.MOMO, title = title, text = text)
        repo.ingest(n); repo.ingest(n); repo.reprocess()
        val raw = repo.momoSamples.first().single()
        assertEquals(title, raw.title)
        assertEquals(text, raw.text)
        assertEquals(title + "\n" + text, raw.rawText)
        assertEquals("PARSED", raw.parseStatus)
        val transaction = repo.transactions.first().single()
        assertEquals("MOMO_GOD_OF_WEALTH", transaction.accountType)
        assertEquals("CREDIT", transaction.direction)
        assertEquals("INCOME", transaction.type)
        assertEquals("TRANSFER", transaction.category)
        assertEquals(10000L, transaction.amount)
    }
    @Test fun replayAndReferenceDeduplicationRetainEvidence() = runBlocking {
        repo.ingest(input()); repo.ingest(input()); repo.ingest(input("two")); repo.reprocess()
        assertEquals(1, repo.transactions.first().size)
        assertEquals(2, repo.raw.first().size)
        assertTrue(repo.raw.first().all { it.parseStatus == "PARSED" })
    }
    @Test fun distinctReferencesAndIndependentEqualCardTransactionsSurvive() = runBlocking {
        repo.ingest(input()); repo.ingest(input("two", sample.replace("TESTINCOME001", "TESTINCOME002")))
        val card = "Thẻ tín dụng ••••1234, phát sinh -87,320 đ vào lúc 17:06 02/10/2026. Hạn mức khả dụng..."
        repo.ingest(input("card1", card).copy(source = TransactionSource.VIB))
        repo.ingest(input("card2", card).copy(source = TransactionSource.VIB))
        assertEquals(4, repo.transactions.first().size)
    }
    @Test fun rawIsDurableWhenUnsupportedAndCanResumeAfterInterruptedProcessing() = runBlocking {
        val unsupported = object : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 0
            override fun parse(notification: NotificationInput) = ParseResult.Failure(ParseStatus.UNSUPPORTED, "TEST")
        }
        NotificationRepository(db, ParserRegistry(listOf(unsupported))).ingest(input())
        assertTrue(repo.transactions.first().isEmpty())
        val raw = repo.raw.first().single()
        db.ledgerDao().updateRaw(raw.copy(parseStatus = "PENDING"))
        repo.resumePending()
        assertEquals(1, repo.transactions.first().size)
        assertEquals("PARSED", repo.raw.first().single().parseStatus)
    }
    @Test fun reprocessPreservesOverridesAndRawDeletionRetainsTransaction() = runBlocking {
        repo.ingest(input())
        val t = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        db.ledgerDao().updateTransaction(t.copy(categoryOverride = "Salary", descriptionOverride = "Manual", status = "IGNORED"))
        repo.reprocess()
        val updated = repo.transactions.first().single()
        assertEquals("Salary", db.ledgerDao().transaction(updated.id)!!.categoryOverride)
        assertEquals("Manual", db.ledgerDao().transaction(updated.id)!!.descriptionOverride)
        assertEquals("IGNORED", updated.status)
        repo.deleteRaw(repo.raw.first().single().id)
        assertTrue(repo.raw.first().isEmpty())
        assertEquals(1, repo.transactions.first().size)
        assertEquals("", db.ledgerDao().transaction(repo.transactions.first().single().id)!!.rawText)
    }
    @Test fun replayCannotKeepAnOverrideAgainstAnOppositeDirection() = runBlocking {
        val card = "Thẻ tín dụng ••••1234, phát sinh -87,320 đ vào lúc 17:06 02/10/2026. Hạn mức khả dụng..."
        val n = input("direction-review",card).copy(source = TransactionSource.VIB)
        repo.ingest(n)
        val old = requireNotNull(db.ledgerDao().transaction(repo.transactions.first().single().id))
        db.ledgerDao().updateTransaction(old.copy(typeOverride = "EXPENSE"))
        val changedParser = object : TransactionParser {
            override val source = TransactionSource.VIB
            override val version = 99
            override fun parse(notification: NotificationInput): ParseResult {
                val parsed = com.hipeteam.autoledger.parser.vib.VibParser().parse(notification) as ParseResult.Success
                return ParseResult.Success(parsed.transaction.copy(direction = com.hipeteam.autoledger.transaction.model.Direction.CREDIT))
            }
        }
        NotificationRepository(db,ParserRegistry(listOf(changedParser))).reprocess()
        assertEquals("DEBIT",db.ledgerDao().transaction(old.id)?.direction)
        assertEquals("EXPENSE",db.ledgerDao().transaction(old.id)?.typeOverride)
        assertEquals("AMBIGUOUS",repo.raw.first().single().parseStatus)
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun confirmationAndUndoKeepBothTransferLegsAndExcludeTheirTotals() = runBlocking {
        repo.ingest(input())
        val first = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        val second = first.copy(id = 0, identity = "synthetic_momo", source = "MOMO", direction = "DEBIT", parsedType = "EXPENSE",
            accountType = "WALLET", description = "Chuyển đến tài khoản của tôi", transactionId = null)
        val secondId = db.ledgerDao().insertTransaction(second)
        val candidate = RelationCandidate(first.id, secondId, RelationKind.INTERNAL_TRANSFER)
        assertTrue(repo.links.first().isEmpty())
        repo.confirm(candidate)
        assertEquals(2, repo.transactions.first().size)
        assertEquals(2, repo.links.first().size)
        val totals = com.hipeteam.autoledger.transaction.model.AccountingTotals.from(repo.transactions.first())
        assertEquals(0L, totals.income)
        assertEquals(0L, totals.expenses)
        repo.reprocess()
        assertEquals(2, repo.links.first().size)
        repo.unlink(first.id)
        assertTrue(repo.links.first().isEmpty())
    }
    @Test fun duplicateEvidenceCanBeConfirmedAndUndone() = runBlocking {
        repo.ingest(input())
        val first = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        val secondId = db.ledgerDao().insertTransaction(first.copy(id = 0, identity = "synthetic_momo", source = "MOMO"))
        repo.confirm(RelationCandidate(first.id, secondId, RelationKind.DUPLICATE_EVIDENCE))
        assertEquals("IGNORED", db.ledgerDao().transaction(secondId)!!.status)
        repo.unlink(first.id)
        assertEquals("ACTIVE", db.ledgerDao().transaction(secondId)!!.status)
    }

    @Test fun accountingIncludesHistoryBeyondTheRecentUiWindow() = runBlocking {
        repo.ingest(input())
        val template = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        repeat(205) { index -> db.ledgerDao().insertTransaction(template.copy(id = 0, identity = "history_$index", transactionId = "history_$index")) }
        assertEquals(NotificationRepository.RECENT_TRANSACTION_LIMIT, repo.transactions.first().size)
        assertEquals(206L * template.amount, repo.totals.first()!!.income)
    }
    @Test fun referenceCollisionDoesNotOverwriteFinancialHistory() = runBlocking {
        repo.ingest(input())
        repo.ingest(input("collision", sample.replace("+500.000", "+600.000")))
        assertEquals(500_000L, repo.transactions.first().single().amount)
        assertEquals("AMBIGUOUS", repo.raw.first().first { it.notificationKey == "collision" }.parseStatus)
    }
    @Test fun deletionRetainsOtherRawEvidenceUntilLastRecordIsDeleted() = runBlocking {
        repo.ingest(input()); repo.ingest(input("second"))
        repo.deleteRaw(repo.raw.first().first { it.notificationKey == "second" }.id)
        val t = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        assertEquals(sample, t.rawText)
        repo.deleteRaw(repo.raw.first().single().id)
        assertEquals("", db.ledgerDao().transaction(t.id)!!.rawText)
    }
    @Test fun confirmedTransferCannotSilentlyChangeItsTimestampOnReprocess() = runBlocking {
        repo.ingest(input())
        val first = db.ledgerDao().transaction(repo.transactions.first().single().id)!!
        val secondId = db.ledgerDao().insertTransaction(first.copy(id = 0, identity = "synthetic_wallet", source = "MOMO",
            direction = "DEBIT", parsedType = "EXPENSE", accountType = "WALLET", transactionId = null))
        repo.confirm(RelationCandidate(first.id, secondId, RelationKind.INTERNAL_TRANSFER))
        val changedParser = object : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 2
            override fun parse(notification: NotificationInput): ParseResult {
                val original = (com.hipeteam.autoledger.parser.tpbank.TpBankParser().parse(notification) as ParseResult.Success).transaction
                return ParseResult.Success(original.copy(transactionTime = original.transactionTime.plusSeconds(86_400), parserVersion = version))
            }
        }
        NotificationRepository(db, ParserRegistry(listOf(changedParser))).reprocess()
        assertEquals(first.transactionTime, db.ledgerDao().transaction(first.id)!!.transactionTime)
        assertEquals("AMBIGUOUS", repo.raw.first().single().parseStatus)
        assertEquals(2, repo.links.first().size)
    }

    @Test fun newRawInputIsDurableWhileAnOlderReprocessIsBlocked() = runBlocking {
        repo.ingest(input())
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val slowParser = object : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 1
            override fun parse(notification: NotificationInput): ParseResult {
                if (calls.incrementAndGet() == 1) {
                    started.countDown()
                    check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
                }
                return com.hipeteam.autoledger.parser.tpbank.TpBankParser().parse(notification)
            }
        }
        val slowRepo = NotificationRepository(db, ParserRegistry(listOf(slowParser)))
        val replay = launch(Dispatchers.Default) { slowRepo.reprocess() }
        try {
            assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
            val arrival = launch(Dispatchers.IO) {
                slowRepo.ingest(input("live", sample.replace("TESTINCOME001", "TESTINCOME002")))
            }
            withTimeout(5_000) {
                while (repo.raw.first().none { it.notificationKey == "live" }) delay(10)
            }
            assertEquals("PENDING", repo.raw.first().first { it.notificationKey == "live" }.parseStatus)
            release.countDown()
            arrival.join(); replay.join()
            assertEquals(2, repo.transactions.first().size)
        } finally { release.countDown(); replay.cancel() }
    }
}
