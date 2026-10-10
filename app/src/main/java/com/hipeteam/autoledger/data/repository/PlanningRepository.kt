package com.hipeteam.autoledger.data.repository

import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.*
import kotlinx.coroutines.flow.combine
import java.time.*
import java.util.UUID

data class BudgetProgress(val categoryId: String,val limit: Long,val spent: Long) {
    val remaining: Long get() = Math.subtractExact(limit,spent)
    val fraction: Float get() = (spent.toDouble()/limit.toDouble()).coerceIn(0.0,1.0).toFloat()
}

object RecurringDates {
    fun next(value: RecurringEntryEntity): LocalDate {
        val date = LocalDate.parse(value.nextDate)
        return when(value.period) {
            "WEEK" -> date.plusWeeks(1)
            "MONTH" -> date.plusMonths(1).withDayOfMonth(minOf(value.anchorDay,date.plusMonths(1).lengthOfMonth()))
            "YEAR" -> LocalDate.of(date.year+1,value.anchorMonth,1).let { it.withDayOfMonth(minOf(value.anchorDay,it.lengthOfMonth())) }
            else -> throw IllegalArgumentException("Invalid recurrence")
        }
    }
    fun validate(value: RecurringEntryEntity) {
        UUID.fromString(value.id)
        require(value.name.isNotBlank() && value.name.length <= 120 && value.amount > 0)
        require(value.type in listOf("INCOME","EXPENSE") && value.period in listOf("WEEK","MONTH","YEAR"))
        require(value.accountName.length <= 80 && value.categoryId.length <= 200)
        require(LocalDate.parse(value.nextDate).year in 1970..9998)
        require(value.anchorDay in 1..31 && value.anchorMonth in 1..12)
    }
}

class PlanningRepository(private val db: AutoLedgerDatabase,private val ledger: LedgerRepository = LedgerRepository(db)) {
    private val dao = db.ledgerDao()
    val budgets = dao.budgets()
    val recurring = dao.recurringEntries()
    fun budgetProgress(month: YearMonth,zone: ZoneId) = combine(budgets,ledger.categoryTotals(
        month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli())) { limits,totals ->
        limits.map { budget ->
            var expenses = 0L; var refunds = 0L
            totals.filter { budget.categoryId.isEmpty() || it.category == budget.categoryId }.forEach {
                if(it.type == "EXPENSE") expenses = Math.addExact(expenses,it.total)
                if(it.type == "REFUND") refunds = Math.addExact(refunds,it.total)
            }
            BudgetProgress(budget.categoryId,budget.amount,Math.subtractExact(expenses,refunds).coerceAtLeast(0))
        }
    }
    suspend fun saveBudget(value: BudgetEntity) = db.withTransaction {
        require(value.amount > 0 && (value.categoryId.isEmpty() || dao.category(value.categoryId)?.enabled == true))
        require(dao.budgetCount() < 100 || dao.budget(value.categoryId) != null)
        dao.saveBudget(value)
    }
    suspend fun removeBudget(id: String) = dao.removeBudget(id)
    suspend fun saveRecurring(value: RecurringEntryEntity) = db.withTransaction {
        RecurringDates.validate(value)
        require(value.categoryId.isEmpty() || dao.category(value.categoryId)?.enabled == true)
        require(dao.recurringCount() < 200 || dao.recurringEntry(value.id) != null)
        dao.saveRecurring(value)
    }
    suspend fun removeRecurring(id: String) = db.withTransaction {
        dao.removeRecurringPayments(id)
        dao.removeRecurring(id)
    }
    fun candidates(plan: RecurringEntryEntity,date: String,zone: ZoneId) = LocalDate.parse(date).let { due ->
        dao.recurringCandidates(plan.amount,plan.type,due.minusDays(3).atStartOfDay(zone).toInstant().toEpochMilli(),
            due.plusDays(4).atStartOfDay(zone).toInstant().toEpochMilli())
    }
    suspend fun match(id: String,date: String,transactionId: Long,zone: ZoneId): Long = db.withTransaction {
        dao.recurringPayment(id,date)?.let { require(it.transactionId == transactionId); return@withTransaction transactionId }
        val plan = requireNotNull(dao.recurringEntry(id))
        require(plan.enabled && plan.nextDate == date)
        val due = LocalDate.parse(date)
        require(due <= LocalDate.now(zone))
        val payment = requireNotNull(dao.transaction(transactionId))
        require(payment.status == "ACTIVE" && payment.bookingState == "CONFIRMED" && payment.entryOrigin == "PARSER")
        require(payment.amount == plan.amount && payment.effectiveType() == plan.type && payment.currency == "VND")
        require(payment.transactionTime >= due.minusDays(3).atStartOfDay(zone).toInstant().toEpochMilli() &&
            payment.transactionTime < due.plusDays(4).atStartOfDay(zone).toInstant().toEpochMilli())
        require(dao.membership(transactionId) == null && dao.paymentOccurrence(transactionId) == null)
        dao.saveRecurringPayment(RecurringPayment(id,date,transactionId))
        advance(plan)
        transactionId
    }
    private suspend fun advance(plan: RecurringEntryEntity) {
        val next = RecurringDates.next(plan)
        dao.saveRecurring(if(next.year > 9998) plan.copy(enabled = false) else plan.copy(nextDate = next.toString()))
    }
    suspend fun post(id: String,dueDate: String,zone: ZoneId,recordSeparatePayment: Boolean = false): Long = db.withTransaction {
        dao.recurringPayment(id,dueDate)?.let { return@withTransaction it.transactionId }
        val identity = UUID.nameUUIDFromBytes("recurring:$id:$dueDate".toByteArray(Charsets.UTF_8)).toString()
        dao.byIdentity("standalone:$identity")?.let { return@withTransaction it.id }
        val plan = requireNotNull(dao.recurringEntry(id))
        require(plan.enabled && plan.nextDate == dueDate)
        val date = LocalDate.parse(dueDate)
        require(date <= LocalDate.now(zone))
        require(recordSeparatePayment || dao.recurringCandidateCount(plan.amount,plan.type,
            date.minusDays(3).atStartOfDay(zone).toInstant().toEpochMilli(),
            date.plusDays(4).atStartOfDay(zone).toInstant().toEpochMilli()) == 0) { "An existing payment needs review" }
        val transactionId = ledger.createManual(identity,ManualEntry(plan.type,if(plan.type == "EXPENSE") "DEBIT" else "CREDIT",
            plan.amount,plan.categoryId,plan.name,date.atStartOfDay(zone).toInstant().toEpochMilli(),accountName = plan.accountName))
        dao.saveRecurringPayment(RecurringPayment(id,dueDate,transactionId))
        advance(plan)
        transactionId
    }
    /** Skip advances one occurrence without recording money. */
    suspend fun skip(id: String,dueDate: String) = db.withTransaction {
        val plan = requireNotNull(dao.recurringEntry(id))
        if(plan.nextDate != dueDate) return@withTransaction
        val next = RecurringDates.next(plan)
        dao.saveRecurring(if(next.year > 9998) plan.copy(enabled = false) else plan.copy(nextDate = next.toString()))
    }
}
