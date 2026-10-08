package com.hipeteam.autoledger.transaction.model

import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant

enum class Direction { CREDIT, DEBIT }
enum class AccountType { BANK_ACCOUNT, CREDIT_CARD, WALLET, MOMO_GOD_OF_WEALTH, UNKNOWN }
enum class TransactionType { INCOME, EXPENSE, TRANSFER, REFUND, UNKNOWN }
enum class TimestampOrigin { SOURCE, RECEIVED_FALLBACK }

data class Transaction(
    val id: Long = 0,
    val source: TransactionSource,
    val accountType: AccountType,
    val accountIdentifier: String?,
    val transactionTime: Instant,
    val direction: Direction,
    val amount: Long,
    val currency: String = "VND",
    val balance: Long? = null,
    val availableBalance: Long? = null,
    val description: String?,
    val counterparty: String? = null,
    val transactionId: String? = null,
    val category: String? = null,
    val rawText: String,
    val parserVersion: Int,
    val createdAt: Instant,
    val timestampOrigin: TimestampOrigin = TimestampOrigin.SOURCE,
    val recognizedType: TransactionType? = null,
) {
    init {
        require(amount > 0 && currency == "VND")
        require(recognizedType == null || recognizedType == TransactionType.EXPENSE && direction == Direction.DEBIT ||
            recognizedType in listOf(TransactionType.INCOME,TransactionType.REFUND) && direction == Direction.CREDIT)
    }
    val type: TransactionType get() = recognizedType ?: if (direction == Direction.CREDIT) TransactionType.INCOME else TransactionType.EXPENSE
}
