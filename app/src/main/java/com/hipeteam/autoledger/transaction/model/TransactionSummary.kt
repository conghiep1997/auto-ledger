package com.hipeteam.autoledger.transaction.model

/** Lightweight read model. Raw financial bodies are loaded only in the opt-in inbox. */
data class TransactionSummary(
    val id: Long,
    val source: String,
    val accountType: String,
    val accountIdentifier: String?,
    val transactionTime: Long,
    val direction: String,
    val amount: Long,
    val currency: String,
    val description: String?,
    val transactionId: String?,
    val category: String?,
    val type: String,
    val status: String,
    val relationKind: String? = null,
    val bookingState: String = "CONFIRMED",
) {
    fun effectiveType(): String = type
}

data class TypeTotal(val type: String, val total: Long)
