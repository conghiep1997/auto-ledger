package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import java.time.*
import java.util.UUID

abstract class FinancialTrustContractTest {
    protected abstract fun context(): Context
    private lateinit var db: AutoLedgerDatabase
    private lateinit var ledger: LedgerRepository
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val date = LocalDate.of(2024,1,15)
    private val start get() = date.atStartOfDay(zone).toInstant().toEpochMilli()
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        ledger = LedgerRepository(db)
        db.ledgerDao().seedCategories(DefaultCategories.values)
    }
    @After fun close() { db.close() }
    private suspend fun payment(amount: Long = 50_000,type: String = "EXPENSE",booking: String = "CONFIRMED",status: String = "ACTIVE",time: Long = start+1000): Long {
        val id = ledger.createManual(UUID.randomUUID().toString(),ManualEntry(type,if(type == "EXPENSE") "DEBIT" else "CREDIT",amount,"FOOD","Payment",time,accountName = "Cash"))
        val old = requireNotNull(db.ledgerDao().transaction(id))
        db.ledgerDao().updateTransaction(old.copy(source = "GENERIC",entryOrigin = "PARSER",accountIdentifier = "test.bank",sourcePackage = "test.bank",bookingState = booking,status = status))
        return id
    }
    private fun plan() = RecurringEntryEntity(UUID.randomUUID().toString(),"Rent","EXPENSE",50_000,"FOOD","",date.toString(),"MONTH",15,1)

    @Test fun provisionalIsVisibleButExcludedFromEveryAccountingProjectionUntilConfirmed() = runBlocking {
        val id = payment(booking = "PROVISIONAL")
        ledger.planning.saveBudget(BudgetEntity("",100_000))
        assertEquals("PROVISIONAL",ledger.history(HistoryFilter()).first().single().bookingState)
        assertTrue(ledger.history(HistoryFilter(status = "ACTIVE")).first().isEmpty())
        assertEquals(id,ledger.history(HistoryFilter(status = "PROVISIONAL")).first().single().id)
        assertEquals("PROVISIONAL",db.ledgerDao().exportBatch(0,Long.MAX_VALUE,0,Long.MAX_VALUE).single().bookingState)
        assertEquals(0L,AccountingTotals.from(ledger.history(HistoryFilter()).first()).expenses)
        assertTrue(ledger.totals(0,Long.MAX_VALUE).first().isEmpty())
        assertTrue(ledger.monthlyBreakdown(0,Long.MAX_VALUE).first().isEmpty())
        assertTrue(ledger.categoryTotals(0,Long.MAX_VALUE).first().isEmpty())
        assertEquals(0L,ledger.series(listOf(TimeBucket(start,start+86_400_000))).first().single().expense)
        assertEquals(0L,ledger.planning.budgetProgress(YearMonth.from(date),zone).first().single().spent)
        assertEquals(100_000L,ledger.accountBalance(AccountCheckpoint("APP|test.bank",100_000,start),start+10_000).first())
        assertTrue(ledger.planning.candidates(plan(),date.toString(),zone).first().isEmpty())
        ledger.confirmProvisional(id)
        ledger.confirmProvisional(id)
        assertEquals(50_000L,AccountingTotals.fromTotals(ledger.totals(0,Long.MAX_VALUE).first()).expenses)
        assertEquals(50_000L,ledger.series(listOf(TimeBucket(start,start+86_400_000))).first().single().expense)
        assertEquals(50_000L,ledger.planning.budgetProgress(YearMonth.from(date),zone).first().single().spent)
        assertEquals(50_000L,ledger.accountBalance(AccountCheckpoint("APP|test.bank",100_000,start),start+10_000).first())
    }

    @Test fun existingPaymentSettlesOccurrenceWithoutCreatingTransactionAndRetriesStayIdempotent() = runBlocking {
        val id = payment()
        val plan = plan()
        ledger.planning.saveRecurring(plan)
        assertEquals(id,ledger.planning.match(plan.id,plan.nextDate,id,zone))
        assertEquals(id,ledger.planning.match(plan.id,plan.nextDate,id,zone))
        assertEquals(id,ledger.planning.post(plan.id,plan.nextDate,zone))
        assertEquals(1,ledger.history(HistoryFilter()).first().size)
        assertEquals("2024-02-15",db.ledgerDao().recurringEntry(plan.id)?.nextDate)
        assertEquals(id,db.ledgerDao().recurringPayment(plan.id,plan.nextDate)?.transactionId)
    }

    @Test fun onePaymentCannotSettleTwoOccurrencesEvenConcurrently() = runBlocking {
        val id = payment()
        val first = plan(); val second = plan()
        ledger.planning.saveRecurring(first); ledger.planning.saveRecurring(second)
        val results = listOf(first,second).map { plan -> async(Dispatchers.IO) { runCatching { ledger.planning.match(plan.id,plan.nextDate,id,zone) }.isSuccess } }.awaitAll()
        assertEquals(1,results.count { it })
        assertEquals(1,ledger.history(HistoryFilter()).first().size)
        assertEquals(1,listOf(first,second).count { db.ledgerDao().recurringEntry(it.id)?.nextDate == "2024-02-15" })
    }
    @Test fun settledPaymentsKeepAccountingFieldsButAllowNotesAndCategories() = runBlocking {
        val imported = payment()
        val first = plan(); ledger.planning.saveRecurring(first)
        ledger.planning.match(first.id,first.nextDate,imported,zone)
        val second = plan(); ledger.planning.saveRecurring(second)
        val manual = ledger.planning.post(second.id,second.nextDate,zone,true)
        for(id in listOf(imported,manual)) {
            assertNotNull(ledger.detail(id,false).recurringPayment)
            assertTrue(runCatching { ledger.edit(id,"EXPENSE","FOOD","Note",true) }.isFailure)
            assertTrue(runCatching { ledger.edit(id,"UNKNOWN","FOOD","Note",false) }.isFailure)
            if(id == manual) {
                assertTrue(runCatching { ledger.edit(id,"EXPENSE","FOOD","Note",false,manualAmount = 49_999) }.isFailure)
            }
            ledger.edit(id,"EXPENSE","FOOD","Updated note",false)
            val saved = requireNotNull(db.ledgerDao().transaction(id))
            assertEquals("ACTIVE",saved.status)
            assertEquals(50_000L,saved.amount)
            assertEquals("EXPENSE",saved.effectiveType())
            assertEquals("Updated note",saved.descriptionOverride)
        }
        assertEquals(100_000L,AccountingTotals.fromTotals(ledger.totals(0,Long.MAX_VALUE).first()).expenses)
    }
    @Test fun paymentArrivingBeforeSaveBlocksImplicitNewBookingButAllowsExplicitSeparatePayment() = runBlocking {
        val plan = plan()
        ledger.planning.saveRecurring(plan)
        assertTrue(ledger.planning.candidates(plan,plan.nextDate,zone).first().isEmpty())
        payment()
        assertTrue(runCatching { ledger.planning.post(plan.id,plan.nextDate,zone) }.isFailure)
        assertEquals(plan.nextDate,db.ledgerDao().recurringEntry(plan.id)?.nextDate)
        assertEquals(1,ledger.history(HistoryFilter()).first().size)
        val separate = ledger.planning.post(plan.id,plan.nextDate,zone,recordSeparatePayment = true)
        assertEquals(separate,ledger.planning.post(plan.id,plan.nextDate,zone))
        assertEquals(2,ledger.history(HistoryFilter()).first().size)
    }
    @Test fun deletingPlanReleasesItsPaymentsWithoutDeletingHistoryOrOtherLinks() = runBlocking {
        val imported = payment()
        val first = plan(); ledger.planning.saveRecurring(first)
        ledger.planning.match(first.id,first.nextDate,imported,zone)
        val manual = ledger.planning.post(first.id,"2024-02-15",zone,true)
        val other = plan(); ledger.planning.saveRecurring(other)
        val otherPayment = ledger.planning.post(other.id,other.nextDate,zone,true)
        ledger.planning.removeRecurring(first.id)
        ledger.planning.removeRecurring(first.id)
        assertNull(db.ledgerDao().recurringEntry(first.id))
        for(id in listOf(imported,manual)) {
            assertNull(ledger.detail(id,false).recurringPayment)
            ledger.edit(id,"EXPENSE","FOOD","Released",true)
            assertEquals("IGNORED",db.ledgerDao().transaction(id)?.status)
        }
        assertNotNull(ledger.detail(otherPayment,false).recurringPayment)
        assertTrue(runCatching { ledger.edit(otherPayment,"EXPENSE","FOOD","Other",true) }.isFailure)
        assertEquals(3,ledger.history(HistoryFilter()).first().size)
    }

    @Test fun parserReplayCannotChangeSettledEffectiveTypeButRespectsExistingOverride() = runBlocking {
        for(overridden in listOf(false,true)) {
            val id = payment(type = "INCOME")
            val original = requireNotNull(db.ledgerDao().transaction(id)).copy(source = "TPBANK",typeOverride = if(overridden) "INCOME" else null)
            db.ledgerDao().updateTransaction(original)
            val plan = plan().copy(type = "INCOME"); ledger.planning.saveRecurring(plan)
            ledger.planning.match(plan.id,plan.nextDate,id,zone)
            val parser = object : com.hipeteam.autoledger.parser.TransactionParser {
                override val source = com.hipeteam.autoledger.source.TransactionSource.TPBANK
                override val version = 99
                override fun parse(notification: com.hipeteam.autoledger.notification.NotificationInput) = com.hipeteam.autoledger.parser.ParseResult.Success(
                    com.hipeteam.autoledger.transaction.model.Transaction(source = source,
                        accountType = com.hipeteam.autoledger.transaction.model.AccountType.valueOf(original.accountType),
                        accountIdentifier = original.accountIdentifier,transactionTime = Instant.ofEpochMilli(original.transactionTime),
                        direction = com.hipeteam.autoledger.transaction.model.Direction.CREDIT,amount = original.amount,
                        description = original.description,rawText = notification.rawText,parserVersion = version,
                        createdAt = Instant.ofEpochMilli(original.createdAt),recognizedType = com.hipeteam.autoledger.transaction.model.TransactionType.REFUND))
            }
            val repo = NotificationRepository(db,com.hipeteam.autoledger.parser.ParserRegistry(listOf(parser)))
            val rawId = requireNotNull(repo.capture(com.hipeteam.autoledger.notification.NotificationInput("test.bank",UUID.randomUUID().toString(),original.transactionTime,
                Instant.ofEpochMilli(original.transactionTime),parser.source,text = "Replay +50.000 VND")))
            db.ledgerDao().linkRaw(TransactionRawLink(rawId,id))
            repo.reprocess()
            val saved = requireNotNull(db.ledgerDao().transaction(id))
            assertEquals("INCOME",saved.effectiveType())
            assertEquals(if(overridden) "REFUND" else "INCOME",saved.parsedType)
            assertEquals(if(overridden) "PARSED" else "AMBIGUOUS",db.ledgerDao().raw(rawId)?.parseStatus)
            assertEquals(id,db.ledgerDao().recurringPayment(plan.id,plan.nextDate)?.transactionId)
            assertEquals("2024-02-15",db.ledgerDao().recurringEntry(plan.id)?.nextDate)
        }
    }

    @Test fun mismatchedOrUnconfirmedPaymentsNeverAdvancePlanOrWriteLink() = runBlocking {
        val plan = plan(); ledger.planning.saveRecurring(plan)
        val ids = listOf(payment(amount = 49_999),payment(type = "INCOME"),payment(booking = "PROVISIONAL"),payment(status = "IGNORED"),payment(time = start+5*86_400_000L))
        for(id in ids) assertTrue(runCatching { ledger.planning.match(plan.id,plan.nextDate,id,zone) }.isFailure)
        assertEquals(plan.nextDate,db.ledgerDao().recurringEntry(plan.id)?.nextDate)
        assertNull(db.ledgerDao().recurringPayment(plan.id,plan.nextDate))
    }

    @Test fun balanceUsesOnlyChosenAccountAndConfirmedMovementsWithCorrectBoundaries() = runBlocking {
        payment(time = start-1)
        payment(amount = 20_000,type = "INCOME",time = start)
        payment(amount = 50_000,time = start+1000)
        payment(amount = 999_999,booking = "PROVISIONAL",time = start+2000)
        payment(amount = 999_999,status = "IGNORED",time = start+2000)
        payment(amount = 999_999,time = start+10_000)
        ledger.createManual(UUID.randomUUID().toString(),ManualEntry("EXPENSE","DEBIT",999_999,"FOOD","Other account",start+2000,accountName = "Other"))
        ledger.saveCheckpoint("APP|test.bank",100_000,start)
        val checkpoint = requireNotNull(ledger.checkpoint("APP|test.bank").first())
        assertEquals(70_000L,ledger.accountBalance(checkpoint,start+10_000).first())
        val count = ledger.history(HistoryFilter()).first().size
        ledger.saveCheckpoint("APP|test.bank",65_000,start+10_000)
        assertEquals(count,ledger.history(HistoryFilter()).first().size)
        assertEquals(65_000L,ledger.checkpoint("APP|test.bank").first()?.balance)
    }

    @Test fun internalTransfersMoveAccountBalanceWithoutBecomingSpending() = runBlocking {
        val outgoing = payment()
        val incoming = payment(type = "INCOME")
        val old = requireNotNull(db.ledgerDao().transaction(incoming))
        db.ledgerDao().updateTransaction(old.copy(sourcePackage = "test.other",accountIdentifier = "test.other"))
        NotificationRepository(db).confirmManual(outgoing,incoming)
        assertTrue(ledger.totals(0,Long.MAX_VALUE).first().isEmpty())
        assertEquals(50_000L,ledger.accountBalance(AccountCheckpoint("APP|test.bank",100_000,start),start+10_000).first())
        assertEquals(150_000L,ledger.accountBalance(AccountCheckpoint("APP|test.other",100_000,start),start+10_000).first())
        val scheduled = plan()
        ledger.planning.saveRecurring(scheduled)
        assertTrue(runCatching { ledger.planning.match(scheduled.id,date.toString(),outgoing,zone) }.isFailure)
    }
}
