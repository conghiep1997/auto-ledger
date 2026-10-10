package com.hipeteam.autoledger.data.db

import androidx.room.*

/** Balance at the start of a chosen day; subsequent confirmed movements are applied. */
@Entity(tableName = "account_checkpoints")
data class AccountCheckpoint(@PrimaryKey val id: String, val balance: Long, val asOf: Long)

/** An occurrence owns one payment; a payment cannot settle two scheduled occurrences. */
@Entity(tableName = "recurring_payments", primaryKeys = ["recurringId","dueDate"],
    foreignKeys = [ForeignKey(entity = TransactionEntity::class,parentColumns = ["id"],
        childColumns = ["transactionId"],onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["transactionId"],unique = true)])
data class RecurringPayment(val recurringId: String,val dueDate: String,val transactionId: Long)

data class SourceCaptureProgress(val packageName: String,val receivedAt: Long?,val confirmedAt: Long?,val unresolved: Int)
