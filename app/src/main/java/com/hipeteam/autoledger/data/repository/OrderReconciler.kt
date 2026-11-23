package com.hipeteam.autoledger.data.repository

import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.db.LedgerDao
import com.hipeteam.autoledger.data.db.TransactionEntity
import com.hipeteam.autoledger.data.db.TransactionRawLink
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.diagnostics.DiagnosticEvent
import com.hipeteam.autoledger.notification.OrderNotificationPolicy
import com.hipeteam.autoledger.parser.GenericNotificationParser
import com.hipeteam.autoledger.parser.ParseResult
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.SourcePurpose
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

internal class OrderReconciler(
    private val db: AutoLedgerDatabase,
    private val dao: LedgerDao,
    private val processing: Mutex,
    private val captureEpoch: () -> Long,
    private val extendedSources: suspend () -> List<ExtendedSource>,
    private val hasIdentityConflict: suspend (TransactionEntity?, TransactionEntity?, TransactionEntity) -> Boolean,
    private val orderDecisionWindowMs: Long = 15_000L,
    private val onOrderFailure: (Exception) -> Unit = {},
) {
    companion object {
        private const val ORDER_MATCH_WINDOW_MS = 15_000L
        private const val ORDER_LATE_MATCH_WINDOW_MS = 5 * 60_000L
    }

    internal enum class OrderMatch { MATCHED, AMBIGUOUS, NO_MATCH, INELIGIBLE }

    private val orderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val orderJobs = ConcurrentHashMap<Long, Job>()
    private val mutableOrderDecisionFailed = MutableStateFlow(false)
    val orderDecisionFailed: StateFlow<Boolean> = mutableOrderDecisionFailed.asStateFlow()

    /** Links a unique pair; ambiguity must also stop the delayed booking decision. */
    suspend fun reconcileOrderNotification(
        rawId: Long,
        source: ExtendedSource,
        configuration: List<ExtendedSource>,
        windowMs: Long = ORDER_MATCH_WINDOW_MS,
        scheduleDecision: Boolean = true,
    ): OrderMatch {
        val raw = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return OrderMatch.INELIGIBLE
        val preview = GenericNotificationParser.parse(
            raw.input(),
            source.copy(purpose = SourcePurpose.FINANCIAL, rules = emptyList()),
        ) as? ParseResult.Success ?: return OrderMatch.INELIGIBLE
        val anchor = raw.receivedAt
        val start = (anchor - windowMs).coerceAtLeast(0L)
        val end = (anchor + windowMs).coerceAtMost(253402300799999L)
        val transactions = dao.orderPaymentTransactions(
            preview.transaction.amount,
            preview.transaction.currency,
            preview.transaction.direction.name,
            start,
            end,
        ).filter { transaction ->
            transaction.source != "GENERIC" || dao.evidenceRecords(transaction.id).any { evidence ->
                configuration.any { it.enabled && it.purpose == SourcePurpose.FINANCIAL && it.packageName == evidence.packageName }
            }
        }
        if (transactions.size > 1) return OrderMatch.AMBIGUOUS
        val nearby = dao.nearbyOpenNotifications(start, end)
        val otherOrderCandidates = nearby.filter { candidate ->
            val candidateSource = configuration.singleOrNull { it.enabled && it.purpose == SourcePurpose.ORDERS && it.packageName == candidate.packageName }
            candidate.id != raw.id && candidateSource != null &&
                (GenericNotificationParser.parse(
                    candidate.input(),
                    candidateSource.copy(purpose = SourcePurpose.FINANCIAL, rules = emptyList()),
                ) as? ParseResult.Success)?.transaction?.let {
                    it.amount == preview.transaction.amount && it.currency == preview.transaction.currency && it.direction == preview.transaction.direction
                } == true
        }
        if (otherOrderCandidates.isNotEmpty()) return OrderMatch.AMBIGUOUS
        if (transactions.isEmpty()) {
            if (scheduleDecision) scheduleOrderDecision(rawId)
            return OrderMatch.NO_MATCH
        }
        db.withTransaction {
            val latest = dao.raw(rawId) ?: return@withTransaction
            if (latest.reviewState != "OPEN" || latest.reason != "ORDER_REQUIRES_REVIEW" || dao.linkedTransaction(rawId) != null) return@withTransaction
            dao.linkRaw(TransactionRawLink(rawId, transactions.single().id))
            dao.updateRaw(
                latest.copy(
                    reviewState = "CONFIRMED",
                    reason = if (windowMs == ORDER_MATCH_WINDOW_MS) "ORDER_MATCHED_BANK" else "ORDER_MATCHED_LATE_BANK",
                ),
            )
        }
        if (scheduleDecision) orderJobs.remove(rawId)?.cancel()
        return OrderMatch.MATCHED
    }

    private fun scheduleOrderDecision(rawId: Long) {
        val decisionEpoch = captureEpoch()
        val job = orderScope.launch(start = CoroutineStart.LAZY) {
            try {
                val raw = dao.raw(rawId) ?: return@launch
                val remaining = (raw.receivedAt + orderDecisionWindowMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (remaining > 0) delay(remaining)
                processing.withLock {
                    if (decisionEpoch != captureEpoch()) return@withLock
                    val current = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return@withLock
                    val configuration = extendedSources()
                    val activeSource = configuration.singleOrNull { it.enabled && it.purpose == SourcePurpose.ORDERS && it.packageName == current.packageName }
                        ?: return@withLock
                    if (reconcileOrderNotification(
                            rawId,
                            activeSource,
                            configuration,
                            windowMs = ORDER_LATE_MATCH_WINDOW_MS,
                            scheduleDecision = false,
                        ) != OrderMatch.NO_MATCH
                    ) return@withLock
                    val latest = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return@withLock
                    val preview = GenericNotificationParser.parse(
                        latest.input(),
                        activeSource.copy(purpose = SourcePurpose.FINANCIAL, rules = emptyList()),
                    ) as? ParseResult.Success ?: return@withLock
                    db.withTransaction {
                        val stillOpen = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" }
                            ?: return@withTransaction
                        if (dao.linkedTransaction(rawId) != null) return@withTransaction
                        val input = stillOpen.input()
                        val identity = TransactionFingerprint.transaction(preview.transaction, input)
                        val existing = dao.byIdentity(identity)
                        val transaction = TransactionEntity.from(preview.transaction, existing?.identity ?: identity).copy(
                            id = existing?.id ?: 0,
                            sourcePackage = stillOpen.packageName,
                            typeOverride = existing?.typeOverride,
                            categoryOverride = existing?.categoryOverride,
                            descriptionOverride = existing?.descriptionOverride,
                            status = existing?.status ?: "ACTIVE",
                            bookingState = existing?.bookingState ?: "PROVISIONAL",
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        )
                        if (hasIdentityConflict(dao.linkedTransaction(rawId), existing, transaction)) return@withTransaction
                        val transactionId = if (existing == null) dao.insertTransaction(transaction) else {
                            dao.updateTransaction(transaction.copy(updatedAt = System.currentTimeMillis())); existing.id
                        }
                        dao.linkRaw(TransactionRawLink(rawId, transactionId))
                        dao.updateRaw(stillOpen.copy(reviewState = "CONFIRMED", parseStatus = "PARSED", reason = "ORDER_AUTO_RECORDED"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the open Room record so recovery can retry the decision.
                orderJobs.remove(rawId, currentCoroutineContext()[Job])
                mutableOrderDecisionFailed.value = true
                CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, error = e)
                onOrderFailure(e)
            }
        }
        if (orderJobs.putIfAbsent(rawId, job) == null) {
            job.invokeOnCompletion { orderJobs.remove(rawId, job) }
            job.start()
        } else job.cancel()
    }

    /** Called under processing so no new decision can register during invalidation. */
    fun cancelOrderDecisions() {
        orderJobs.values.forEach { it.cancel() }
        orderJobs.clear()
        mutableOrderDecisionFailed.value = false
    }

    suspend fun reconcileNearbyOrders(transaction: TransactionEntity, configuration: List<ExtendedSource>) {
        if (transaction.source !in setOf("TPBANK", "VIB", "MOMO", "GENERIC") || transaction.entryOrigin != "PARSER") return
        val anchor = transaction.transactionTime
        val start = (anchor - ORDER_MATCH_WINDOW_MS).coerceAtLeast(0L)
        val end = (anchor + ORDER_MATCH_WINDOW_MS).coerceAtMost(253402300799999L)
        dao.nearbyOpenNotifications(start, end).forEach { raw ->
            val source = configuration.singleOrNull {
                it.enabled && it.packageName == raw.packageName && it.purpose == SourcePurpose.ORDERS
            } ?: return@forEach
            reconcileOrderNotification(raw.id, source, configuration)
        }
        reconcileLateAutoRecordedOrders(transaction, configuration)
    }

    /** Replaces a provisional order-only row when matching bank evidence arrives after auto-booking. */
    private suspend fun reconcileLateAutoRecordedOrders(
        bankTransaction: TransactionEntity,
        configuration: List<ExtendedSource>,
    ) {
        val start = (bankTransaction.transactionTime - ORDER_LATE_MATCH_WINDOW_MS).coerceAtLeast(0L)
        val end = (bankTransaction.transactionTime + ORDER_LATE_MATCH_WINDOW_MS).coerceAtMost(253402300799999L)
        val candidates = dao.autoRecordedOrderTransactions(
            bankTransaction.amount,
            bankTransaction.currency,
            bankTransaction.direction,
            start,
            end,
        ).filter { orderTransaction ->
            dao.evidence(orderTransaction.id).any { link ->
                val orderRaw = dao.raw(link.rawId)
                orderRaw?.reason == "ORDER_AUTO_RECORDED" && configuration.any {
                    it.enabled && it.packageName == orderRaw.packageName && it.purpose == SourcePurpose.ORDERS
                }
            }
        }
        if (candidates.size != 1 || candidates.single().id == bankTransaction.id) return
        // An unbooked order is also a possible owner of this payment. Do not delete
        // a provisional row until the pair is unique across both order states.
        val competingOpenOrder = dao.nearbyOpenNotifications(start, end).any { raw ->
            if (raw.reason != "ORDER_REQUIRES_REVIEW") return@any false
            val source = configuration.singleOrNull {
                it.enabled && it.purpose == SourcePurpose.ORDERS && it.packageName == raw.packageName
            } ?: return@any false
            val preview = GenericNotificationParser.parse(
                raw.input(),
                source.copy(purpose = SourcePurpose.FINANCIAL, rules = emptyList()),
            ) as? ParseResult.Success ?: return@any false
            preview.transaction.amount == bankTransaction.amount && preview.transaction.currency == bankTransaction.currency &&
                preview.transaction.direction.name == bankTransaction.direction
        }
        if (competingOpenOrder) return
        val orderTransaction = candidates.single()
        val orderEvidence = dao.evidence(orderTransaction.id)
        if (orderEvidence.size != 1) return
        val orderRaw = dao.raw(orderEvidence.single().rawId)
            ?.takeIf { it.reviewState == "CONFIRMED" && it.reason == "ORDER_AUTO_RECORDED" }
            ?: return
        db.withTransaction {
            val latestBank = dao.transaction(bankTransaction.id)?.takeIf { it.status == "ACTIVE" } ?: return@withTransaction
            if (dao.membership(latestBank.id) != null || dao.evidenceRecords(latestBank.id).any {
                    it.reason in setOf("ORDER_MATCHED_BANK", "ORDER_MATCHED_LATE_BANK")
                }
            ) return@withTransaction
            val latestOrder = dao.transaction(orderTransaction.id) ?: return@withTransaction
            if (latestOrder.entryOrigin != "PARSER" || latestOrder.status != "ACTIVE" || dao.paymentOccurrence(latestOrder.id) != null || latestOrder.typeOverride != null ||
                latestOrder.categoryOverride != null || latestOrder.descriptionOverride != null || dao.membership(latestOrder.id) != null ||
                dao.evidence(latestOrder.id).singleOrNull()?.rawId != orderRaw.id
            ) return@withTransaction
            val latestRaw = dao.raw(orderRaw.id)?.takeIf { it.reason == "ORDER_AUTO_RECORDED" && dao.linkedTransaction(it.id)?.id == latestOrder.id }
                ?: return@withTransaction
            dao.linkRaw(TransactionRawLink(latestRaw.id, latestBank.id))
            dao.updateRaw(latestRaw.copy(reason = "ORDER_MATCHED_LATE_BANK"))
            dao.deleteTransaction(latestOrder)
        }
    }

    suspend fun resumeOpenOrderNotifications(userReopenedPrefix: String) = processing.withLock {
        val configuration = extendedSources()
        dao.openOrderNotifications().forEach { raw ->
            val source = configuration.singleOrNull { it.enabled && it.packageName == raw.packageName && it.purpose == SourcePurpose.ORDERS }
                ?: return@forEach
            if (raw.reason?.startsWith(userReopenedPrefix) != true &&
                !OrderNotificationPolicy.isRelevant(raw.input()) &&
                dao.linkedTransaction(raw.id) == null &&
                dao.manualLineage(raw.packageName, raw.notificationKey, raw.postTime) == null
            ) {
                dao.updateRaw(raw.copy(reviewState = "DISMISSED", parseStatus = "UNSUPPORTED", reason = "ORDER_NO_MONEY_EVIDENCE"))
                return@forEach
            }
            reconcileOrderNotification(raw.id, source, configuration)
        }
        mutableOrderDecisionFailed.value = false
    }
}
