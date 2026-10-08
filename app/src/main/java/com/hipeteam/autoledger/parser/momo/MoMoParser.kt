package com.hipeteam.autoledger.parser.momo

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.normalize.ParsingValues

class MoMoParser : TransactionParser {
    override val source = TransactionSource.MOMO
    override val version = 3
    private val godOfWealthTitle = "Nhận tiền chuyển khoản vào Túi Thần Tài"
    private val godOfWealthBody = Regex("^Bạn đã nhận ([0-9.]+)đ vào Túi Thần Tài bằng phương thức chuyển khoản từ ngân hàng\\.$")
    private val observedAction = Regex("^(Chuyển đến|Thanh toán cho|Nhận từ) .+", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    fun observedDirection(text: String): Direction? {
        val actions = observedAction.findAll(text).toList()
        if (actions.size != 1) return null
        return if (actions.single().groupValues[1].equals("Nhận từ", true)) Direction.CREDIT else Direction.DEBIT
    }
    override fun parse(notification: NotificationInput): ParseResult {
        if (!com.hipeteam.autoledger.source.MoMoSource.accepts(notification.packageName))
            return ParseResult.Failure(ParseStatus.UNSUPPORTED, "UNTRUSTED_MOMO_PACKAGE")
        if (notification.source != source)
            return ParseResult.Failure(ParseStatus.UNSUPPORTED, "WRONG_SOURCE")
        if (notification.title?.let(ParsingValues::normalize) == godOfWealthTitle) {
            // All available body variants must describe the same verified amount. Truncated text
            // may be supplemented by bigText, but conflicting full bodies cannot be imported.
            val bodies = listOfNotNull(notification.text, notification.bigText,
                notification.textLines.takeIf { it.isNotEmpty() }?.joinToString("\n"))
                .map(ParsingValues::normalize).distinct()
            val matches = bodies.mapNotNull(godOfWealthBody::matchEntire)
            if (matches.isEmpty())
                return ParseResult.Failure(ParseStatus.UNSUPPORTED, "UNKNOWN_MOMO_GOD_OF_WEALTH_BODY")
            val amounts = matches.map { ParsingValues.vnd(it.groupValues[1]) }
            if (amounts.any { it == null })
                return ParseResult.Failure(ParseStatus.INVALID, "INVALID_AMOUNT")
            if (amounts.distinct().size != 1 || bodies.any { body ->
                    godOfWealthBody.matchEntire(body) == null &&
                        matches.none { it.value.startsWith(body.removeSuffix("…").removeSuffix("...")) }
                }) return ParseResult.Failure(ParseStatus.AMBIGUOUS, "CONFLICTING_MOMO_BODIES")
            return ParseResult.Success(Transaction(
                source = source, accountType = AccountType.MOMO_GOD_OF_WEALTH,
                accountIdentifier = null, transactionTime = notification.receivedAt,
                direction = Direction.CREDIT, amount = requireNotNull(amounts.first()),
                description = matches.first().value, category = "TRANSFER",
                rawText = notification.rawText, parserVersion = version,
                createdAt = notification.receivedAt, timestampOrigin = TimestampOrigin.RECEIVED_FALLBACK,
            ))
        }
        val hasObservedAction = observedAction.containsMatchIn(notification.rawText)
        // Other action phrases still lack verified amount/date/reference layouts.
        // An arbitrary currency number could be a balance, promotion or fee: never guess.
        return ParseResult.Failure(if (hasObservedAction) ParseStatus.AMBIGUOUS else ParseStatus.UNSUPPORTED,
            if (hasObservedAction) "MOMO_FULL_SAMPLE_REQUIRED" else "UNKNOWN_MOMO_FORMAT")
    }
}
