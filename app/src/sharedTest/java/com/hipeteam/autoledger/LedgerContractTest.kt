package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.ui.ledger.LedgerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.time.*

abstract class LedgerContractTest {
    protected abstract fun context(): Context
    protected open fun performanceReportFile() = java.io.File(context().cacheDir,"performance/device-reads.json")
    protected open fun performanceEnvironment() = "Android API ${android.os.Build.VERSION.SDK_INT}, in-memory Room, synthetic data"
    private lateinit var db: AutoLedgerDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var ingest: NotificationRepository
    private val now = Instant.parse("2026-10-02T07:00:00Z")
    private fun notification() = NotificationInput("test.bank","sample",1,now,TransactionSource.TPBANK,text = """
        (TPBank): 02/10/26;14:31
        TK: xxxx****
        PS:+500.000VND
        SD: 7.360.370VND
        SD KHA DUNG: 7.360.370VND
        ND: coffee chuyen tien
        SO GD: SAMPLETEST001
    """.trimIndent())
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        ledger = LedgerRepository(db); ingest = NotificationRepository(db)
        db.ledgerDao().seedCategories(DefaultCategories.values)
    }
    @After fun close() { db.close() }
    @Test fun namedManualSourcesAreGroupedAndFilteredWithoutInventingBalances() = runBlocking {
        val first = ledger.createManual(java.util.UUID.randomUUID().toString(),ManualEntry("EXPENSE","DEBIT",25000,null,"Lunch",now.toEpochMilli(),accountName = "Cash"))
        ledger.createManual(java.util.UUID.randomUUID().toString(),ManualEntry("INCOME","CREDIT",50000,null,"Gift",now.toEpochMilli(),accountName = "Wallet"))
        assertEquals(setOf("Cash","Wallet"),ledger.accounts.first().map { it.accountIdentifier }.toSet())
        assertEquals(listOf(first),ledger.history(HistoryFilter(account = "UNKNOWN|Cash")).first().map { it.id })
        assertTrue(ledger.history(HistoryFilter(account = "UNKNOWN|Cash",type = "INCOME")).first().isEmpty())
        assertNull(ledger.detail(first).transaction.balance)
    }
    @Test fun standaloneEntriesRetrySafelyRemainDistinctAndSurviveRawCleanup() = runBlocking {
        val draft = java.util.UUID.randomUUID().toString()
        val entry = ManualEntry("EXPENSE","DEBIT",25000,"FOOD","Cash lunch",now.toEpochMilli())
        val id = ledger.createManual(draft,entry)
        assertEquals(id,ledger.createManual(draft,entry))
        val second = ledger.createManual(java.util.UUID.randomUUID().toString(),entry)
        assertNotEquals(id,second)
        assertTrue(ledger.detail(id).raw.isEmpty())
        assertEquals("MANUAL",ledger.detail(id).transaction.entryOrigin)
        db.ledgerDao().clearRaw()
        assertEquals(50000L,ledger.totals(Long.MIN_VALUE,Long.MAX_VALUE).first().single().total)
        ledger.edit(id,"INCOME","SALARY","Corrected",false,30000,manualDirection = "CREDIT")
        assertEquals(30000L,ledger.detail(id).transaction.amount)
        assertEquals("CREDIT",ledger.detail(id).transaction.direction)
    }
    private suspend fun transaction(amount: Long = 100L,direction: Direction = Direction.DEBIT,time: Instant = now,
        description: String = "sample",category: String? = "FOOD",type: String? = null,status: String = "ACTIVE"): Long {
        val t = Transaction(source = TransactionSource.TPBANK,accountType = AccountType.BANK_ACCOUNT,
            accountIdentifier = "masked",transactionTime = time,direction = direction,amount = amount,
            description = description,category = category,rawText = "RAW_PRIVATE",parserVersion = 1,createdAt = now)
        return db.ledgerDao().insertTransaction(TransactionEntity.from(t,java.util.UUID.randomUUID().toString()).copy(typeOverride = type,status = status))
    }
    @Test fun transferChoicesExcludeWrongAmountCurrencyIgnoredAndLinkedRows() = runBlocking {
        val first = transaction(amount = 200)
        val matching = transaction(amount = 200,direction = Direction.CREDIT)
        transaction(amount = 201,direction = Direction.CREDIT)
        transaction(amount = 200,direction = Direction.CREDIT,status = "IGNORED")
        val otherCurrency = transaction(amount = 200,direction = Direction.CREDIT)
        val dao = db.ledgerDao()
        dao.updateTransaction(requireNotNull(dao.transaction(otherCurrency)).copy(currency = "USD"))
        assertEquals(listOf(first),ledger.transferChoices(0,0).first().map { it.id })
        assertEquals(listOf(matching),ledger.transferChoices(first,0).first().map { it.id })
        ingest.confirmManual(first,matching)
        assertTrue(ledger.transferChoices(0,0).first().isEmpty())
        assertTrue(ledger.transferChoices(first,0).first().isEmpty())
    }

    @Test fun transferChoicesShowEditedDescriptionAndSupportExplicitEmptyDescription() = runBlocking {
        val outgoing = transaction(description = "Original")
        val dao = db.ledgerDao()
        val original = requireNotNull(dao.transaction(outgoing))
        dao.updateTransaction(original.copy(descriptionOverride = "Edited"))
        assertEquals("Edited",ledger.transferChoices(0,0).first().single().description)
        dao.updateTransaction(original.copy(descriptionOverride = ""))
        assertEquals("",ledger.transferChoices(0,0).first().single().description)
    }

    @Test fun transferChoicesRejectOutgoingSelectionThatIsNoLongerEligible() = runBlocking {
        val outgoing = transaction(amount = 200)
        val incoming = transaction(amount = 200,direction = Direction.CREDIT)
        assertEquals(listOf(incoming),ledger.transferChoices(outgoing,0).first().map { it.id })
        assertTrue(ledger.transferChoices(incoming,0).first().isEmpty())
        val dao = db.ledgerDao()
        val original = requireNotNull(dao.transaction(outgoing))
        dao.updateTransaction(original.copy(status = "IGNORED"))
        assertTrue(ledger.transferChoices(outgoing,0).first().isEmpty())
        dao.updateTransaction(original)
        ingest.confirmManual(outgoing,incoming)
        transaction(amount = 200,direction = Direction.CREDIT)
        assertTrue(ledger.transferChoices(outgoing,0).first().isEmpty())
    }

    @Test fun transferChoicesPageBeyondTheFirstThirtyWithoutDroppingRows() = runBlocking {
        val ids = (1..32).map { transaction(time = now.plusSeconds(it.toLong())) }
        val first = ledger.transferChoices(0,0).first().map { it.id }
        val next = ledger.transferChoices(0,1).first().map { it.id }
        assertEquals(30,first.size)
        assertEquals(2,next.size)
        assertEquals(ids.reversed(),first + next)
    }

    @Test fun parsedTransactionsAreCategorizedAutomaticallyWithUserRulesTakingPriority() = runBlocking {
        val input = notification().copy(text = notification().text!!.replace("PS:+","PS:-").replace("coffee chuyen tien","cafe"))
        ingest.ingest(input)
        assertEquals("FOOD",ingest.transactions.first().single().category)
        ledger.saveRule(CategoryRuleEntity(categoryId = "ENTERTAINMENT",pattern = "cafe"))
        ingest.reprocess()
        assertEquals("ENTERTAINMENT",ingest.transactions.first().single().category)
    }

    @Test fun automaticHistoryClassificationPreservesOverridesAndHiddenCategories() = runBlocking {
        val automatic = transaction(description = "WinMart",category = null)
        val manual = transaction(description = "WinMart",category = null)
        ledger.edit(manual,"EXPENSE","FAMILY","Family purchase",false)
        ledger.applyRules()
        assertEquals("GROCERIES",ledger.detail(automatic).transaction.category)
        assertEquals("FAMILY",ledger.detail(manual).transaction.categoryOverride)
        ledger.enableCategory("GROCERIES",false)
        val fresh = transaction(description = "WinMart",category = null)
        ledger.applyRules()
        assertEquals("GROCERIES",ledger.detail(automatic).transaction.category)
        assertNull(ledger.detail(fresh).transaction.category)
    }

    @Test fun rememberedCategoryCreatesOneScopedRuleAndExplicitRulesRemainIntact() = runBlocking {
        val first = transaction(description = "Regular merchant",category = "FOOD")
        ledger.edit(first,"EXPENSE","SHOPPING","My note",false,rememberCategory = true)
        val learned = ledger.rules.first().single()
        assertEquals("EQUALS",learned.operator)
        assertEquals("TPBANK",learned.source)
        assertEquals("Regular merchant",learned.pattern)
        val next = transaction(description = "Regular merchant",category = null)
        ledger.applyRules()
        assertEquals("SHOPPING",ledger.detail(next).transaction.category)
        ledger.edit(first,"EXPENSE","HEALTH","My note",false,rememberCategory = true)
        assertEquals(1,ledger.rules.first().size)
        assertEquals("SHOPPING",ledger.rules.first().single().categoryId)
        ledger.saveRule(CategoryRuleEntity(categoryId = "BILLS",pattern = "Regular merchant",priority = 10))
        ledger.applyRules()
        assertEquals("BILLS",ledger.detail(next).transaction.category)
        assertEquals("HEALTH",ledger.detail(first).transaction.categoryOverride)
    }

    @Test fun reprocessingFiltersAndProgressAreBounded() = runBlocking {
        ingest.ingest(notification())
        val attempts = ingest.raw.first().single().attempts
        var done = -1; var total = -1
        ingest.reprocess(ReprocessFilter(source = "VIB")) { a,b -> done = a; total = b }
        assertEquals(0,done); assertEquals(0,total)
        ingest.reprocess(ReprocessFilter(source = "TPBANK",status = "PARSED",olderThanVersion = 1))
        assertEquals(attempts,ingest.raw.first().single().attempts)
        ingest.reprocess(ReprocessFilter(source = "TPBANK",status = "PARSED",olderThanVersion = 2)) { a,b -> done = a; total = b }
        assertEquals(1,done); assertEquals(1,total)
        assertEquals(attempts+1,ingest.raw.first().single().attempts)
    }
    @Test fun editsAndIgnoredStatusSurviveParserReplay() = runBlocking {
        ingest.ingest(notification())
        val id = ingest.transactions.first().single().id
        ledger.edit(id,"REFUND","FOOD","My edit",true)
        ingest.reprocess()
        val edited = ledger.detail(id).transaction
        assertEquals("REFUND",edited.typeOverride)
        assertEquals("FOOD",edited.categoryOverride)
        assertEquals("My edit",edited.descriptionOverride)
        assertEquals("IGNORED",edited.status)
        ledger.resetOverrides(id)
        assertEquals("INCOME",ledger.detail(id).transaction.effectiveType())
    }
    @Test fun invalidDirectionAndCategoryEditsAreRejected() = runBlocking {
        val id = transaction()
        assertTrue(runCatching { ledger.edit(id,"INCOME",null,"bad",false) }.isFailure)
        assertTrue(runCatching { ledger.edit(id,"EXPENSE","missing","bad",false) }.isFailure)
        assertNull(ledger.detail(id).transaction.typeOverride)
    }
    @Test fun ruleChangesAreExplicitAndManualCategoryWins() = runBlocking {
        val id = transaction(description = "Cà phê coffee")
        val ruleId = ledger.saveRule(CategoryRuleEntity(categoryId = "SHOPPING",pattern = "COFFEE",priority = 4))
        assertEquals("FOOD",ledger.detail(id).transaction.category)
        ledger.applyRules()
        assertEquals("SHOPPING",ledger.detail(id).transaction.category)
        ledger.edit(id,"EXPENSE","HEALTH","Edited",false)
        ledger.applyRules()
        assertEquals("HEALTH",ledger.detail(id).transaction.categoryOverride)
        ledger.deleteRule(ruleId); ledger.applyRules()
        assertEquals("FOOD",ledger.detail(id).transaction.category)
        assertEquals("HEALTH",ledger.detail(id).transaction.categoryOverride)
    }
    @Test fun ingestionAppliesRulesForNewTransactions() = runBlocking {
        ledger.saveRule(CategoryRuleEntity(categoryId = "FOOD",pattern = "coffee",source = "TPBANK"))
        ingest.ingest(notification())
        assertEquals("FOOD",ingest.transactions.first().single().category)
    }
    @Test fun hiddenCategoriesPreserveReferencesAndRulesAcrossReplayAndRuleApplication() = runBlocking {
        val id = transaction()
        ledger.edit(id,"EXPENSE","FOOD","sample",false)
        val ruleId = ledger.saveRule(CategoryRuleEntity(categoryId = "FOOD",pattern = "coffee"))
        ingest.ingest(notification())
        val parsedId = ingest.transactions.first().single { it.transactionId == "SAMPLETEST001" }.id
        val before = ledger.history(HistoryFilter()).first()
        val breakdown = ledger.monthlyBreakdown(Long.MIN_VALUE,Long.MAX_VALUE).first()
        ledger.enableCategory("FOOD",false)
        val t = ledger.detail(id).transaction
        assertEquals("FOOD",t.category); assertEquals("FOOD",t.categoryOverride)
        assertEquals(ruleId,ledger.rules.first().single().id)
        assertTrue(db.ledgerDao().enabledRules().isEmpty())
        assertEquals(before,ledger.history(HistoryFilter()).first())
        assertEquals(breakdown,ledger.monthlyBreakdown(Long.MIN_VALUE,Long.MAX_VALUE).first())
        ingest.reprocess()
        ledger.applyRules()
        assertEquals("FOOD",ledger.detail(id).transaction.category)
        assertEquals("FOOD",ledger.detail(id).transaction.categoryOverride)
        assertEquals("FOOD",ledger.detail(parsedId).transaction.category)
        val csv = ByteArrayOutputStream()
        ledger.export(csv,Long.MIN_VALUE,Long.MAX_VALUE,ZoneId.of("UTC"))
        assertTrue(csv.toString("UTF-8").contains("FOOD"))
    }
    @Test fun hiddenCategoriesAreNotAssignedToNewTransactionsAndResumeWhenEnabled() = runBlocking {
        ledger.saveRule(CategoryRuleEntity(categoryId = "FOOD",pattern = "coffee"))
        val pausedRuleId = ledger.saveRule(CategoryRuleEntity(categoryId = "FOOD",pattern = "other",enabled = false))
        ledger.enableCategory("FOOD",false)
        ingest.ingest(notification())
        val id = ingest.transactions.first().single().id
        assertNull(ledger.detail(id).transaction.category)
        assertEquals(2,ledger.rules.first().size)
        ledger.enableCategory("FOOD",true)
        assertEquals(1,db.ledgerDao().enabledRules().size)
        assertFalse(ledger.rules.first().single { it.id == pausedRuleId }.enabled)
        ingest.reprocess()
        assertEquals("FOOD",ledger.detail(id).transaction.category)
    }
    @Test fun hiddenSelectionCanBeKeptWhileEditingButCannotBeAssignedElsewhere() = runBlocking {
        val derivedId = transaction()
        val overrideId = transaction(category = "SHOPPING")
        ledger.edit(overrideId,"EXPENSE","FOOD","before",false)
        val otherId = transaction(category = "SHOPPING")
        ledger.enableCategory("FOOD",false)
        ledger.edit(derivedId,"EXPENSE","FOOD","updated note",false)
        ledger.edit(overrideId,"EXPENSE","FOOD","updated override",false)
        assertEquals("FOOD",ledger.detail(derivedId).transaction.categoryOverride)
        assertEquals("updated note",ledger.detail(derivedId).transaction.descriptionOverride)
        assertEquals("FOOD",ledger.detail(overrideId).transaction.categoryOverride)
        assertTrue(runCatching { ledger.edit(otherId,"EXPENSE","FOOD","invalid",false) }.isFailure)
        ledger.edit(derivedId,"EXPENSE","SHOPPING","changed category",false)
        assertTrue(runCatching { ledger.edit(derivedId,"EXPENSE","FOOD","cannot reassign",false) }.isFailure)
    }
    @Test fun customCategoriesCanBeRenamedButDefaultsCannot() = runBlocking {
        ledger.saveCategory(null,"Custom")
        val custom = ledger.categories.first().single { it.name == "Custom" }
        ledger.saveCategory(custom.id,"Renamed")
        assertEquals("Renamed",db.ledgerDao().category(custom.id)?.name)
        assertTrue(runCatching { ledger.saveCategory("FOOD","Oops") }.isFailure)
    }
    @Test fun excludedAmountsDoNotOverflowAccountingAndUncategorizedIsFilterable() = runBlocking {
        transaction(Long.MAX_VALUE,type = "TRANSFER")
        transaction(Long.MAX_VALUE,type = "TRANSFER")
        transaction(7L,category = null)
        assertEquals(7L,AccountingTotals.fromTotals(ledger.totals(Long.MIN_VALUE,Long.MAX_VALUE).first()).expenses)
        assertEquals(1,ledger.history(HistoryFilter(category = "__UNCATEGORIZED__")).first().size)
    }
    @Test fun monthlyBoundsRefundsAndIgnoredTransfersAreCorrect() = runBlocking {
        val (start,end) = LedgerViewModel.bounds(YearMonth.of(2026,10),ZoneId.of("Asia/Ho_Chi_Minh"))
        transaction(999L,time = Instant.ofEpochMilli(start-1))
        transaction(100L,time = Instant.ofEpochMilli(start))
        transaction(999L,time = Instant.ofEpochMilli(end))
        transaction(20L,direction = Direction.CREDIT,type = "REFUND")
        transaction(999L,type = "TRANSFER")
        transaction(999L,status = "IGNORED")
        val totals = AccountingTotals.fromTotals(ledger.totals(start,end).first())
        assertEquals(100L,totals.expenses); assertEquals(20L,totals.refunds); assertEquals(-80L,totals.net)
        assertEquals(2,ledger.categoryTotals(start,end).first().size)
    }
    @Test fun manualTransferLinksPreserveLegsAndUndo() = runBlocking {
        val debit = transaction(100L); val credit = transaction(100L,Direction.CREDIT)
        ingest.confirmManual(debit,credit)
        assertTrue(ingest.transactions.first().all { it.type == "TRANSFER" })
        assertTrue(runCatching { ledger.edit(debit,"EXPENSE",null,"bad",false) }.isFailure)
        assertTrue(runCatching { ingest.confirmManual(debit,debit) }.isFailure)
        ingest.unlink(debit)
        assertEquals(setOf("INCOME","EXPENSE"),ingest.transactions.first().map { it.type }.toSet())
    }
    @Test fun largeHistoryReadsStayBounded() = runBlocking {
        db.withTransaction { repeat(10000) { transaction(100L,description = "Scale sample $it") } }
        val firstStart = System.nanoTime()
        val page = ledger.history(HistoryFilter()).first()
        val historyMs = (System.nanoTime()-firstStart)/1000000.0
        val totalsStart = System.nanoTime()
        val totals = AccountingTotals.fromTotals(ledger.totals(Long.MIN_VALUE,Long.MAX_VALUE).first())
        val totalsMs = (System.nanoTime()-totalsStart)/1000000.0
        val deepStart = System.nanoTime()
        val deepPage = ledger.history(HistoryFilter(page = 190)).first()
        val deepMs = (System.nanoTime()-deepStart)/1000000.0
        assertEquals(50,page.size); assertEquals(1000000L,totals.expenses)
        assertEquals(50,deepPage.size)
        assertTrue(page.map { it.id }.intersect(deepPage.map { it.id }.toSet()).isEmpty())
        assertEquals(500,db.ledgerDao().exportBatch(0,Long.MAX_VALUE,Long.MIN_VALUE,Long.MAX_VALUE).size)
        val file = performanceReportFile()
        file.parentFile?.mkdirs()
        file.writeText("""{"environment":"${performanceEnvironment()}","records":10000,"history_limit":50,"history_ms":$historyMs,"deep_page":190,"deep_history_ms":$deepMs,"aggregate_ms":$totalsMs,"export_batch_limit":500}""")
    }
    @Test fun historyHasStablePagesAndFilters() = runBlocking {
        repeat(55) { transaction(description = "coffee $it") }
        assertEquals(50,ledger.history(HistoryFilter()).first().size)
        assertEquals(5,ledger.history(HistoryFilter(page = 1)).first().size)
        assertEquals(1,ledger.history(HistoryFilter(search = "coffee 54",source = "TPBANK",type = "EXPENSE",category = "FOOD")).first().size)
        assertTrue(ledger.history(HistoryFilter(source = "VIB")).first().isEmpty())
    }
    @Test fun csvUsesEffectiveValuesAndExcludesRawIdentifiers() = runBlocking {
        val id = transaction(description = "original")
        ledger.edit(id,"EXPENSE","FOOD","=SUM(1,2)\n\"quoted\"",false)
        val out = ByteArrayOutputStream()
        ledger.export(out,Long.MIN_VALUE,Long.MAX_VALUE,ZoneId.of("UTC"))
        val csv = out.toString("UTF-8")
        assertTrue(csv.startsWith("\uFEFF")); assertTrue(csv.contains("'=SUM(1,2)"))
        assertTrue(csv.contains("\"\"quoted\"\""))
        assertFalse(csv.contains("RAW_PRIVATE")); assertFalse(csv.contains("masked")); assertFalse(csv.contains("original"))
    }
    @Test fun refreshingCatalogAddsMissingDefaultsWithoutResettingExistingData() = runBlocking {
        val dao = db.ledgerDao()
        dao.saveCategory(com.hipeteam.autoledger.data.db.CategoryEntity("FOOD","Saved food",isDefault = true,enabled = false))
        dao.saveCategory(com.hipeteam.autoledger.data.db.CategoryEntity("custom-test","My category"))
        db.openHelper.writableDatabase.execSQL("DELETE FROM categories WHERE id = 'EDUCATION'")
        dao.seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
        assertEquals(false,dao.category("FOOD")?.enabled)
        assertEquals("Saved food",dao.category("FOOD")?.name)
        assertEquals("My category",dao.category("custom-test")?.name)
        assertEquals(true,dao.category("EDUCATION")?.enabled)
        dao.seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
        assertEquals(com.hipeteam.autoledger.data.db.DefaultCategories.values.size + 1,dao.observeCategories().first().size)
    }

    @Test fun applyingUnchangedRulesDoesNotRewriteTransactionTimestamps() = runBlocking {
        val id = transaction(description = "coffee")
        ledger.saveRule(CategoryRuleEntity(categoryId = "SHOPPING",pattern = "coffee"))
        ledger.applyRules()
        val first = ledger.detail(id).transaction
        // Use a sentinel timestamp to detect a redundant write without timing assumptions.
        db.ledgerDao().updateTransaction(first.copy(updatedAt = 123L))
        ledger.applyRules()
        assertEquals("SHOPPING",ledger.detail(id).transaction.category)
        assertEquals(123L,ledger.detail(id).transaction.updatedAt)
    }

    @Test fun cleanupBatchesPreserveTransactionsAndRefreshOnlyTheirRemainingEvidence() = runBlocking {
        ingest.ingest(notification())
        val dao = db.ledgerDao()
        val original = ingest.raw.first().single()
        val linked = requireNotNull(dao.linkedTransaction(original.id))
        db.withTransaction {
            repeat(105) { index ->
                val rawId = dao.insertRaw(original.copy(id = 0,deliveryIdentity = "cleanup-$index",
                    rawText = "old-$index",receivedAt = now.minusSeconds(1).toEpochMilli()))
                dao.linkRaw(TransactionRawLink(rawId,linked.id))
            }
            val keepId = dao.insertRaw(original.copy(id = 0,deliveryIdentity = "keep-evidence",
                rawText = "remaining evidence",receivedAt = now.plusSeconds(2).toEpochMilli()))
            dao.linkRaw(TransactionRawLink(keepId,linked.id))
        }
        val unrelated = transaction(description = "unrelated")
        ingest.cleanupRaw(now.plusSeconds(1).toEpochMilli())
        assertEquals(1,ingest.raw.first().size)
        assertEquals("remaining evidence",ledger.detail(linked.id).transaction.rawText)
        assertEquals(linked.amount,ledger.detail(linked.id).transaction.amount)
        assertEquals("RAW_PRIVATE",ledger.detail(unrelated).transaction.rawText)
        ingest.cleanupRaw(now.plusSeconds(3).toEpochMilli())
        assertTrue(ingest.raw.first().isEmpty())
        assertEquals("",ledger.detail(linked.id).transaction.rawText)
        assertEquals(linked.amount,ledger.detail(linked.id).transaction.amount)
    }
    @Test fun csvSnapshotReleasesDatabaseBeforeProviderWritesAndPreservesEarlierValues() = runBlocking {
        var last = 0L
        db.withTransaction { repeat(501) { last = transaction(100L,description = "Before snapshot") } }
        var changed = false
        val output = object : ByteArrayOutputStream() {
            override fun write(bytes: ByteArray,offset: Int,length: Int) {
                if(!changed) {
                    changed = true
                    runBlocking {
                        val old = requireNotNull(db.ledgerDao().transaction(last))
                        db.ledgerDao().updateTransaction(old.copy(amount = 777L,description = "After snapshot"))
                    }
                }
                super.write(bytes,offset,length)
            }
        }
        ledger.export(output,Long.MIN_VALUE,Long.MAX_VALUE,ZoneId.of("UTC"))
        assertTrue(changed)
        assertFalse(output.toString("UTF-8").contains("After snapshot"))
        assertEquals(777L,db.ledgerDao().transaction(last)?.amount)
    }
    @Test fun retentionDeletesRawAndKeepsHistory() = runBlocking {
        ingest.ingest(notification())
        ingest.cleanupRaw(now.plusSeconds(1).toEpochMilli())
        assertTrue(ingest.raw.first().isEmpty())
        val id = ingest.transactions.first().single().id
        assertEquals("",ledger.detail(id).transaction.rawText)
        assertEquals(500000L,ledger.detail(id).transaction.amount)
    }
    @Test fun deleteAllReseedsDefaultsAndRejectsStaleCapture() = runBlocking {
        val epoch = ingest.captureEpoch
        ingest.ingest(notification())
        ledger.saveCategory(null,"Custom")
        ingest.clearAll()
        ingest.ingest(notification(),epoch)
        assertTrue(ingest.raw.first().isEmpty()); assertTrue(ingest.transactions.first().isEmpty())
        assertEquals(DefaultCategories.values.size,ledger.categories.first().size)
    }
}
