package com.hipeteam.autoledger.parser

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.parser.tpbank.TpBankParser
import com.hipeteam.autoledger.parser.vib.VibParser
import com.hipeteam.autoledger.parser.momo.MoMoParser
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.diagnostics.DiagnosticEvent

class ParserRegistry(private val parsers: List<TransactionParser> = listOf(
    TpBankParser(),
    VibParser(),
    MoMoParser(),
)) {
    init { require(parsers.map { it.source }.distinct().size == parsers.size) }
    fun version(source: TransactionSource): Int? = if(source == TransactionSource.GENERIC) GenericNotificationParser.VERSION else parsers.find { it.source == source }?.version
    fun parse(input: NotificationInput,extended: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList()): ParseResult {
        return parseAttempt(input,extended).result
    }
    fun parseAttempt(input: NotificationInput,extended: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList()): ParseAttempt {
        if (input.groupSummary) {
            CaptureDiagnostics.record(DiagnosticEvent.PARSER_RESULT,input.packageName,input.source,
                status = "UNSUPPORTED",reason = "GROUP_SUMMARY")
            return ParseAttempt(ParseResult.Failure(ParseStatus.UNSUPPORTED, "GROUP_SUMMARY"),null)
        }
        val parser = parsers.find { it.source == input.source }
        val custom = extended.singleOrNull { it.enabled && it.packageName == input.packageName }
        if(custom?.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
            return ParseAttempt(if(com.hipeteam.autoledger.notification.OrderNotificationPolicy.isRelevant(input))
                ParseResult.Failure(ParseStatus.AMBIGUOUS,"ORDER_REQUIRES_REVIEW") else
                ParseResult.Failure(ParseStatus.UNSUPPORTED,"ORDER_NO_MONEY_EVIDENCE"),GenericNotificationParser.VERSION)
        var attemptedVersion = parser?.version
        val result = try {
            val standard = parser?.parse(input) ?: ParseResult.Failure(ParseStatus.UNSUPPORTED,"UNKNOWN_SOURCE")
            if(custom != null && standard is ParseResult.Failure && standard.status == ParseStatus.UNSUPPORTED) {
                CaptureDiagnostics.record(DiagnosticEvent.PARSER_FALLBACK,input.packageName,input.source,
                    reason = standard.reason,parserVersion = GenericNotificationParser.VERSION)
                attemptedVersion = GenericNotificationParser.VERSION
                GenericNotificationParser.parse(input,custom)
            } else standard
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: IllegalArgumentException) {
            ParseResult.Failure(ParseStatus.INVALID, "INVALID_FIELD")
        } catch (_: java.time.DateTimeException) {
            ParseResult.Failure(ParseStatus.INVALID, "INVALID_TIME")
        } catch (_: Exception) {
            ParseResult.Failure(ParseStatus.RETRYABLE_ERROR, "PARSER_ERROR")
        }
        CaptureDiagnostics.record(DiagnosticEvent.PARSER_RESULT,input.packageName,input.source,
            status = if(result is ParseResult.Success) "PARSED" else (result as ParseResult.Failure).status.name,
            reason = (result as? ParseResult.Failure)?.reason,parserVersion = attemptedVersion)
        return ParseAttempt(result,attemptedVersion)
    }
}
