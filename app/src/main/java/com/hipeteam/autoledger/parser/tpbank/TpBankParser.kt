package com.hipeteam.autoledger.parser.tpbank

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.normalize.ParsingValues

class TpBankParser : TransactionParser {
    override val source = TransactionSource.TPBANK
    override val version = 1
    override fun parse(notification: NotificationInput): ParseResult {
        val text = ParsingValues.normalize(notification.rawText.replace("\r", ""))
        val headers = Regex("(?m)^\\(TPBank\\): ([0-9]{2}/[0-9]{2}/[0-9]{2});([0-9]{2}:[0-9]{2})$").findAll(text).toList()
        if (headers.size != 1) return ParseResult.Failure(ParseStatus.UNSUPPORTED, "UNKNOWN_TPBANK_FORMAT")
        fun field(label: String): String? = Regex("(?m)^${Regex.escape(label)}:[ ]*(.+)$").findAll(text).toList()
            .singleOrNull()?.groupValues?.get(1)?.trim()
        val account = field("TK") ?: return invalid()
        val change = field("PS") ?: return invalid()
        val signed = Regex("([+-])([0-9.,]+)VND").matchEntire(change) ?: return invalid()
        val amount = ParsingValues.vnd(signed.groupValues[2]) ?: return invalid()
        fun balance(label: String): Long? {
            val value = field(label) ?: return null
            val number = Regex("([0-9.,]+)VND").matchEntire(value)?.groupValues?.get(1) ?: return null
            return ParsingValues.vnd(number, true)
        }
        val balance = balance("SD") ?: return invalid()
        val available = balance("SD KHA DUNG") ?: return invalid()
        val description = field("ND") ?: return invalid()
        val reference = field("SO GD")?.takeIf { Regex("[A-Za-z0-9]+").matches(it) } ?: return invalid()
        val header = headers.single()
        val direction = if (signed.groupValues[1] == "+") Direction.CREDIT else Direction.DEBIT
        val isRefund = direction == Direction.CREDIT && com.hipeteam.autoledger.parser.GenericNotificationParser.isRefundText(description)
        return ParseResult.Success(Transaction(
            source = source, accountType = AccountType.BANK_ACCOUNT, accountIdentifier = account,
            transactionTime = ParsingValues.dateTime(header.groupValues[1], header.groupValues[2]),
            direction = direction,
            amount = amount, balance = balance, availableBalance = available, description = description,
            recognizedType = if (isRefund) TransactionType.REFUND else null,
            // Only the observed transfer suffix establishes this field; other descriptions stay untouched.
            counterparty = description.takeIf { it.endsWith(" chuyen tien", true) }?.dropLast(" chuyen tien".length),
            transactionId = reference, rawText = notification.rawText, parserVersion = version, createdAt = notification.receivedAt,
        ))
    }
    private fun invalid() = ParseResult.Failure(ParseStatus.INVALID, "INVALID_TPBANK_FIELDS")
}
