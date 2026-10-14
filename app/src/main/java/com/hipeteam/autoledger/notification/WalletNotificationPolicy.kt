package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.parser.GenericNotificationParser
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.SourcePurpose
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.AccountType

/** Filters intake only; debit evidence does not authorize an inferred booking. */
object WalletNotificationPolicy {
    private val debit = Regex("\\b(?:da (?:thanh toan|chuyen|tru|chi)|thanh toan|chuyen (?:den|tien.*thanh cong)|(?:bi|da) tru|ghi no|payment successful|paid|debited|sent)\\b")
    private val completed = Regex("\\b(?:da thanh toan|thanh toan thanh cong|payment successful|paid)\\b")
    private val promotion = Regex("khuyen mai|uu dai|voucher|coupon|discount|offer|giam gia")
    private val rejected = Regex("chua |can thanh toan|khong thanh cong|that bai|unpaid|not paid|not sent|not debited|unsuccessful|cancelled|canceled|failed|pending|yeu cau|request|nhac nho|reminder|hay thanh toan|vui long|hoan tien|refund|nhan tien|nhan tu|received|cashback")
    private val failedPayment = Regex("chua |can thanh toan|khong thanh cong|that bai|unpaid|not paid|not sent|not debited|unsuccessful|cancelled|canceled|failed|pending")
    fun accepts(input: NotificationInput,sources: List<ExtendedSource>): Boolean {
        val wallet = input.source == TransactionSource.MOMO || sources.any {
            it.enabled && it.packageName == input.packageName && it.accountType == AccountType.WALLET && it.purpose == SourcePurpose.FINANCIAL
        }
        if(!wallet) return true
        if(input.groupSummary || !CapturePolicy.mayStore(input)) return false
        val learnedDebit = sources.filter { it.enabled && it.packageName == input.packageName &&
            it.accountType == AccountType.WALLET && it.purpose == SourcePurpose.FINANCIAL && it.rules.isNotEmpty() }
            .any { source ->
                val parsed = GenericNotificationParser.parse(input,source)
                parsed is com.hipeteam.autoledger.parser.ParseResult.Success &&
                    parsed.transaction.direction == com.hipeteam.autoledger.transaction.model.Direction.DEBIT
            }
        if(!MonetaryEvidence.hasAmount(input) && !learnedDebit) return false
        val text = GenericNotificationParser.normalize(input.rawText)
        if(failedPayment.containsMatchIn(text)) return false
        if(learnedDebit) return true
        // Preserve completed debit evidence with reward/recipient notes for parsing or review.
        if(completed.containsMatchIn(text) && OrderNotificationPolicy.isRelevant(input)) return true
        return !rejected.containsMatchIn(text) && debit.containsMatchIn(text) && !promotion.containsMatchIn(text)
    }
}
