package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.transfer.InternalTransferMatcher
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.CancellationException
import java.time.Instant

class ReviewRegressionTest {
    @Test(expected = CancellationException::class)
    fun cancellationIsNotRecordedAsAnInvalidNotification() {
        val parser = object : TransactionParser {
            override val source = TransactionSource.TPBANK
            override val version = 1
            override fun parse(notification: NotificationInput): ParseResult = throw CancellationException()
        }
        ParserRegistry(listOf(parser)).parse(NotificationInput("test.package", "key", 1, Instant.now(), TransactionSource.TPBANK))
    }
    @Test fun suggestionCountIsBoundedAndConfirmedRecordsAreExcluded() {
        val template = TransactionSummary(1, "TPBANK", "BANK_ACCOUNT", "****", 1, "DEBIT", 100, "VND", "chuyen tien", null, null, "EXPENSE", "ACTIVE")
        val bank = (1L..100).map { template.copy(id = it) }
        val wallet = (101L..200).map { template.copy(id = it, source = "MOMO", direction = "CREDIT", type = "INCOME") }
        assertEquals(50, InternalTransferMatcher.suggestions(bank + wallet, emptySet()).size)
        assertTrue(InternalTransferMatcher.suggestions((bank + wallet).map { it.copy(relationKind = "INTERNAL_TRANSFER") }, emptySet()).isEmpty())
    }
    @Test fun hashingPreservesFieldBoundariesAndUtf8() {
        assertNotEquals(TransactionFingerprint.hash("a", "bc"), TransactionFingerprint.hash("ab", "c"))
        assertEquals(TransactionFingerprint.hash("Nhận từ", "A"), TransactionFingerprint.hash("Nhận từ", "A"))
        assertEquals(64, TransactionFingerprint.hash("Nhận từ").length)
    }
    @Test(expected = ArithmeticException::class)
    fun accountingDoesNotSilentlyOverflow() {
        val t = TransactionSummary(1, "TPBANK", "BANK_ACCOUNT", "****", 1, "CREDIT", Long.MAX_VALUE, "VND", null, null, null, "INCOME", "ACTIVE")
        AccountingTotals.from(listOf(t, t.copy(id = 2)))
    }

    @Test fun sameBankDistinctAccountsCanBeSuggestedWithoutMergingTheirLegs() {
        val debit = TransactionSummary(1, "TPBANK", "BANK_ACCOUNT", "****1111", 1, "DEBIT", 100, "VND", "chuyen tien", null, null, "EXPENSE", "ACTIVE")
        val credit = debit.copy(id = 2, accountIdentifier = "****2222", direction = "CREDIT", type = "INCOME")
        assertNotNull(InternalTransferMatcher.candidate(debit, credit))
        assertNull(InternalTransferMatcher.candidate(debit, credit.copy(accountIdentifier = debit.accountIdentifier)))
        assertNull(InternalTransferMatcher.candidate(debit, credit.copy(accountIdentifier = null)))
    }

    @Test fun transferTimeWindowRejectsOverflowAndIncludesExactBoundary() {
        val debit = TransactionSummary(1,"TPBANK","BANK_ACCOUNT","****1111",Long.MIN_VALUE,
            "DEBIT",100,"VND","chuyen tien",null,null,"EXPENSE","ACTIVE")
        val credit = debit.copy(id = 2,source = "MOMO",direction = "CREDIT",type = "INCOME",transactionTime = Long.MAX_VALUE)
        assertNull(InternalTransferMatcher.candidate(debit,credit))
        assertNull(InternalTransferMatcher.candidate(credit,debit))
        assertTrue(InternalTransferMatcher.suggestions(listOf(debit,credit),emptySet()).isEmpty())
        assertNotNull(InternalTransferMatcher.candidate(debit,credit.copy(transactionTime = Long.MIN_VALUE + 120_000)))
        assertNull(InternalTransferMatcher.candidate(debit,credit.copy(transactionTime = Long.MIN_VALUE + 120_001)))
        assertNotNull(InternalTransferMatcher.candidate(debit.copy(transactionTime = Long.MAX_VALUE - 120_000),credit))
    }
}
