package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import com.hipeteam.autoledger.transaction.normalize.ParsingValues
import com.hipeteam.autoledger.data.db.TransactionEntity
import com.hipeteam.autoledger.transaction.transfer.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ParserTest {
    private val registry = ParserRegistry()
    private fun fixture(name: String) = requireNotNull(javaClass.getResource("/fixtures/$name")).readText(Charsets.UTF_8)
    private fun input(source: TransactionSource, text: String, key: String = "n1") = NotificationInput(
        if (source == TransactionSource.MOMO) com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME else "test.package", key, 1, Instant.parse("2026-10-02T12:00:00Z"), source, text = text)
    private fun success(source: TransactionSource, text: String): Transaction = (registry.parse(input(source, text)) as ParseResult.Success).transaction

    @Test fun sourceDetectionRequiresAnExactExplicitPackageMapping() {
        val detector = com.hipeteam.autoledger.source.SourceDetector
        assertNull(detector.detect("test.bank", emptyMap()))
        assertEquals(TransactionSource.TPBANK, detector.detect("test.bank", mapOf(TransactionSource.TPBANK to "test.bank")))
        assertNull(detector.detect("test.bank.fake", mapOf(TransactionSource.TPBANK to "test.bank")))
        assertNull(detector.detect("test.bank", mapOf(TransactionSource.TPBANK to "test.bank", TransactionSource.VIB to "test.bank")))
    }
    @Test fun tpbankIncomeExtractsAllObservedFields() {
        val t = success(TransactionSource.TPBANK, fixture("tpbank/income.txt"))
        assertEquals(500_000L, t.amount)
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(TransactionType.INCOME, t.type)
        assertEquals(Instant.parse("2026-10-02T07:31:00Z"), t.transactionTime)
        assertEquals("xxxx****", t.accountIdentifier)
        assertEquals(7_360_370L, t.balance)
        assertEquals(7_360_370L, t.availableBalance)
        assertEquals("TESTINCOME001", t.transactionId)
        assertEquals("NGUOI GUI MAU", t.counterparty)
        assertEquals(AccountType.BANK_ACCOUNT, t.accountType)
        assertEquals(fixture("tpbank/income.txt"), t.rawText)
    }
    @Test fun tpbankExpense() {
        val t = success(TransactionSource.TPBANK, fixture("tpbank/expense.txt"))
        assertEquals(1_000_000L, t.amount)
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(TransactionType.EXPENSE, t.type)
        assertEquals(Instant.parse("2026-10-02T00:36:00Z"), t.transactionTime)
        assertEquals("RUT TIEN BANG QRC", t.description)
        assertNull(t.counterparty)
    }
    @Test fun vibCard() {
        val t = success(TransactionSource.VIB, fixture("vib/card.txt"))
        assertEquals(AccountType.CREDIT_CARD, t.accountType)
        assertEquals("1234", t.accountIdentifier)
        assertEquals(87_320L, t.amount)
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(Instant.parse("2026-10-02T10:06:00Z"), t.transactionTime)
    }
    @Test fun suppliedRedactedCardExampleHasUnknownLast4RatherThanInventedDigits() {
        val t = success(TransactionSource.VIB, fixture("vib/redacted_card.txt"))
        assertEquals(87_320L, t.amount)
        assertNull(t.accountIdentifier)
    }
    @Test fun statementsNeverCreateTransactions() {
        assertTrue(registry.parse(input(TransactionSource.VIB, fixture("vib/statement.txt"))) is ParseResult.Failure)
        val mixed = fixture("vib/card.txt") + " phát sinh dư nợ kỳ sao kê tháng 10"
        assertTrue(registry.parse(input(TransactionSource.VIB, mixed)) is ParseResult.Failure)
    }
    @Test fun momoObservedActionsIdentifyDirectionWithoutGuessingAmount() {
        val momo = com.hipeteam.autoledger.parser.momo.MoMoParser()
        assertEquals(Direction.DEBIT, momo.observedDirection(fixture("momo/expense.txt")))
        assertEquals(Direction.DEBIT, momo.observedDirection(fixture("momo/payment.txt")))
        assertEquals(Direction.CREDIT, momo.observedDirection(fixture("momo/income.txt")))
        assertNull(momo.observedDirection("Ưu đãi nhận từ cửa hàng"))
    }
    @Test fun momoActionOnlyRemainsAmbiguousEvenWithUnprovenCurrencyNumbers() {
        for (name in listOf("income", "expense", "payment")) {
            val result = registry.parse(input(TransactionSource.MOMO, fixture("momo/$name.txt"))) as ParseResult.Failure
            assertEquals(ParseStatus.AMBIGUOUS, result.status)
        }
        assertTrue(registry.parse(input(TransactionSource.MOMO, "Chuyển đến A\nSố dư 500.000?")) is ParseResult.Failure)
    }
    @Test fun malformedAmountsDatesDuplicateFieldsAndMissingFieldsFailSafely() {
        val original = fixture("tpbank/income.txt")
        for (text in listOf(original.replace("+500.000", "+50.00"), original.replace("+500.000", "+0"),
            original.replace("+500.000", "+999999999999999999999999"), original.replace("02/10/26", "31/02/26"),
            original.replace("14:31", "25:31"), original + "\nPS:+100VND", original.replace("SO GD: TESTINCOME001", ""))) {
            assertTrue(text, registry.parse(input(TransactionSource.TPBANK, text)) is ParseResult.Failure)
        }
    }
    @Test fun amountGroupingRejectsFractionsAndOverflow() {
        assertEquals(87_320L, ParsingValues.vnd("87,320"))
        assertEquals(1_000_000L, ParsingValues.vnd("1.000.000"))
        for (text in listOf("1,23", "1.000,000", "-1", "0", "9223372036854775808")) assertNull(ParsingValues.vnd(text))
    }
    @Test fun unrelatedAndGroupNotificationsFailSafely() {
        assertTrue(registry.parse(input(TransactionSource.UNKNOWN, fixture("tpbank/income.txt"))) is ParseResult.Failure)
        assertTrue(registry.parse(input(TransactionSource.TPBANK, "Khuyến mãi 500.000 VND")) is ParseResult.Failure)
        assertTrue(registry.parse(input(TransactionSource.TPBANK, fixture("tpbank/income.txt")).copy(groupSummary = true)) is ParseResult.Failure)
    }
    @Test fun notificationBodyDoesNotDuplicateExpandedText() {
        val raw = fixture("tpbank/income.txt")
        val n = input(TransactionSource.TPBANK, "PS:+500.000VND").copy(bigText = raw, title = "TPBank")
        assertEquals(1, Regex("PS:").findAll(n.rawText).count())
        assertTrue(registry.parse(n) is ParseResult.Success)
    }
    @Test fun notificationUpdatesPreserveTransactionIdentity() {
        val text = fixture("vib/card.txt")
        val t = success(TransactionSource.VIB, text)
        val a = input(TransactionSource.VIB, text)
        val update = a.copy(bigText = text + " Hạn mức khả dụng thay đổi")
        assertEquals(TransactionFingerprint.transaction(t, a), TransactionFingerprint.transaction(t, update))
        assertNotEquals(TransactionFingerprint.raw(a), TransactionFingerprint.raw(update))
        // A reused key at a new posting time is NOT proof of a duplicate financial event.
        assertNotEquals(TransactionFingerprint.transaction(t, a), TransactionFingerprint.transaction(t, a.copy(postTime = 2)))
    }
    @Test fun authenticationContentIsNeverStored() {
        assertFalse(com.hipeteam.autoledger.notification.CapturePolicy.mayStore(input(TransactionSource.TPBANK, "Mã OTP: [synthetic]")))
        assertFalse(com.hipeteam.autoledger.notification.CapturePolicy.mayStore(
            input(TransactionSource.TPBANK, "Mã OTP: [synthetic]").copy(bigText = fixture("tpbank/income.txt"))))
        assertTrue(com.hipeteam.autoledger.notification.CapturePolicy.mayStore(input(TransactionSource.TPBANK, fixture("tpbank/income.txt"))))
    }
    @Test fun referenceIdentityDedupesButEqualIndependentNotificationsSurvive() {
        val text = fixture("tpbank/income.txt")
        val t = success(TransactionSource.TPBANK, text)
        val a = input(TransactionSource.TPBANK, text, "a")
        val b = a.copy(notificationKey = "b", postTime = 2)
        assertEquals(TransactionFingerprint.transaction(t, a), TransactionFingerprint.transaction(t, b))
        assertNotEquals(TransactionFingerprint.raw(a), TransactionFingerprint.raw(b))
        val vib = success(TransactionSource.VIB, fixture("vib/card.txt"))
        assertNotEquals(TransactionFingerprint.transaction(vib, a), TransactionFingerprint.transaction(vib, b))
        assertNotEquals(TransactionFingerprint.transaction(t, a), TransactionFingerprint.transaction(t.copy(transactionId = "OTHER"), a))
    }
    @Test fun syntheticCrossSourceTransferRequiresConfirmationAndRetainsBothLegs() {
        // Synthetic common-model fixtures: NOT a claimed observed MoMo notification layout.
        val t = success(TransactionSource.TPBANK, fixture("tpbank/expense.txt"))
        val a = TransactionEntity.from(t, "a").copy(id = 1)
        val b = TransactionEntity.from(t.copy(source = TransactionSource.MOMO, direction = Direction.CREDIT,
            transactionTime = t.transactionTime.plusSeconds(60), description = "Nhận từ tài khoản của tôi"), "b").copy(id = 2)
        assertEquals(RelationKind.INTERNAL_TRANSFER, InternalTransferMatcher.candidate(a.summary(), b.summary())?.kind)
        assertEquals("EXPENSE", a.effectiveType())
        assertEquals("INCOME", b.effectiveType())
        assertNull(InternalTransferMatcher.candidate(a.summary(), b.copy(amount = 1).summary()))
        assertNull(InternalTransferMatcher.candidate(a.summary(), b.copy(transactionTime = a.transactionTime + 121_000).summary()))
        assertTrue(InternalTransferMatcher.suggestions(listOf(a.summary(), b.summary()), setOf(1)).isEmpty())
    }
    @Test fun sameDirectionCrossSourceDuplicateNeedsReferenceEvidence() {
        val t = success(TransactionSource.TPBANK, fixture("tpbank/income.txt"))
        val a = TransactionEntity.from(t, "a").copy(id = 1)
        val b = TransactionEntity.from(t.copy(source = TransactionSource.MOMO), "b").copy(id = 2)
        assertEquals(RelationKind.DUPLICATE_EVIDENCE, InternalTransferMatcher.candidate(a.summary(), b.summary())?.kind)
        assertNull(InternalTransferMatcher.candidate(a.summary(), b.copy(transactionId = null).summary()))
    }
}

