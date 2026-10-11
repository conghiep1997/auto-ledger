package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.parser.GenericNotificationParser
import com.hipeteam.autoledger.transaction.normalize.ParsingValues

/** Intake relevance only. A price is not proof that a payment has been booked. */
object OrderNotificationPolicy {
    private val money = Regex("(?<![a-z0-9.,])([0-9][0-9.,]*)\\s*(?:vnd|dong|d|₫)(?![a-z])|\\bvnd\\s*([0-9][0-9.,]*)(?![0-9.,])")
    private val balance = Regex("(?:so du|balance|han muc|available credit)\\s*(?:con lai|kha dung|available)?\\s*[:=]?\\s*$")
    private val promotion = Regex("\\b(?:promotion|offer|voucher|coupon|discount)\\b|khuyen mai|uu dai|ma giam gia|giam gia|giam den|giam toi da|giam\\s+[0-9]|up to")
    private val completedPayment = Regex("da thanh toan|thanh toan thanh cong|payment successful|\\bpaid\\b|da hoan tien|refunded")

    fun isRelevant(input: NotificationInput): Boolean {
        if(input.groupSummary || !CapturePolicy.mayStore(input)) return false
        val text = GenericNotificationParser.normalize(input.rawText)
        if(promotion.containsMatchIn(text) && !completedPayment.containsMatchIn(text)) return false
        return money.findAll(text).any { match ->
            val amount = match.groupValues[1].ifEmpty { match.groupValues[2] }
            ParsingValues.vnd(amount) != null &&
                !balance.containsMatchIn(text.substring(0,match.range.first).takeLast(70))
        }
    }
}
