package com.hipeteam.autoledger.parser.momo

import com.hipeteam.autoledger.transaction.normalize.ParsingValues

/** Parses a verified amount field only, never selects arbitrary currency numbers from a body. */
object MoMoAmount {
    data class Value(val amount: Long, val explicitSign: Int?)
    private val field = Regex("^([+-]?)([0-9]+(?:[.,][0-9]+)*)\\s*(?:đ|VND)$", RegexOption.IGNORE_CASE)
    fun parse(value: String): Value? {
        val match = field.matchEntire(ParsingValues.normalize(value)) ?: return null
        val amount = ParsingValues.vnd(match.groupValues[2]) ?: return null
        return Value(amount, when (match.groupValues[1]) { "+" -> 1; "-" -> -1; else -> null })
    }
}
