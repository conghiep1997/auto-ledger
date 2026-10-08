package com.hipeteam.autoledger.transaction.normalize

import java.time.*
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

object ParsingValues {
    val vietnamZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
    private val amountPattern = Regex("(?:[0-9]+|[1-9][0-9]{0,2}(?:\\.[0-9]{3})+|[1-9][0-9]{0,2}(?:,[0-9]{3})+)")
    private val horizontalWhitespace = Regex("[ \\t]+")
    private val fullDate = java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
    private val shortDate = DateTimeFormatterBuilder().appendPattern("dd/MM/")
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000).toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
    private val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
    // VND has no decimal fraction. Mixed grouping and malformed groups are rejected.
    fun vnd(value: String, allowZero: Boolean = false): Long? {
        val text = value.trim()
        if (!amountPattern.matches(text)) return null
        return text.replace(".", "").replace(",", "").toLongOrNull()?.takeIf { it > 0 || (allowZero && it == 0L) }
    }
    fun dateTime(date: String, time: String): Instant {
        val dateFormatter = if (date.substringAfterLast('/').length == 2) shortDate else fullDate
        return LocalDate.parse(date, dateFormatter).atTime(LocalTime.parse(time, timeFormatter)).atZone(vietnamZone).toInstant()
    }
    fun normalize(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC).replace('\u00a0', ' ').replace(horizontalWhitespace, " ").trim()
}
