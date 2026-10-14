package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.parser.GenericNotificationParser

/** Intake/review relevance only; never authorizes a transaction or guesses its direction. */
object MonetaryEvidence {
    private val amount = Regex("(?<![a-z0-9.,])(?:[+-]\\s*([0-9][0-9.,]*)|([0-9][0-9.,]*)\\s*(?:vnd|dong|d|₫|usd|eur|gbp|jpy|cny|aud|sgd|thb)(?![a-z])|(?:vnd|usd|eur|gbp|jpy|cny|aud|sgd|thb|[$€£])\\s*([0-9][0-9.,]*))")
    private val balance = Regex("(?:so du|balance|han muc|limit|du no|outstanding|sd)\\s*(?:con lai|kha dung|available)?\\s*[:=]?\\s*$")

    fun hasAmount(input: NotificationInput): Boolean {
        if(input.groupSummary) return false
        val text = GenericNotificationParser.normalize(input.rawText)
        return amount.findAll(text).any { match ->
            val value = match.groupValues.drop(1).first { it.isNotEmpty() }
            // Malformed or foreign amounts still need review; parsing validates their value.
            value.any { it in '1'..'9' } &&
                !balance.containsMatchIn(text.substring(0,match.range.first).takeLast(70))
        }
    }

}
