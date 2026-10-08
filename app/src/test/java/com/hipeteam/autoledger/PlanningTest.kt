package com.hipeteam.autoledger

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = android.app.Application::class)
class PlanningTest {
    private fun plan(date: String = "2024-01-31") = RecurringEntryEntity(UUID.randomUUID().toString(),"Rent","EXPENSE",42000,"","",date,"MONTH",31,1)
    @Test fun recurrencePreservesAnchorAcrossShortMonthsAndLeapYears() {
        val original = plan()
        assertEquals("2024-02-29",RecurringDates.next(original).toString())
        assertEquals("2024-03-31",RecurringDates.next(original.copy(nextDate = "2024-02-29")).toString())
        assertEquals("2025-02-28",RecurringDates.next(original.copy(nextDate = "2024-02-29",period = "YEAR",anchorMonth = 2,anchorDay = 29)).toString())
    }
    @Test fun confirmingSameOccurrenceIsIdempotentAndSkippingDoesNotBookMoney() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),AutoLedgerDatabase::class.java).build()
        try {
            val ledger = LedgerRepository(db)
            val planning = ledger.planning
            val value = plan()
            planning.saveRecurring(value)
            planning.saveBudget(BudgetEntity("",100000))
            val first = planning.post(value.id,value.nextDate,ZoneId.of("Asia/Ho_Chi_Minh"))
            assertEquals(first,planning.post(value.id,value.nextDate,ZoneId.of("Asia/Ho_Chi_Minh")))
            assertEquals(42000L,planning.budgetProgress(YearMonth.of(2024,1),ZoneId.of("Asia/Ho_Chi_Minh")).first().single().spent)
            assertEquals("2024-02-29",planning.recurring.first().single().nextDate)
            planning.skip(value.id,"2024-02-29")
            planning.skip(value.id,"2024-02-29")
            assertEquals("2024-03-31",planning.recurring.first().single().nextDate)
            assertEquals(1,ledger.history(HistoryFilter()).first().size)
        } finally { db.close() }
    }
}
