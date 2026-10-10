package com.hipeteam.autoledger.transaction.transfer

import com.hipeteam.autoledger.transaction.model.TransactionSummary

enum class RelationKind { INTERNAL_TRANSFER, DUPLICATE_EVIDENCE }
data class RelationCandidate(val first: Long, val second: Long, val kind: RelationKind)

object InternalTransferMatcher {
    private fun closeInTime(first: Long, second: Long): Boolean {
        val difference = try { Math.subtractExact(first,second) }
        catch (_: ArithmeticException) { return false }
        return difference in -120_000L..120_000L
    }
    fun candidate(a: TransactionSummary, b: TransactionSummary): RelationCandidate? {
        if (a.relationKind != null || b.relationKind != null || a.id == b.id || a.status != "ACTIVE" || b.status != "ACTIVE" ||
            a.bookingState != "CONFIRMED" || b.bookingState != "CONFIRMED" ||
            a.effectiveType() == "TRANSFER" || b.effectiveType() == "TRANSFER" ||
            a.amount != b.amount || a.currency != b.currency ||
            !closeInTime(a.transactionTime,b.transactionTime)) return null
        if (a.source == b.source && (a.accountIdentifier.isNullOrBlank() || b.accountIdentifier.isNullOrBlank() ||
                a.accountIdentifier == b.accountIdentifier)) return null
        if (a.direction == b.direction) {
            // Same reference across sources is evidence only; confirmation is required.
            if (a.transactionId != null && a.transactionId == b.transactionId)
                return RelationCandidate(a.id, b.id, RelationKind.DUPLICATE_EVIDENCE)
            return null
        }
        val descriptions = listOf(a.description.orEmpty(), b.description.orEmpty()).joinToString(" ")
        val hasTransferText = listOf("chuyen tien", "chuyển", "nhận từ", "momo", "nạp tiền", "rut tien", "rút tiền")
            .any { descriptions.contains(it, ignoreCase = true) }
        return if (hasTransferText) RelationCandidate(a.id, b.id, RelationKind.INTERNAL_TRANSFER) else null
    }
    fun suggestions(transactions: List<TransactionSummary>, linked: Set<Long>, limit: Int = 50): List<RelationCandidate> {
        require(limit > 0)
        val available = transactions.filter { it.id !in linked }.sortedBy { it.transactionTime }
        val result = mutableListOf<RelationCandidate>()
        for (i in available.indices) {
            for (j in i + 1 until available.size) {
                if (!closeInTime(available[j].transactionTime,available[i].transactionTime)) break
                candidate(available[i], available[j])?.let { result.add(it); if (result.size >= limit) return result }
            }
        }
        return result
    }
}
