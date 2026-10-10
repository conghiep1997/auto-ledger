package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.repository.ReviewSuggestions
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class MyVibRegressionTest {
    private val registry = ParserRegistry()
    private val configured = ExtendedSource("test.myvib","MyVIB")
    private fun booking(sign: String = "-",card: String = "5443") =
        "Thẻ tín dụng •••• $card, phát sinh ${sign}35,500 đ vào lúc 18:15 08/10/2026. Hạn mức khả dụng: 10,000,000 đ"
    private fun input(text: String,source: TransactionSource = TransactionSource.GENERIC) =
        NotificationInput(configured.packageName,"event",1000,Instant.parse("2026-10-08T11:19:00Z"),source,text = text)

    @Test fun positiveCardEntriesRequireReviewInBothRoutes() {
        for(source in listOf(TransactionSource.VIB,TransactionSource.GENERIC)) {
            val result = registry.parse(input(booking("+"),source),listOf(configured)) as ParseResult.Failure
            assertEquals(ParseStatus.AMBIGUOUS,result.status)
            assertEquals("CARD_CREDIT_REQUIRES_REVIEW",result.reason)
        }
    }
    @Test fun observedAmountsAndTimestampArePreserved() {
        for(amount in listOf("35,500","124,170","44,843","366,000")) {
            val result = registry.parse(input(booking().replace("35,500",amount)),listOf(configured)) as ParseResult.Success
            assertEquals(amount.replace(",","").toLong(),result.transaction.amount)
            assertEquals(TransactionType.EXPENSE,result.transaction.type)
            assertEquals(AccountType.CREDIT_CARD,result.transaction.accountType)
            assertEquals(Instant.parse("2026-10-08T11:15:00Z"),result.transaction.transactionTime)
        }
    }
    @Test fun differentCardsRemainSeparateWhileSameNotificationKeepsItsIdentity() {
        val first = input(booking())
        val second = input(booking(card = "1234"))
        val a = (registry.parse(first,listOf(configured)) as ParseResult.Success).transaction
        val b = (registry.parse(second,listOf(configured)) as ParseResult.Success).transaction
        assertNotEquals(a.accountIdentifier,b.accountIdentifier)
        assertEquals("test.myvib#card:5443",a.accountIdentifier)
        assertEquals(configured.packageName,ExtendedAccountIdentity.packageName(a.accountIdentifier))
        assertEquals("5443",ExtendedAccountIdentity.cardSuffix(a.accountIdentifier))
        assertEquals(TransactionFingerprint.transaction(a.copy(accountIdentifier = configured.packageName),first),
            TransactionFingerprint.transaction(a,first))
    }
    @Test fun fullyMaskedCardsDoNotInventAnAccountSuffix() {
        val result = registry.parse(input(booking(card = "xxxx")),listOf(configured)) as ParseResult.Success
        assertEquals(configured.packageName,result.transaction.accountIdentifier)
        assertNull(ExtendedAccountIdentity.cardSuffix(result.transaction.accountIdentifier))
    }
    @Test fun metadataReportsTheFinalAttemptForSuccessAndFailure() {
        for(text in listOf("Payment successful 42000 VND","unrecognized content")) {
            val attempt = registry.parseAttempt(input(text,TransactionSource.VIB),listOf(configured))
            assertEquals(GenericNotificationParser.VERSION,attempt.parserVersion)
        }
        val direct = registry.parseAttempt(input(booking(),TransactionSource.VIB),listOf(configured))
        assertEquals(com.hipeteam.autoledger.parser.vib.VibParser().version,direct.parserVersion)
        assertNull(registry.parseAttempt(input(booking()).copy(groupSummary = true),listOf(configured)).parserVersion)
    }
    @Test fun signedBookingHintsStayConservativeForCardsPointsAndConflicts() {
        val expense = ReviewSuggestions.from(booking())
        assertEquals(35500L,expense.amount)
        assertEquals("EXPENSE",expense.type)
        assertNull(ReviewSuggestions.from(booking("+")).type)
        assertNull(ReviewSuggestions.from("+10,000 điểm từ Chi tiêu qua Thẻ tín dụng").amount)
        assertNull(ReviewSuggestions.from("Giao dịch ghi có -35,500 đ").type)
        assertNull(ReviewSuggestions.from("Giao dịch +35,500 đ và -10,000 đ").type)
    }
}
