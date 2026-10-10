package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.data.db.RecurringEntryEntity
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.util.UUID

class FinancialTrustValuesTest {
    @Test fun signedBalancesAcceptZeroAndGroupingButRejectDecimalsAndOverflow() {
        assertEquals(0L,BalanceInput.parse("0"))
        assertEquals(-1200000L,BalanceInput.parse("-1.200.000"))
        assertEquals(1200000L,BalanceInput.parse("1,200,000"))
        assertEquals(Long.MIN_VALUE,BalanceInput.parse(Long.MIN_VALUE.toString()))
        for(text in listOf("", "1.5", "1,00", "1,000.000", "--1", "9223372036854775808")) assertNull(BalanceInput.parse(text))
    }
    @Test fun remindersRespectEnabledPlansDateBoundaryAndIntegerBudgetThreshold() {
        val today = LocalDate.of(2026,10,10)
        val plan = RecurringEntryEntity(UUID.randomUUID().toString(),"Rent","EXPENSE",1000,"","",today.plusDays(3).toString(),"MONTH",13,10)
        assertTrue(PlanningReminderPolicy.shouldNotify(listOf(plan),emptyList(),today))
        assertFalse(PlanningReminderPolicy.shouldNotify(listOf(plan.copy(nextDate = today.plusDays(4).toString())),emptyList(),today))
        assertFalse(PlanningReminderPolicy.shouldNotify(listOf(plan.copy(enabled = false)),emptyList(),today))
        assertFalse(PlanningReminderPolicy.shouldNotify(emptyList(),listOf(BudgetProgress("",100,79)),today))
        assertTrue(PlanningReminderPolicy.shouldNotify(emptyList(),listOf(BudgetProgress("",100,80)),today))
        assertFalse(PlanningReminderPolicy.shouldNotify(emptyList(),listOf(BudgetProgress("",1,0)),today))
        val threshold = Long.MAX_VALUE-Long.MAX_VALUE/5
        assertFalse(PlanningReminderPolicy.shouldNotify(emptyList(),listOf(BudgetProgress("",Long.MAX_VALUE,threshold-1)),today))
        assertTrue(PlanningReminderPolicy.shouldNotify(emptyList(),listOf(BudgetProgress("",Long.MAX_VALUE,threshold)),today))
    }
}
