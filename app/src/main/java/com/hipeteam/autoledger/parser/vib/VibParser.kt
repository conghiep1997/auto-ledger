package com.hipeteam.autoledger.parser.vib

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.normalize.ParsingValues

class VibParser : TransactionParser {
    override val source = TransactionSource.VIB
    override val version = 3
    override fun parse(notification: NotificationInput): ParseResult {
        val text = ParsingValues.normalize(notification.rawText).replace(Regex("\\s+"), " ")
        if (text.contains("dư nợ kỳ sao kê", true)) return ParseResult.Failure(ParseStatus.UNSUPPORTED, "STATEMENT_INFORMATION")
        val pattern = Regex("Thẻ tín dụng [•*]{4}\\s*([0-9]{4}|[xX]{4}), phát sinh ([+-])\\s*([0-9.,]+) (?:đ|₫|VND) vào lúc ([0-9]{2}:[0-9]{2}) ([0-9]{2}/[0-9]{2}/[0-9]{4})\\.", RegexOption.IGNORE_CASE)
        val matches = pattern.findAll(text).toList()
        if (matches.size != 1) return ParseResult.Failure(ParseStatus.UNSUPPORTED, "UNKNOWN_VIB_FORMAT")
        val m = matches.single()
        val amount = ParsingValues.vnd(m.groupValues[3]) ?: return ParseResult.Failure(ParseStatus.INVALID, "INVALID_AMOUNT")
        if (m.groupValues[2] == "+") return ParseResult.Failure(ParseStatus.AMBIGUOUS, "CARD_CREDIT_REQUIRES_REVIEW")
        return ParseResult.Success(Transaction(source = source, accountType = AccountType.CREDIT_CARD,
            accountIdentifier = m.groupValues[1].takeIf { it.all(Char::isDigit) }, transactionTime = ParsingValues.dateTime(m.groupValues[5], m.groupValues[4]),
            direction = if (m.groupValues[2] == "-") Direction.DEBIT else Direction.CREDIT,
            amount = amount, description = "Giao dịch thẻ tín dụng", rawText = notification.rawText,
            parserVersion = version, createdAt = notification.receivedAt))
    }
}
