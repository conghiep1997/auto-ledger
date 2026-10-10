package com.hipeteam.autoledger.data.db

import androidx.room.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.Transaction
import java.time.Instant

/** Transfer picker rows exclude raw evidence and fields used only when editing. */
data class TransferChoice(
    val id: Long, val source: String, val amount: Long, val transactionTime: Long,
    val description: String?, val accountIdentifier: String?,
)

data class AccountOverview(val source: String,val accountIdentifier: String?,val count: Long) {
    val key: String get() = "$source|${accountIdentifier.orEmpty()}"
}

/** Bounded display text; full notification evidence is fetched only when opened. */
data class RawNotificationPreview(
    val id: Long, val packageName: String, val source: String, val postTime: Long,
    val title: String?, val preview: String, val parseStatus: String, val reason: String?,
    val groupSummary: Boolean,
)

data class CaptureHealth(val stored: Long, val pending: Long, val failed: Long,
    val review: Long, val lastReceivedAt: Long?)

@Entity(tableName = "raw_notifications", indices = [Index(value = ["deliveryIdentity"], unique = true), Index("parseStatus"), Index("receivedAt"), Index(value = ["reviewState", "parseStatus"]), Index(value = ["packageName", "id"])])
data class RawNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryIdentity: String,
    val packageName: String, val notificationKey: String, val postTime: Long,
    val receivedAt: Long, val source: String, val title: String?, val text: String?,
    val bigText: String?, val subText: String?, val textLines: String,
    val groupKey: String?, val groupSummary: Boolean, val rawText: String,
    val parseStatus: String = "PENDING", val reason: String? = null,
    val parserVersion: Int? = null, val attemptedAt: Long? = null, val attempts: Int = 0,
    @ColumnInfo(defaultValue = "'OPEN'") val reviewState: String = "OPEN",
) {
    fun sample() = com.hipeteam.autoledger.notification.NotificationSample(
        packageName, title, text, bigText, subText, Instant.ofEpochMilli(postTime),
    )
    fun input() = NotificationInput(packageName, notificationKey, postTime, Instant.ofEpochMilli(receivedAt),
        TransactionSource.valueOf(source), title, text, bigText, subText,
        if (textLines.isEmpty()) emptyList() else textLines.split("\n"), groupKey, groupSummary)
}

@Entity(tableName = "transactions", indices = [Index(value = ["identity"], unique = true), Index("transactionTime"), Index(value = ["source", "accountIdentifier"]), Index("category"), Index(value = ["manualEventIdentity"], unique = true), Index("sourcePackage")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val identity: String, val source: String, val accountType: String, val accountIdentifier: String?,
    val transactionTime: Long, val direction: String, val amount: Long, val currency: String,
    val balance: Long?, val availableBalance: Long?, val description: String?, val counterparty: String?,
    val transactionId: String?, val category: String?, val rawText: String, val parserVersion: Int,
    val createdAt: Long, val updatedAt: Long, val timestampOrigin: String, val parsedType: String,
    val typeOverride: String? = null, val categoryOverride: String? = null, val descriptionOverride: String? = null,
    val status: String = "ACTIVE",
    val parsedCategory: String? = null,
    @ColumnInfo(defaultValue = "'PARSER'") val entryOrigin: String = "PARSER",
    val manualEventIdentity: String? = null,
    val sourcePackage: String? = null,
    @ColumnInfo(defaultValue = "'CONFIRMED'") val bookingState: String = "CONFIRMED",
) {
    fun effectiveType() = typeOverride ?: parsedType
    fun summary() = com.hipeteam.autoledger.transaction.model.TransactionSummary(
        id, source, accountType, accountIdentifier, transactionTime, direction, amount, currency,
        descriptionOverride ?: description, transactionId, categoryOverride ?: category, effectiveType(), status,
        bookingState = bookingState,
    )
    companion object {
        fun from(t: Transaction, identity: String) = TransactionEntity(identity = identity, source = t.source.name,
            accountType = t.accountType.name, accountIdentifier = t.accountIdentifier,
            transactionTime = t.transactionTime.toEpochMilli(), direction = t.direction.name, amount = t.amount,
            currency = t.currency, balance = t.balance, availableBalance = t.availableBalance,
            description = t.description, counterparty = t.counterparty, transactionId = t.transactionId,
            category = t.category, rawText = t.rawText, parserVersion = t.parserVersion,
            createdAt = t.createdAt.toEpochMilli(), updatedAt = t.createdAt.toEpochMilli(),
            timestampOrigin = t.timestampOrigin.name, parsedType = t.type.name, parsedCategory = t.category)
    }
}

@Entity(tableName = "transaction_raw_links", primaryKeys = ["rawId"], foreignKeys = [
    ForeignKey(entity = RawNotificationEntity::class, parentColumns = ["id"], childColumns = ["rawId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("transactionId")])
data class TransactionRawLink(val rawId: Long, val transactionId: Long)

// A membership row provides a DB-enforced unique constraint across BOTH sides of a relation.
@Entity(tableName = "transfer_links", foreignKeys = [ForeignKey(entity = TransactionEntity::class,
    parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE)], indices = [Index("pairId")])
data class TransferLink(@PrimaryKey val transactionId: Long, val pairId: String, val kind: String,
    val confirmedAt: Long, val previousStatus: String)
