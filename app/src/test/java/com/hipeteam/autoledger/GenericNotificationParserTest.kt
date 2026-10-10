package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class GenericNotificationParserTest {
    @Test fun orderStatusesAndNegatedPaymentsNeverBecomeFinancialEntries() {
        listOf("Order received 100000 VND", "Order unpaid 100000 VND", "Payment not paid 100000 VND",
            "Payment not yet paid 100000 VND", "Prepaid offer 100000 VND").forEach {
            assertTrue(it,parse(it) is ParseResult.Failure)
        }
        assertEquals(TransactionType.INCOME,transaction("Funds received 100000 VND").type)
        assertEquals(TransactionType.EXPENSE,transaction("Paid 100000 VND").type)
    }
    @Test fun orderSourcesCannotAutoBookEvenWithLearnedRulesOrBankParserMapping() {
        val sample = "Payment successful 42000 VND"
        val configured = source.copy(purpose = SourcePurpose.ORDERS,
            rules = listOf(GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE)))
        assertEquals("ORDER_REQUIRES_REVIEW",(parse(sample,configured) as ParseResult.Failure).reason)
        val bankMapped = input("Thẻ tín dụng •••• 1234, phát sinh -42,000 đ vào lúc 18:15 08/10/2026.").copy(source = TransactionSource.VIB)
        assertEquals("ORDER_REQUIRES_REVIEW",(ParserRegistry().parse(bankMapped,listOf(configured)) as ParseResult.Failure).reason)
    }
    @Test fun vietnameseAndEnglishRecognitionDoesNotDependOnSystemLocale() {
        val previous = java.util.Locale.getDefault()
        try {
            val sample = "Operation completed: 42000 VND"
            val learned = source.copy(rules = listOf(GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE)))
            listOf("vi-VN","en-US","tr-TR").forEach { tag ->
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(tag))
                assertEquals(TransactionType.EXPENSE,transaction("Thanh toán thành công 42000 VND").type)
                assertEquals(TransactionType.EXPENSE,transaction("Payment successful 42000 VND").type)
                assertEquals(TransactionType.INCOME,transaction("Ghi có 42000 VND").type)
                assertEquals(TransactionType.INCOME,transaction("Credit received 42000 VND").type)
                assertEquals(55000L,transaction("Operation completed: 55000 VND",learned).amount)
                assertTrue(parse("Payment cancelled 42000 VND") is ParseResult.Failure)
            }
        } finally { java.util.Locale.setDefault(previous) }
    }
    @Test fun cancelledFlexibleValuesAndIncorrectRefundLearningAreRejected() {
        val rule = GenericNotificationParser.learn("Operation: 42000 VND; Description: completed","42000",TransactionType.EXPENSE,true)
        val configured = source.copy(rules = listOf(rule))
        listOf("cancelled","canceled","đã hủy","chưa hoàn tất").forEach {
            assertTrue(parse("Operation: 55000 VND; Description: $it",configured) is ParseResult.Failure)
        }
        assertThrows(IllegalArgumentException::class.java) { GenericNotificationParser.learn("Refund completed 42000 VND","42000",TransactionType.INCOME) }
        val refund = GenericNotificationParser.learn("Refund completed 42000 VND","42000",TransactionType.REFUND)
        assertTrue(parse("Refund completed 55000 VND",source.copy(rules = listOf(refund.copy(type = TransactionType.INCOME)))) is ParseResult.Failure)
    }
    @Test fun flexibleTemplatesChangeLabelledValuesWithoutHidingAmountsOrFailures() {
        val sample = "Operation complete: 42000 VND; Người nhận: Nguyễn An; Nội dung: mua sach; Account: AB1234"
        val rule = GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE,true)
        val configured = source.copy(rules = listOf(rule))
        assertEquals(55000L,transaction("Operation complete: 55000 VND; Người nhận: Tran Binh; Nội dung: mua but; Account: CD9876",configured).amount)
        assertTrue(parse("Operation failed: 55000 VND; Người nhận: Tran Binh; Nội dung: mua but; Account: CD9876",configured) is ParseResult.Failure)
        assertTrue(parse("Operation complete: 55000 VND; Người nhận: Tran Binh; Nội dung: Ghi có 20000 VND; Account: CD9876",configured) is ParseResult.Failure)
    }
    private val source = ExtendedSource("test.bank","Other bank")
    private fun input(text: String) = NotificationInput(source.packageName,"event",1000,Instant.parse("2026-10-07T01:00:00Z"),TransactionSource.GENERIC,text = text)
    private fun parse(text: String,configuration: ExtendedSource = source) = GenericNotificationParser.parse(input(text),configuration)
    private fun transaction(text: String,configuration: ExtendedSource = source) = (parse(text,configuration) as ParseResult.Success).transaction

    @Test fun recognizesSignedVietnameseChangesAndSeparatesBalance() {
        val result = transaction("Biến động số dư TK 1234: +1.250.000 VND. Số dư: 8.000.000 VND")
        assertEquals(1250000L,result.amount)
        assertEquals(TransactionType.INCOME,result.type)
        assertNull(result.balance)
        assertEquals(TimestampOrigin.RECEIVED_FALLBACK,result.timestampOrigin)
        assertEquals("test.bank",result.accountIdentifier)
    }
    @Test fun recognizesDebitWithoutASignAndDongCurrency() {
        assertEquals(TransactionType.EXPENSE,transaction("Thanh toán thành công 50.000 đ tại cửa hàng").type)
        assertEquals(50000L,transaction("Ghi nợ 50,000 VND. Số dư khả dụng: 1,000,000 VND").amount)
        assertEquals(42000L,transaction("Payment successful 42000 VND at Store").amount)
    }
    @Test fun supportsWalletRefundAndCardPurchase() {
        val wallet = source.copy(accountType = AccountType.WALLET)
        val refund = transaction("Hoàn tiền thành công +75.000 VND",wallet)
        assertEquals(TransactionType.REFUND,refund.type)
        assertEquals(AccountType.WALLET,refund.accountType)
        assertEquals(AccountType.CREDIT_CARD,transaction("Credit card purchase 125,000 VND at Shop",source.copy(accountType = AccountType.CREDIT_CARD)).accountType)
    }
    @Test fun rejectsNonBookingsAndCardRepayments() {
        listOf("Thanh toán thất bại 50.000 VND","Payment pending 50,000 VND","Ưu đãi thanh toán 50.000 VND",
            "Sao kê thẻ: 500.000 VND","Đã thanh toán dư nợ 500.000 VND","Giao dịch: số dư 500.000 VND",
            "Thanh toán tối thiểu 100.000 VND","Transaction failed -100 VND").forEach {
            assertTrue(it,parse(it) is ParseResult.Failure)
        }
        assertTrue(parse("Card credited +500.000 VND",source.copy(accountType = AccountType.CREDIT_CARD)) is ParseResult.Failure)
        assertTrue(parse("Payment successful 500.000 VND",source.copy(accountType = AccountType.CREDIT_CARD)) is ParseResult.Failure)
        assertTrue(parse("Payment successful 10 USD, equivalent 250000 VND") is ParseResult.Failure)
        assertTrue(parse("Daily total payment +250000 VND") is ParseResult.Failure)
    }
    @Test fun rejectsConflictingDirectionsMultipleAmountsAndMalformedVnd() {
        listOf("Ghi có -50.000 VND","Ghi nợ +50.000 VND","Hoàn tiền -50.000 VND",
            "Transaction +50.000 VND and -20.000 VND","Giao dịch 50.000 VND","Thanh toán thành công 12.34 VND",
            "Payment successful 9223372036854775808 VND").forEach { assertTrue(it,parse(it) is ParseResult.Failure) }
    }
    @Test fun excludesOtpSummariesDisabledAndOtherPackages() {
        assertTrue(parse("OTP 123456. Payment successful 50.000 VND") is ParseResult.Failure)
        assertTrue(GenericNotificationParser.parse(input("Payment successful 50.000 VND").copy(groupSummary = true),source) is ParseResult.Failure)
        assertTrue(parse("Payment successful 50.000 VND",source.copy(enabled = false)) is ParseResult.Failure)
        assertTrue(parse("Payment successful 50.000 VND",source.copy(packageName = "other.bank")) is ParseResult.Failure)
    }
    @Test fun learnedTemplatesAllowNewAmountsAndNumericFieldsButKeepAppAndStructure() {
        val sample = "Account 1234 completed operation: 42000 VND at 07/10/2026 ref 8899"
        val rule = GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE)
        val configured = source.copy(rules = listOf(rule))
        val result = transaction("Account 9999 completed operation: 55000 VND at 08/10/2026 ref 7788",configured)
        assertEquals(55000L,result.amount)
        assertEquals(TransactionType.EXPENSE,result.type)
        assertTrue(parse("Account 9999 failed operation: 55000 VND at 08/10/2026 ref 7788",configured) is ParseResult.Failure)
        assertTrue(parse("Account 9999 completed another operation: 55000 VND at 08/10/2026 ref 7788",configured) is ParseResult.Failure)
    }
    @Test fun learnedRulesDoNotOverrideFailuresOrDisagreements() {
        val sample = "Operation complete: 42000 VND"
        val rule = GenericNotificationParser.learn(sample,"42000",TransactionType.EXPENSE)
        val conflict = source.copy(rules = listOf(rule,rule.copy(type = TransactionType.INCOME)))
        assertEquals(ParseStatus.AMBIGUOUS,(parse(sample,conflict) as ParseResult.Failure).status)
        assertThrows(IllegalArgumentException::class.java) { GenericNotificationParser.learn("Credit received 42000 VND","42000",TransactionType.EXPENSE) }
    }
    @Test fun learnedSampleMustIdentifyExactlyOneValidAmount() {
        listOf("Operation 42000 VND balance 42000 VND" to "42000","Operation 50000 VND" to "42000","Operation 12.34 VND" to "12.34").forEach { (sample,amount) ->
            assertThrows(IllegalArgumentException::class.java) { GenericNotificationParser.learn(sample,amount,TransactionType.EXPENSE) }
        }
        assertThrows(IllegalArgumentException::class.java) { GenericNotificationParser.learn("Operation +42000 VND","42000",TransactionType.EXPENSE) }
    }
    @Test fun registryRequiresConfigurationAndKeepsStandardParserFirst() {
        val registry = ParserRegistry()
        assertTrue(registry.parse(input("Payment successful 42000 VND")) is ParseResult.Failure)
        assertTrue(registry.parse(input("Payment successful 42000 VND"),listOf(source)) is ParseResult.Success)
        class StandardParser : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 99
            override fun parse(notification: NotificationInput) = ParseResult.Success(transaction("Payment successful 123 VND").copy(source = source,parserVersion = version))
        }
        val notification = input("Payment successful 42000 VND").copy(source = TransactionSource.TPBANK)
        assertEquals(99,(ParserRegistry(listOf(StandardParser())).parse(notification,listOf(source)) as ParseResult.Success).transaction.parserVersion)
        class InvalidParser : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 1
            override fun parse(notification: NotificationInput) = ParseResult.Failure(ParseStatus.INVALID,"INVALID_STANDARD")
        }
        assertEquals("INVALID_STANDARD",(ParserRegistry(listOf(InvalidParser())).parse(notification,listOf(source)) as ParseResult.Failure).reason)
    }
    @Test fun captureIsOptInAndNotificationUpdatesKeepStableIdentity() {
        assertNull(SourceDetector.detect("test.bank",emptyMap()))
        assertEquals(TransactionSource.GENERIC,SourceDetector.detect("test.bank",emptyMap(),listOf(source)))
        assertNull(SourceDetector.detect("test.bank",emptyMap(),listOf(source.copy(enabled = false))))
        assertEquals(TransactionSource.VIB,SourceDetector.detect("test.bank",mapOf(TransactionSource.VIB to "test.bank"),listOf(source)))
        val notification = input("Payment successful 42000 VND")
        val parsed = transaction(notification.rawText)
        assertEquals(TransactionFingerprint.transaction(parsed,notification),TransactionFingerprint.transaction(parsed.copy(transactionTime = parsed.transactionTime.plusSeconds(30)),notification.copy(receivedAt = notification.receivedAt.plusSeconds(30))))
        assertNotEquals(TransactionFingerprint.transaction(parsed,notification),TransactionFingerprint.transaction(parsed,notification.copy(postTime = 2000)))
        val fallback = parsed.copy(source = TransactionSource.VIB)
        assertEquals(TransactionFingerprint.transaction(fallback,notification),TransactionFingerprint.transaction(fallback.copy(transactionTime = fallback.transactionTime.plusSeconds(30)),notification))
    }
}
