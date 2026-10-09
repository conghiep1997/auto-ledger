package com.hipeteam.autoledger.parser

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.transaction.model.Transaction
import com.hipeteam.autoledger.source.TransactionSource

enum class ParseStatus { PENDING, PARSED, UNSUPPORTED, INVALID, AMBIGUOUS, RETRYABLE_ERROR }
sealed interface ParseResult {
    data class Success(val transaction: Transaction) : ParseResult
    data class Failure(val status: ParseStatus, val reason: String) : ParseResult
}
interface TransactionParser {
    val source: TransactionSource
    val version: Int
    fun parse(notification: NotificationInput): ParseResult
}

data class ParseAttempt(val result: ParseResult,val parserVersion: Int?)
