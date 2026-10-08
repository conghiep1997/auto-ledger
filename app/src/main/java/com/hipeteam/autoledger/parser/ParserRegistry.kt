package com.hipeteam.autoledger.parser

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.parser.tpbank.TpBankParser
import com.hipeteam.autoledger.parser.vib.VibParser
import com.hipeteam.autoledger.parser.momo.MoMoParser

class ParserRegistry(private val parsers: List<TransactionParser> = listOf(
    TpBankParser(),
    VibParser(),
    MoMoParser(),
)) {
    init { require(parsers.map { it.source }.distinct().size == parsers.size) }
    fun version(source: TransactionSource): Int? = if(source == TransactionSource.GENERIC) GenericNotificationParser.VERSION else parsers.find { it.source == source }?.version
    fun parse(input: NotificationInput,extended: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList()): ParseResult {
        if (input.groupSummary) return ParseResult.Failure(ParseStatus.UNSUPPORTED, "GROUP_SUMMARY")
        val parser = parsers.find { it.source == input.source }
        val custom = extended.singleOrNull { it.enabled && it.packageName == input.packageName }
        return try {
            val standard = parser?.parse(input) ?: ParseResult.Failure(ParseStatus.UNSUPPORTED,"UNKNOWN_SOURCE")
            if(custom != null && standard is ParseResult.Failure && standard.status == ParseStatus.UNSUPPORTED)
                GenericNotificationParser.parse(input,custom) else standard
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: IllegalArgumentException) {
            ParseResult.Failure(ParseStatus.INVALID, "INVALID_FIELD")
        } catch (_: java.time.DateTimeException) {
            ParseResult.Failure(ParseStatus.INVALID, "INVALID_TIME")
        } catch (_: Exception) {
            ParseResult.Failure(ParseStatus.RETRYABLE_ERROR, "PARSER_ERROR")
        }
    }
}
