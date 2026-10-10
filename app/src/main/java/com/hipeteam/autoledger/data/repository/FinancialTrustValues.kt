package com.hipeteam.autoledger.data.repository

import com.hipeteam.autoledger.data.db.RecurringEntryEntity
import java.time.LocalDate

object BalanceInput {
    private val integer = Regex("-?(?:[0-9]+|[1-9][0-9]{0,2}(?:,[0-9]{3})+|[1-9][0-9]{0,2}(?:\\.[0-9]{3})+)")
    fun parse(text: String): Long? = text.trim().takeIf { integer.matches(it) }
        ?.replace(",","")?.replace(".","")?.toLongOrNull()
}

object PlanningReminderPolicy {
    fun shouldNotify(plans: List<RecurringEntryEntity>,budgets: List<BudgetProgress>,today: LocalDate): Boolean =
        plans.any { it.enabled && LocalDate.parse(it.nextDate) <= today.plusDays(3) } ||
            budgets.any { it.spent >= it.limit - it.limit/5 }
}
