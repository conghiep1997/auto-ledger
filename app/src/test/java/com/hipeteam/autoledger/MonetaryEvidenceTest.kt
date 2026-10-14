package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MonetaryEvidenceTest {
    private fun input(text: String) = NotificationInput("test.bank","key",1,Instant.EPOCH,TransactionSource.GENERIC,text = text)
    @Test fun keepsSignedAmountsAndCurrencyAmountsWithoutSigns() {
        listOf("PS: +50.000", "Phat sinh -35,500 đ", "Received + 50000 VND", "Giao dich 50.000 VND", "Payment VND 42000", "Payment USD 42000", "Paid 12.50 USD", "Paid 50,00 VND").forEach {
            assertTrue(it,MonetaryEvidence.hasAmount(input(it)))
        }
    }
    @Test fun rejectsWordsReferencesBareSignsAndBalances() {
        listOf("Thanh toan cho cua hang", "Payment successful", "Reference 123456", "Giao dich +/-", "Balance 50.000 VND", "So du: +50.000", "Paid 0 VND").forEach {
            assertFalse(it,MonetaryEvidence.hasAmount(input(it)))
        }
        assertFalse(MonetaryEvidence.hasAmount(input("Paid -50000").copy(groupSummary = true)))
    }
}
