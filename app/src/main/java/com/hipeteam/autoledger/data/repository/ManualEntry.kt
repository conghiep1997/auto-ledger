package com.hipeteam.autoledger.data.repository

import com.hipeteam.autoledger.data.db.RawNotificationEntity
import com.hipeteam.autoledger.data.db.TransactionEntity
import com.hipeteam.autoledger.transaction.normalize.ParsingValues
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class ManualEntry(val type: String, val direction: String, val amount: Long,
    val category: String?, val description: String, val occurredAt: Long? = null, val ownershipConfirmed: Boolean = false,
    val accountName: String? = null, val orderPaymentChecked: Boolean = false)

data class NotificationReview(val raw: RawNotificationEntity, val relatedTransaction: TransactionEntity?)

object ManualEntryValues {
    private fun parseSingleAmount(raw: String): Long? {
        val s = raw.trim()
        val normalized = if (s.endsWith("k", ignoreCase = true)) {
            s.dropLast(1).trim() + "000"
        } else if (s.endsWith("tr", ignoreCase = true)) {
            s.dropLast(2).trim() + "000000"
        } else if (s.endsWith("m", ignoreCase = true)) {
            s.dropLast(1).trim() + "000000"
        } else {
            s
        }
        return ParsingValues.vnd(normalized)
    }

    fun amount(text: String): Long? {
        val trimmed = text.trim()
        if (trimmed.contains('+')) {
            val parts = trimmed.split('+').map { it.trim() }
            val numbers = parts.mapNotNull { parseSingleAmount(it) }
            return if (numbers.size == parts.size && numbers.size >= 2) {
                numbers.fold(0L) { a, b -> Math.addExact(a, b) }
            } else null
        }
        return parseSingleAmount(trimmed)
    }

    fun time(date: String, time: String, zone: String): Long? = runCatching {
        val day = LocalDate.parse(date.trim(),DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT))
        val clock = LocalTime.parse(time.trim(),DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT))
        require(day.year in 1970..9999)
        val local = day.atTime(clock)
        val reportingZone = ZoneId.of(zone)
        // An ambiguous or nonexistent wall-clock time needs an explicit decision, not a silent offset.
        val offsets = reportingZone.rules.getValidOffsets(local)
        require(offsets.size == 1)
        local.toInstant(offsets.single()).toEpochMilli()
    }.getOrNull()

    fun validate(entry: ManualEntry) {
        require(entry.type in listOf("INCOME","EXPENSE","REFUND","TRANSFER")) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_type, "Select a transaction type.")
        }
        require(entry.direction in listOf("CREDIT","DEBIT")) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_direction, "Select money in or money out.")
        }
        require(entry.type !in listOf("INCOME","REFUND") || entry.direction == "CREDIT") {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_income_direction, "Income and refunds must be money in.")
        }
        require(entry.type != "EXPENSE" || entry.direction == "DEBIT") {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_expense_direction, "Expenses must be money out.")
        }
        require(entry.type != "TRANSFER" || entry.ownershipConfirmed) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_transfer_ownership, "Confirm that all accounts belong to you before choosing an internal transfer.")
        }
        require(entry.amount > 0L) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_amount_bounds, "The amount must be greater than 0 and within the VND limit.")
        }
        require(entry.description.length <= 2000) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_description_length, "The description can be at most 2,000 characters.")
        }
        require(entry.accountName == null || entry.accountName.length <= 80)
        require(entry.occurredAt == null || entry.occurredAt >= 0L && entry.occurredAt <= 253402300799999L) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_invalid_date, "Invalid transaction date.")
        }
    }
}
