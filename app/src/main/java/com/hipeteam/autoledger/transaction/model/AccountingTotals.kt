package com.hipeteam.autoledger.transaction.model


data class AccountingTotals(val income: Long, val expenses: Long, val refunds: Long) {
    val net: Long get() = Math.addExact(Math.subtractExact(income, expenses), refunds)
    companion object {
        fun fromTotals(values: List<TypeTotal>): AccountingTotals {
            val totals = values.associate { it.type to it.total }
            return AccountingTotals(totals["INCOME"] ?: 0, totals["EXPENSE"] ?: 0, totals["REFUND"] ?: 0)
        }
        fun from(transactions: List<TransactionSummary>): AccountingTotals {
            var income = 0L; var expenses = 0L; var refunds = 0L
            transactions.filter { it.status == "ACTIVE" && it.bookingState == "CONFIRMED" }.forEach {
                when (it.effectiveType()) {
                    "INCOME" -> income = Math.addExact(income, it.amount)
                    "EXPENSE" -> expenses = Math.addExact(expenses, it.amount)
                    "REFUND" -> refunds = Math.addExact(refunds, it.amount)
                }
            }
            return AccountingTotals(income, expenses, refunds)
        }
    }
}
