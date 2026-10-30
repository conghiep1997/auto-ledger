package com.hipeteam.autoledger

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.HistoryFilter
import com.hipeteam.autoledger.data.repository.LedgerRepository
import com.hipeteam.autoledger.data.repository.ManualEntry
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import com.hipeteam.autoledger.ui.ledger.MonthlyReport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MomAndFilterTest {

    private lateinit var db: AutoLedgerDatabase
    private lateinit var repo: LedgerRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AutoLedgerDatabase::class.java).allowMainThreadQueries().build()
        repo = LedgerRepository(db, File(context.cacheDir, "test-snapshots"))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAmountFilteringInHistory() = runBlocking {
        // Insert 3 transactions with different amounts
        repo.createManual(
            UUID.randomUUID().toString(),
            ManualEntry(type = "EXPENSE", direction = "DEBIT", amount = 50_000L, category = null, description = "Coffee")
        )
        repo.createManual(
            UUID.randomUUID().toString(),
            ManualEntry(type = "EXPENSE", direction = "DEBIT", amount = 250_000L, category = null, description = "Lunch")
        )
        repo.createManual(
            UUID.randomUUID().toString(),
            ManualEntry(type = "EXPENSE", direction = "DEBIT", amount = 1_500_000L, category = null, description = "Groceries")
        )

        // 1. Filter: no amount limits -> should return all 3
        val all = repo.history(HistoryFilter()).first()
        assertEquals(3, all.size)

        // 2. Filter: minAmount = 100_000 -> should return 250k and 1.5M
        val min100k = repo.history(HistoryFilter(minAmount = 100_000L)).first()
        assertEquals(2, min100k.size)
        assertTrue(min100k.all { it.amount >= 100_000L })

        // 3. Filter: maxAmount = 300_000 -> should return 50k and 250k
        val max300k = repo.history(HistoryFilter(maxAmount = 300_000L)).first()
        assertEquals(2, max300k.size)
        assertTrue(max300k.all { it.amount <= 300_000L })

        // 4. Filter: minAmount = 100_000 and maxAmount = 500_000 -> should return only 250k
        val range100kTo500k = repo.history(HistoryFilter(minAmount = 100_000L, maxAmount = 500_000L)).first()
        assertEquals(1, range100kTo500k.size)
        assertEquals(250_000L, range100kTo500k.first().amount)
    }

    @Test
    fun testMonthlyReportMomComparison() {
        val currentTotals = AccountingTotals(income = 15_000_000L, expenses = 6_000_000L, refunds = 0L)
        val previousTotals = AccountingTotals(income = 12_000_000L, expenses = 5_000_000L, refunds = 0L)

        val report = MonthlyReport(
            totals = currentTotals,
            previousTotals = previousTotals
        )

        assertNotNull(report.totals)
        assertNotNull(report.previousTotals)

        val currentExpense = report.totals!!.expenses
        val prevExpense = report.previousTotals!!.expenses
        val diff = currentExpense - prevExpense

        assertEquals(1_000_000L, diff)
        val pct = (diff.toDouble() / prevExpense * 100).toInt()
        assertEquals(20, pct) // 20% increase
    }
}
