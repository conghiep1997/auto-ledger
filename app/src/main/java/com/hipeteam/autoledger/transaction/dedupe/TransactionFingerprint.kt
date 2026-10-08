package com.hipeteam.autoledger.transaction.dedupe

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.transaction.model.Transaction
import java.security.MessageDigest

object TransactionFingerprint {
    private const val HEX = "0123456789abcdef"
    fun hash(vararg fields: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fields.forEach { field ->
            digest.update("${field.length}:".toByteArray(Charsets.US_ASCII))
            digest.update(field.toByteArray(Charsets.UTF_8))
        }
        return buildString(64) {
            digest.digest().forEach { byte ->
                val value = byte.toInt() and 0xff
                append(HEX[value ushr 4]); append(HEX[value and 15])
            }
        }
    }
    fun raw(input: NotificationInput): String = hash(input.packageName, input.notificationKey, input.postTime.toString(),
        input.source.name, input.title.orEmpty(), input.text.orEmpty(), input.bigText.orEmpty(), input.subText.orEmpty(),
        input.textLines.joinToString("\n"), input.groupSummary.toString())
    // No fuzzy monetary fingerprint is unique. Explicit references are scoped by source/account.
    fun transaction(value: Transaction, input: NotificationInput): String = if(value.source == com.hipeteam.autoledger.source.TransactionSource.GENERIC ||
        value.accountIdentifier == input.packageName && value.timestampOrigin == com.hipeteam.autoledger.transaction.model.TimestampOrigin.RECEIVED_FALLBACK)
        hash(value.source.name,input.packageName,input.notificationKey,input.postTime.toString()) else value.transactionId?.let {
        hash(value.source.name, value.accountIdentifier.orEmpty(), it)
    } ?: hash(value.source.name, input.packageName, input.notificationKey, input.postTime.toString(), value.accountIdentifier.orEmpty(), value.transactionTime.toString(), value.direction.name)
}
