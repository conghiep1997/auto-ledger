package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.GenericNotificationParser
import com.hipeteam.autoledger.parser.ParseResult
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.TransactionType
import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test

/** Diagnostic safety expectations, intentionally outside the regular source set. */
class LearningReviewProbe {
    private fun parse(text: String, sample: String, type: TransactionType, flexible: Boolean): ParseResult {
        val source = ExtendedSource("test.review.bank", "Review bank", rules = listOf(
            GenericNotificationParser.learn(sample, "42000", type, flexible)))
        return GenericNotificationParser.parse(NotificationInput(source.packageName, "probe", 1,
            Instant.parse("2026-10-07T00:00:00Z"), TransactionSource.GENERIC, text = text), source)
    }

    @Test fun cancelledDescriptionMustNotBookFromFlexibleTemplate() {
        val result = parse("Operation: 55000 VND; Description: cancelled",
            "Operation: 42000 VND; Description: completed", TransactionType.EXPENSE, true)
        println("cancelled result=$result")
        assertTrue("Cancelled operation must remain in review", result is ParseResult.Failure)
    }

    @Test fun incomeTemplateMustNotOverrideExplicitRefundEvidence() {
        val result = parse("Refund completed 55000 VND", "Refund completed 42000 VND",
            TransactionType.INCOME, false)
        println("refund result=$result")
        assertTrue("Income template conflicts with explicit refund evidence", result is ParseResult.Failure)
    }
}
