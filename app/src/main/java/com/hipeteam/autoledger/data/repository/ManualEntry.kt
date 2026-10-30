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
        require(entry.type in listOf("INCOME","EXPENSE","REFUND","TRANSFER")) { "Chọn loại giao dịch." }
        require(entry.direction in listOf("CREDIT","DEBIT")) { "Chọn tiền vào hoặc tiền ra." }
        require(entry.type !in listOf("INCOME","REFUND") || entry.direction == "CREDIT") { "Khoản thu và hoàn tiền phải là tiền vào." }
        require(entry.type != "EXPENSE" || entry.direction == "DEBIT") { "Khoản chi phải là tiền ra." }
        require(entry.type != "TRANSFER" || entry.ownershipConfirmed) { "Xác nhận các tài khoản đều thuộc bạn trước khi chọn chuyển nội bộ." }
        require(entry.amount > 0L) { "Số tiền phải lớn hơn 0 và nằm trong giới hạn VND." }
        require(entry.description.length <= 2000) { "Mô tả tối đa 2.000 ký tự." }
        require(entry.accountName == null || entry.accountName.length <= 80)
        require(entry.occurredAt == null || entry.occurredAt >= 0L && entry.occurredAt <= 253402300799999L) { "Ngày giao dịch không hợp lệ." }
    }
}
