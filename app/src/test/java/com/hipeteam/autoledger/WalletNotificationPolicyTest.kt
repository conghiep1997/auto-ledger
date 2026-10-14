package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.model.AccountType
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class WalletNotificationPolicyTest {
    private val wallet = ExtendedSource("vn.wallet.app","Wallet",accountType = AccountType.WALLET)
    private fun input(text: String) = NotificationInput(wallet.packageName,"key",1,Instant.EPOCH,TransactionSource.GENERIC,text = text)
    @Test fun learnedUnsignedDebitSurvivesIntakeWithoutAllowingFailedPayments() {
        val rule = com.hipeteam.autoledger.parser.GenericNotificationParser.learn("Paid 50000","50000",com.hipeteam.autoledger.transaction.model.TransactionType.EXPENSE)
        val learned = wallet.copy(rules = listOf(rule))
        assertTrue(WalletNotificationPolicy.accepts(input("Paid 60000"),listOf(learned)))
        assertFalse(WalletNotificationPolicy.accepts(input("Paid 60000"),listOf(wallet)))
        assertFalse(WalletNotificationPolicy.accepts(input("Not paid 60000"),listOf(learned)))
        assertFalse(WalletNotificationPolicy.accepts(input("Paid 60000").copy(source = TransactionSource.MOMO),listOf(learned.copy(enabled = false))))
    }
    @Test fun keepsDebitEvidenceForReview() {
        listOf("Payment successful VND 42000", "Da thanh toan 50.000 VND", "Chuyen den An 50.000 VND", "Da thanh toan -50.000").forEach {
            assertTrue(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
    }
    @Test fun dropsDebitWordsWithoutAnAmount() {
        listOf("Thanh toan cho cua hang", "Payment successful", "Paid; reference 123456", "Paid; balance 50.000 VND").forEach {
            assertFalse(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
    }
    @Test fun dropsPromotionsCreditsRemindersAndFailedPayments() {
        listOf("Voucher 50.000 VND", "Received VND 42000", "Hay thanh toan 50.000 VND", "Payment failed VND 42000", "Refund VND 42000", "Balance VND 42000", "Chua thanh toan 50.000 VND").forEach {
            assertFalse(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
    }
    @Test fun completedPaymentsMayMentionAnAppliedVoucher() {
        assertTrue(WalletNotificationPolicy.accepts(input("Payment successful VND 42000; voucher used"),listOf(wallet)))
        assertTrue(WalletNotificationPolicy.accepts(input("Da thanh toan 50.000 VND; uu dai da ap dung"),listOf(wallet)))
        assertFalse(WalletNotificationPolicy.accepts(input("Voucher 50.000 VND khi thanh toan"),listOf(wallet)))
    }
    @Test fun debitWordsMustNotMatchInsideOtherWordsOrNegativeStates() {
        listOf("Unpaid VND 42000", "A present worth VND 42000", "Not paid VND 42000", "Not sent VND 42000", "Can thanh toan 50.000 VND").forEach {
            assertFalse(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
        assertFalse(WalletNotificationPolicy.accepts(input("Paid VND 42000").copy(groupSummary = true),listOf(wallet)))
        assertFalse(WalletNotificationPolicy.accepts(input("Paid VND 42000").copy(title = "OTP 123456"),listOf(wallet)))
    }
    @Test fun completedDebitSurvivesRewardAndRecipientNotesWithoutAcceptingFailure() {
        listOf("Payment successful VND 42000; cashback earned VND 1000",
            "Paid VND 42000; recipient received money", "Paid VND 42000; request reference 123").forEach {
            assertTrue(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
        listOf("Cashback received VND 1000", "Payment successful VND 42000; cancelled",
            "Not paid VND 42000; cashback offer").forEach {
            assertFalse(it,WalletNotificationPolicy.accepts(input(it),listOf(wallet)))
        }
    }
    @Test fun leavesBanksAndOrderSourcesUnchanged() {
        assertTrue(WalletNotificationPolicy.accepts(input("Received VND 42000"),listOf(wallet.copy(accountType = AccountType.BANK_ACCOUNT))))
        assertTrue(WalletNotificationPolicy.accepts(input("Order total VND 42000"),listOf(wallet.copy(purpose = SourcePurpose.ORDERS))))
        assertFalse(WalletNotificationPolicy.accepts(input("Voucher VND 42000").copy(source = TransactionSource.MOMO),emptyList()))
    }
}
