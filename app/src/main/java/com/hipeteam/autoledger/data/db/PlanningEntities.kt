package com.hipeteam.autoledger.data.db

import androidx.room.*

/** An empty categoryId denotes the overall monthly expense budget. */
@Entity(tableName = "budgets")
data class BudgetEntity(@PrimaryKey val categoryId: String, val amount: Long)

@Entity(tableName = "recurring_entries")
data class RecurringEntryEntity(
    @PrimaryKey val id: String, val name: String, val type: String, val amount: Long,
    val categoryId: String, val accountName: String, val nextDate: String,
    val period: String, val anchorDay: Int, val anchorMonth: Int, val enabled: Boolean = true,
)

/** Committed with the manual transaction; excluded from portable archives. */
@Entity(tableName = "pending_learn", foreignKeys = [ForeignKey(entity = TransactionEntity::class,
    parentColumns = ["id"], childColumns = ["id"], onDelete = ForeignKey.CASCADE)])
data class PendingLearnEntity(@PrimaryKey val id: Long, val sourceJson: String)
