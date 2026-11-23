package com.hipeteam.autoledger.data.repository

import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import com.hipeteam.autoledger.transaction.transfer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.diagnostics.DiagnosticEvent

class NotificationRepository(private val db: AutoLedgerDatabase, private val registry: ParserRegistry = ParserRegistry(),
    private val extendedSources: suspend () -> List<com.hipeteam.autoledger.source.ExtendedSource> = { emptyList() },
    private val invalidateIntake: () -> Unit = {},
    private val orderDecisionWindowMs: Long = 15_000L,
    private val onOrderFailure: (Exception) -> Unit = {}) {
    companion object {
        const val RECENT_TRANSACTION_LIMIT = 200
        private const val MAX_AUTO_ATTEMPTS = 3
        private const val USER_REOPENED_REVIEW = "USER_REOPENED_REVIEW:"
        private const val ORDER_MATCH_WINDOW_MS = 15_000L
        private const val ORDER_LATE_MATCH_WINDOW_MS = 5 * 60_000L
    }
    private val dao = db.ledgerDao()
    private val orderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    init {
        orderScope.launch {
            try { dao.hideSalaryIncome(Instant.now().toEpochMilli()) } catch (_: Exception) {}
        }
    }
    private val orderJobs = java.util.concurrent.ConcurrentHashMap<Long,Job>()
    private val mutableOrderDecisionFailed = MutableStateFlow(false)
    val orderDecisionFailed = mutableOrderDecisionFailed.asStateFlow()
    private val processing = Mutex()
    private val intake = Mutex()
    private val recovery = Mutex()
    private val epoch = java.util.concurrent.atomic.AtomicLong(0)
    val captureEpoch: Long get() = epoch.get()
    val raw = dao.observeRaw()
    suspend fun previewTemplate(source: com.hipeteam.autoledger.source.ExtendedSource) = withContext(Dispatchers.IO) {
        dao.templateSamples(source.packageName).map { raw ->
            raw.id to registry.parse(raw.input(),listOf(source.copy(enabled = true)))
        }
    }
    val momoSamples = dao.observeMoMoSamples(com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME)
    val rawPreviews = dao.rawPreviews(null,null,100,0)
    val momoPreviews = dao.rawPreviews(null,com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,100,0)
    fun reviewPreviews(dismissed: Boolean,page: Int) = dao.rawPreviews(if(dismissed) "DISMISSED" else "OPEN",null,50,page.coerceIn(0,1000000)*50)
    suspend fun rawDetail(id: Long) = requireNotNull(dao.raw(id)) {
        com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_raw_deleted, "The notification has been deleted.")
    }
    val transactions = dao.observeTransactions(RECENT_TRANSACTION_LIMIT)
    val totals = dao.observeTotals().map<List<com.hipeteam.autoledger.transaction.model.TypeTotal>, AccountingTotals?> {
        AccountingTotals.fromTotals(it)
    }.catch { emit(null) }
    val links = dao.observeLinks()
    val reviewCount = dao.reviewCount()
    val health = dao.captureHealth()
    val lastConfirmedCapture = dao.lastConfirmedCapture()
    val sourceCaptureProgress = dao.sourceCaptureProgress()

    /** Invalidate queued callbacks and serialize replacement with capture/parsing. */
    suspend fun replaceHistory(block: suspend () -> Unit) = intake.withLock {
        epoch.incrementAndGet()
        invalidateIntake()
        processing.withLock {
            cancelOrderDecisions()
            db.withTransaction { block() }
        }
    }
    fun reviewNotifications(dismissed: Boolean, page: Int) = dao.reviewNotifications(if(dismissed) "DISMISSED" else "OPEN",page.coerceIn(0,1000000)*50)
    suspend fun reviewDetail(id: Long): NotificationReview = db.withTransaction {
        val raw = requireNotNull(dao.raw(id)) {
            com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_raw_deleted, "The notification has been deleted.")
        }
        NotificationReview(raw,dao.linkedTransaction(id) ?: dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime))
    }

    suspend fun confirmNotification(id: Long, entry: ManualEntry, learnedSource: com.hipeteam.autoledger.source.ExtendedSource? = null): Long = processing.withLock {
        ManualEntryValues.validate(entry)
        val orderPackages = extendedSources().filter { it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS }.map { it.packageName }.toSet()
        db.withTransaction {
            val raw = requireNotNull(dao.raw(id)) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_raw_deleted_reload, "The notification has been deleted. Close and reload the list.")
            }
            if(raw.reason == "ORDER_REQUIRES_REVIEW" || raw.packageName in orderPackages) {
                require(entry.orderPaymentChecked && learnedSource == null) {
                    com.hipeteam.autoledger.i18n.tr(com.hipeteam.autoledger.R.string.order_payment_check)
                }
            }
            require(raw.reviewState == "OPEN" && raw.parseStatus != "PARSED" && dao.linkedTransaction(id) == null) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_processed_reload, "The notification has already been processed. Close and reload the list.")
            }
            require(!raw.groupSummary) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_group_summary, "This is a summary notification. Choose individual transaction notifications.")
            }
            learnedSource?.let { source ->
                source.validate()
                require(source.packageName == raw.packageName)
                val parsed = GenericNotificationParser.parse(raw.input(),source.copy(enabled = true))
                require(parsed is ParseResult.Success && parsed.transaction.amount == entry.amount && parsed.transaction.type.name == entry.type)
            }
            val related = dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime)
            require(related == null) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_manual_revision, "This update already has a manual transaction. Open the recorded transaction to inspect it.")
            }
            require(entry.category.isNullOrEmpty() || dao.category(entry.category)?.enabled == true) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_category_hidden, "The category has been hidden. Choose another category.")
            }
            val now = Instant.now()
            val transaction = com.hipeteam.autoledger.transaction.model.Transaction(
                source = com.hipeteam.autoledger.source.TransactionSource.valueOf(raw.source),
                accountType = com.hipeteam.autoledger.transaction.model.AccountType.UNKNOWN, accountIdentifier = raw.packageName,
                transactionTime = Instant.ofEpochMilli(entry.occurredAt ?: raw.receivedAt),
                direction = com.hipeteam.autoledger.transaction.model.Direction.valueOf(entry.direction),amount = entry.amount,
                description = entry.description.trim().ifEmpty { null },rawText = raw.rawText,parserVersion = 0,createdAt = now,
            )
            val fresh = TransactionEntity.from(transaction,"manual:${raw.deliveryIdentity}").copy(sourcePackage = raw.packageName,
                entryOrigin = "MANUAL",manualEventIdentity = TransactionFingerprint.hash(raw.packageName,raw.notificationKey,raw.postTime.toString()),parsedType = entry.type,category = entry.category?.ifEmpty { null },parsedCategory = entry.category?.ifEmpty { null },categoryOverride = entry.category.orEmpty(),
                timestampOrigin = if(entry.occurredAt == null) "RECEIVED_FALLBACK" else "USER_ENTERED")
            val transactionId = dao.insertTransaction(fresh)
            dao.linkRaw(TransactionRawLink(raw.id,transactionId))
            dao.updateRaw(raw.copy(reviewState = "CONFIRMED"))
            learnedSource?.let { dao.addPendingLearn(PendingLearnEntity(transactionId,com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(listOf(it)))) }
            transactionId
        }
    }

    /** Settings activation follows the committed confirmation; work survives composition/process loss. */
    suspend fun completeLearnedSources(settings: com.hipeteam.autoledger.settings.SettingsRepository) = processing.withLock {
        while(true) {
            val rows = dao.pendingLearn()
            if(rows.isEmpty()) break
            for(row in rows) {
                val source = com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(row.sourceJson).single()
                val existing = settings.extendedSources.first().firstOrNull { it.packageName == source.packageName }
                // Preserve concurrent label/enable edits and templates added by another operation.
                val merged = existing?.copy(rules = (existing.rules + source.rules).distinct()) ?: source
                settings.saveExtendedSource(merged)
                dao.finishLearn(row.id)
            }
        }
    }

    suspend fun dismissNotification(id: Long, dismissed: Boolean) = processing.withLock {
        db.withTransaction {
            val raw = requireNotNull(dao.raw(id)) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_raw_deleted, "The notification has been deleted.")
            }
            require(dao.linkedTransaction(id) == null && raw.parseStatus != "PARSED" && raw.reviewState != "CONFIRMED") {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_has_transaction, "This notification already has a transaction.")
            }
            val reason = if(!dismissed && raw.reason?.startsWith(USER_REOPENED_REVIEW) != true)
                USER_REOPENED_REVIEW + raw.reason.orEmpty() else raw.reason
            dao.updateRaw(raw.copy(reviewState = if(dismissed) "DISMISSED" else "OPEN",reason = reason))
        }
    }

    suspend fun acknowledgeReview(id: Long) = processing.withLock {
        db.withTransaction {
            val raw = requireNotNull(dao.raw(id)) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_raw_deleted, "The notification has been deleted.")
            }
            require(raw.reviewState == "OPEN") {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_already_processed, "The notification has already been processed.")
            }
            val existing = dao.linkedTransaction(id) ?: dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime)
            require(existing != null) {
                com.hipeteam.autoledger.i18n.trOrFallback(com.hipeteam.autoledger.R.string.error_no_transaction, "No transaction to confirm yet. Enter the transaction details.")
            }
            dao.linkRaw(TransactionRawLink(id,existing.id))
            dao.updateRaw(raw.copy(reviewState = "CONFIRMED"))
        }
    }

    suspend fun ingest(incoming: NotificationInput, capturedEpoch: Long = captureEpoch) {
        val id = capture(incoming,capturedEpoch) ?: return
        processRecord(id, force = false)
    }

    /** Commit evidence before scheduling parsing; pending rows survive worker/process interruption. */
    suspend fun capture(incoming: NotificationInput, capturedEpoch: Long = captureEpoch): Long? {
        if (incoming.source == com.hipeteam.autoledger.source.TransactionSource.MOMO &&
            !com.hipeteam.autoledger.source.MoMoSource.accepts(incoming.packageName)) return null
        if (!com.hipeteam.autoledger.notification.CapturePolicy.mayStore(incoming)) return null
        val configuration = extendedSources()
        val orderSource = configuration.any { it.enabled && it.packageName == incoming.packageName &&
            it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS }
        if(orderSource && !com.hipeteam.autoledger.notification.OrderNotificationPolicy.isRelevant(incoming)) return null
        if(!com.hipeteam.autoledger.notification.WalletNotificationPolicy.accepts(incoming,configuration)) return null
        // A changed notification revision linked to a manual booking still needs its
        // lineage review even when the new revision body omits the original amount.
        val processable = hasProcessingEvidence(incoming,configuration) ||
            dao.manualLineage(incoming.packageName,incoming.notificationKey,incoming.postTime) != null
        val identity = TransactionFingerprint.raw(incoming)
        var duplicate = false
        // This insert intentionally commits independently of parsing: it is the durable queue.
        val id = intake.withLock {
            if (capturedEpoch != captureEpoch) {
                CaptureDiagnostics.record(DiagnosticEvent.CAPTURE_SKIPPED,incoming.packageName,incoming.source,reason = "STALE_EPOCH")
                return null
            }
            // Reconnects can replay many already stored notifications. Read only the ID and
            // avoid INSERT invalidations, evidence allocations and repeated redaction.
            dao.rawIdByIdentity(identity)?.let { duplicate = true; return@withLock it }
            val input = if (incoming.source == com.hipeteam.autoledger.source.TransactionSource.MOMO)
                com.hipeteam.autoledger.notification.MoMoSampleSanitizer.sanitize(incoming) else incoming
            val inserted = dao.insertRaw(RawNotificationEntity(deliveryIdentity = identity, packageName = input.packageName,
                notificationKey = input.notificationKey, postTime = input.postTime, receivedAt = input.receivedAt.toEpochMilli(),
                source = input.source.name, title = input.title, text = input.text, bigText = input.bigText,
                subText = input.subText, textLines = input.textLines.joinToString("\n"), groupKey = input.groupKey,
                groupSummary = input.groupSummary, rawText = input.rawText,
                parseStatus = if(processable) "PENDING" else "UNSUPPORTED",
                reason = if(processable) null else "NO_MONETARY_EVIDENCE",
                reviewState = if(processable) "OPEN" else "DISMISSED"))
            if (inserted == -1L) dao.rawIdByIdentity(identity) ?: return null else inserted
        }
        CaptureDiagnostics.record(if(duplicate) DiagnosticEvent.CAPTURE_DUPLICATE else DiagnosticEvent.CAPTURE_STORED,
            incoming.packageName,incoming.source)
        return id
    }

    private suspend fun processRecord(id: Long, force: Boolean) = processing.withLock {
        val current = dao.raw(id) ?: return@withLock
        if (current.reviewState != "OPEN") return@withLock
        val existingManual = dao.byIdentity("manual:${current.deliveryIdentity}")
        if (existingManual != null) {
            db.withTransaction {
                dao.linkRaw(TransactionRawLink(id,existingManual.id))
                dao.updateRaw(current.copy(reviewState = "CONFIRMED"))
                if(existingManual.rawText.isEmpty()) dao.updateTransaction(existingManual.copy(rawText = current.rawText))
            }
            return@withLock
        }
        val eligible = current.parseStatus in setOf("PENDING", "RETRYABLE_ERROR") && current.attempts < MAX_AUTO_ATTEMPTS
        if (force || eligible) {
            val configuration = extendedSources()
            val explicitlyReopened = current.reason?.startsWith(USER_REOPENED_REVIEW) == true
            val hasManualLineage = dao.manualLineage(current.packageName,current.notificationKey,current.postTime) != null
            val hasExistingTransaction = dao.linkedTransaction(current.id) != null
            if(!explicitlyReopened && !hasManualLineage && !hasExistingTransaction &&
                !hasProcessingEvidence(current.input(),configuration)) {
                dao.updateRaw(current.copy(parseStatus = "UNSUPPORTED",reason = "NO_MONETARY_EVIDENCE",reviewState = "DISMISSED",
                    attemptedAt = Instant.now().toEpochMilli(),attempts = current.attempts + 1))
                return@withLock
            }
            process(current)
        }
    }

    /** Parsing is reserved for monetary evidence or an exact enabled financial template. */
    private fun hasProcessingEvidence(
        input: NotificationInput,
        configuration: List<com.hipeteam.autoledger.source.ExtendedSource>,
    ): Boolean {
        if(com.hipeteam.autoledger.notification.MonetaryEvidence.hasAmount(input)) return true
        return configuration.asSequence().filter {
            it.enabled && it.packageName == input.packageName &&
                it.purpose == com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL && it.rules.isNotEmpty()
        }.any { source -> GenericNotificationParser.parse(input,source) is ParseResult.Success }
    }

    private suspend fun process(raw: RawNotificationEntity) {
        val input = raw.input()
        val configuration = extendedSources()
        val attempt = withContext(Dispatchers.Default) { registry.parseAttempt(input,configuration) }
        val result = attempt.result
        var committed: RawNotificationEntity? = null
        var committedTransaction: TransactionEntity? = null
        db.withTransaction {
            if (dao.linkedTransaction(raw.id)?.entryOrigin == "MANUAL") return@withTransaction
            if (dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime) != null) {
                val updated = raw.copy(parseStatus = "AMBIGUOUS",reason = "MANUAL_REVISION_REVIEW",
                    parserVersion = attempt.parserVersion,attemptedAt = Instant.now().toEpochMilli(),attempts = raw.attempts+1)
                dao.updateRaw(updated)
                committed = updated
                return@withTransaction
            }
            var status: String
            var reason: String? = null
            when (result) {
                is ParseResult.Success -> {
                    val identity = TransactionFingerprint.transaction(result.transaction, input)
                    val linked = dao.linkedTransaction(raw.id)
                    val referenced = dao.byIdentity(identity)
                    val previous = linked ?: referenced
                    val isSalary = result.transaction.direction == com.hipeteam.autoledger.transaction.model.Direction.CREDIT &&
                        (com.hipeteam.autoledger.category.AutomaticCategories.isSalaryText(result.transaction.description) ||
                         com.hipeteam.autoledger.category.AutomaticCategories.isSalaryText(result.transaction.rawText))
                    val matched = com.hipeteam.autoledger.category.CategoryRules.category(input.source.name,
                        result.transaction.description, dao.enabledRules()) ?: result.transaction.category
                        ?: com.hipeteam.autoledger.category.AutomaticCategories.category(result.transaction.description,result.transaction.type.name)
                    val derived = previous?.category?.takeIf { dao.category(it)?.enabled == false }
                        ?: matched?.takeIf { dao.category(it)?.enabled != false }
                        ?: if (isSalary) "SALARY" else null
                    val freshStatus = if (isSalary) "IGNORED" else "ACTIVE"
                    val fresh = TransactionEntity.from(result.transaction, previous?.identity ?: identity).copy(category = derived,sourcePackage = input.packageName,status = freshStatus)
                    if (hasIdentityConflict(linked, referenced, fresh)) {
                        status = "AMBIGUOUS"
                        reason = "IDENTITY_OR_RELATION_CHANGED_REVIEW"
                    } else {
                        val id = if (previous == null) dao.insertTransaction(fresh) else {
                            val updatedStatus = if (isSalary && previous.status == "ACTIVE") "IGNORED" else previous.status
                            dao.updateTransaction(fresh.copy(id = previous.id, createdAt = previous.createdAt,
                                updatedAt = Instant.now().toEpochMilli(),
                                typeOverride = previous.typeOverride, categoryOverride = previous.categoryOverride,
                                descriptionOverride = previous.descriptionOverride, status = updatedStatus,
                                bookingState = previous.bookingState))
                            previous.id
                        }
                        committedTransaction = fresh.copy(id = id)
                        dao.linkRaw(TransactionRawLink(raw.id, id))
                        status = "PARSED"
                    }
                }
                is ParseResult.Failure -> { status = result.status.name; reason = result.reason }
            }
            val userReopened = raw.reason?.startsWith(USER_REOPENED_REVIEW) == true
            if(userReopened && result is ParseResult.Failure) reason = raw.reason ?: (USER_REOPENED_REVIEW + reason.orEmpty())
            val needsReview = userReopened || result is ParseResult.Success || status == "RETRYABLE_ERROR" || dao.linkedTransaction(raw.id) != null ||
                com.hipeteam.autoledger.notification.MonetaryEvidence.hasAmount(input)
            val updated = raw.copy(parseStatus = status, reason = reason, parserVersion = attempt.parserVersion,
                reviewState = if(needsReview) raw.reviewState else "DISMISSED",
                attemptedAt = Instant.now().toEpochMilli(), attempts = raw.attempts + 1)
            dao.updateRaw(updated)
            committed = updated
        }
        committed?.let { updated ->
            CaptureDiagnostics.record(DiagnosticEvent.PARSE_COMMITTED,input.packageName,input.source,
                status = updated.parseStatus,reason = updated.reason,parserVersion = updated.parserVersion)
        }
        val currentConfiguration = configuration.singleOrNull {
            it.enabled && it.packageName == raw.packageName && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS
        }
        if(currentConfiguration != null) reconcileOrderNotification(raw.id,currentConfiguration,configuration)
        committedTransaction?.let { reconcileNearbyOrders(it,configuration) }
    }

    private enum class OrderMatch { MATCHED, AMBIGUOUS, NO_MATCH, INELIGIBLE }

    /** Links a unique pair; ambiguity must also stop the delayed booking decision. */
    private suspend fun reconcileOrderNotification(
        rawId: Long,
        source: com.hipeteam.autoledger.source.ExtendedSource,
        configuration: List<com.hipeteam.autoledger.source.ExtendedSource>,
        windowMs: Long = ORDER_MATCH_WINDOW_MS,
        scheduleDecision: Boolean = true,
    ): OrderMatch {
        val raw = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return OrderMatch.INELIGIBLE
        val preview = com.hipeteam.autoledger.parser.GenericNotificationParser.parse(
            raw.input(),source.copy(purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL,rules = emptyList()))
            as? ParseResult.Success ?: return OrderMatch.INELIGIBLE
        val anchor = raw.receivedAt
        val start = (anchor - windowMs).coerceAtLeast(0L)
        val end = (anchor + windowMs).coerceAtMost(253402300799999L)
        val transactions = dao.orderPaymentTransactions(preview.transaction.amount,preview.transaction.currency,
            preview.transaction.direction.name,start,end).filter { transaction ->
            transaction.source != "GENERIC" || dao.evidenceRecords(transaction.id).any { evidence ->
                configuration.any { it.enabled && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL && it.packageName == evidence.packageName }
            }
        }
        if(transactions.size > 1) return OrderMatch.AMBIGUOUS
        val nearby = dao.nearbyOpenNotifications(start,end)
        val otherOrderCandidates = nearby.filter { candidate ->
            val candidateSource = configuration.singleOrNull { it.enabled && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS && it.packageName == candidate.packageName }
            candidate.id != raw.id && candidateSource != null &&
                (com.hipeteam.autoledger.parser.GenericNotificationParser.parse(candidate.input(),candidateSource.copy(
                    purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL,rules = emptyList()))
                    as? ParseResult.Success)?.transaction?.let {
                    it.amount == preview.transaction.amount && it.currency == preview.transaction.currency && it.direction == preview.transaction.direction
                } == true
        }
        if(otherOrderCandidates.isNotEmpty()) return OrderMatch.AMBIGUOUS
        if(transactions.isEmpty()) {
            if(scheduleDecision) scheduleOrderDecision(rawId)
            return OrderMatch.NO_MATCH
        }
        db.withTransaction {
            val latest = dao.raw(rawId) ?: return@withTransaction
            if(latest.reviewState != "OPEN" || latest.reason != "ORDER_REQUIRES_REVIEW" || dao.linkedTransaction(rawId) != null) return@withTransaction
            dao.linkRaw(TransactionRawLink(rawId,transactions.single().id))
            dao.updateRaw(latest.copy(reviewState = "CONFIRMED",reason =
                if(windowMs == ORDER_MATCH_WINDOW_MS) "ORDER_MATCHED_BANK" else "ORDER_MATCHED_LATE_BANK"))
        }
        if(scheduleDecision) orderJobs.remove(rawId)?.cancel()
        return OrderMatch.MATCHED
    }

    private fun scheduleOrderDecision(rawId: Long) {
        val decisionEpoch = captureEpoch
        val job = orderScope.launch(start = CoroutineStart.LAZY) {
            try {
                val raw = dao.raw(rawId) ?: return@launch
                val remaining = (raw.receivedAt + orderDecisionWindowMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if(remaining > 0) delay(remaining)
                processing.withLock {
                    if(decisionEpoch != captureEpoch) return@withLock
                    val current = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return@withLock
                    val configuration = extendedSources()
                    val activeSource = configuration.singleOrNull { it.enabled && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS && it.packageName == current.packageName }
                        ?: return@withLock
                    if(reconcileOrderNotification(rawId,activeSource,configuration,
                        windowMs = ORDER_LATE_MATCH_WINDOW_MS,scheduleDecision = false) != OrderMatch.NO_MATCH) return@withLock
                    val latest = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" } ?: return@withLock
                    val preview = com.hipeteam.autoledger.parser.GenericNotificationParser.parse(
                        latest.input(),activeSource.copy(purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL,rules = emptyList())) as? ParseResult.Success
                        ?: return@withLock
                    db.withTransaction {
                        val stillOpen = dao.raw(rawId)?.takeIf { it.reviewState == "OPEN" && it.reason == "ORDER_REQUIRES_REVIEW" }
                            ?: return@withTransaction
                        if(dao.linkedTransaction(rawId) != null) return@withTransaction
                        val input = stillOpen.input()
                        val identity = TransactionFingerprint.transaction(preview.transaction,input)
                        val existing = dao.byIdentity(identity)
                        val transaction = TransactionEntity.from(preview.transaction,existing?.identity ?: identity).copy(
                            id = existing?.id ?: 0,sourcePackage = stillOpen.packageName,
                            typeOverride = existing?.typeOverride,categoryOverride = existing?.categoryOverride,
                            descriptionOverride = existing?.descriptionOverride,status = existing?.status ?: "ACTIVE",
                            bookingState = existing?.bookingState ?: "PROVISIONAL",
                            createdAt = existing?.createdAt ?: System.currentTimeMillis())
                        if(hasIdentityConflict(dao.linkedTransaction(rawId),existing,transaction)) return@withTransaction
                        val transactionId = if(existing == null) dao.insertTransaction(transaction) else {
                            dao.updateTransaction(transaction.copy(updatedAt = System.currentTimeMillis())); existing.id
                        }
                        dao.linkRaw(TransactionRawLink(rawId,transactionId))
                        dao.updateRaw(stillOpen.copy(reviewState = "CONFIRMED",parseStatus = "PARSED",reason = "ORDER_AUTO_RECORDED"))
                    }
                }
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) {
                // Keep the open Room record so recovery can retry the decision.
                orderJobs.remove(rawId,kotlinx.coroutines.currentCoroutineContext()[Job])
                mutableOrderDecisionFailed.value = true
                CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR,error = e)
                onOrderFailure(e)
            }
        }
        if(orderJobs.putIfAbsent(rawId,job) == null) {
            job.invokeOnCompletion { orderJobs.remove(rawId,job) }
            job.start()
        } else job.cancel()
    }

    /** Called under processing so no new decision can register during invalidation. */
    private fun cancelOrderDecisions() {
        orderJobs.values.forEach { it.cancel() }
        orderJobs.clear()
        mutableOrderDecisionFailed.value = false
    }

    private suspend fun reconcileNearbyOrders(transaction: TransactionEntity,configuration: List<com.hipeteam.autoledger.source.ExtendedSource>) {
        if(transaction.source !in setOf("TPBANK","VIB","MOMO","GENERIC") || transaction.entryOrigin != "PARSER") return
        val anchor = transaction.transactionTime
        val start = (anchor - ORDER_MATCH_WINDOW_MS).coerceAtLeast(0L)
        val end = (anchor + ORDER_MATCH_WINDOW_MS).coerceAtMost(253402300799999L)
        dao.nearbyOpenNotifications(start,end).forEach { raw ->
            val source = configuration.singleOrNull {
                it.enabled && it.packageName == raw.packageName && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS
            } ?: return@forEach
            reconcileOrderNotification(raw.id,source,configuration)
        }
        reconcileLateAutoRecordedOrders(transaction,configuration)
    }

    /** Replaces a provisional order-only row when matching bank evidence arrives after auto-booking. */
    private suspend fun reconcileLateAutoRecordedOrders(
        bankTransaction: TransactionEntity,
        configuration: List<com.hipeteam.autoledger.source.ExtendedSource>,
    ) {
        val start = (bankTransaction.transactionTime - ORDER_LATE_MATCH_WINDOW_MS).coerceAtLeast(0L)
        val end = (bankTransaction.transactionTime + ORDER_LATE_MATCH_WINDOW_MS).coerceAtMost(253402300799999L)
        val candidates = dao.autoRecordedOrderTransactions(bankTransaction.amount,bankTransaction.currency,
            bankTransaction.direction,start,end).filter { orderTransaction ->
            dao.evidence(orderTransaction.id).any { link ->
                val orderRaw = dao.raw(link.rawId)
                orderRaw?.reason == "ORDER_AUTO_RECORDED" && configuration.any {
                    it.enabled && it.packageName == orderRaw.packageName && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS
                }
            }
        }
        if(candidates.size != 1 || candidates.single().id == bankTransaction.id) return
        // An unbooked order is also a possible owner of this payment. Do not delete
        // a provisional row until the pair is unique across both order states.
        val competingOpenOrder = dao.nearbyOpenNotifications(start,end).any { raw ->
            if(raw.reason != "ORDER_REQUIRES_REVIEW") return@any false
            val source = configuration.singleOrNull {
                it.enabled && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS && it.packageName == raw.packageName
            } ?: return@any false
            val preview = com.hipeteam.autoledger.parser.GenericNotificationParser.parse(raw.input(),source.copy(
                purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL,rules = emptyList())) as? ParseResult.Success
                ?: return@any false
            preview.transaction.amount == bankTransaction.amount && preview.transaction.currency == bankTransaction.currency &&
                preview.transaction.direction.name == bankTransaction.direction
        }
        if(competingOpenOrder) return
        val orderTransaction = candidates.single()
        val orderEvidence = dao.evidence(orderTransaction.id)
        if(orderEvidence.size != 1) return
        val orderRaw = dao.raw(orderEvidence.single().rawId)
            ?.takeIf { it.reviewState == "CONFIRMED" && it.reason == "ORDER_AUTO_RECORDED" }
            ?: return
        db.withTransaction {
            val latestBank = dao.transaction(bankTransaction.id)?.takeIf { it.status == "ACTIVE" } ?: return@withTransaction
            if(dao.membership(latestBank.id) != null || dao.evidenceRecords(latestBank.id).any {
                it.reason in setOf("ORDER_MATCHED_BANK","ORDER_MATCHED_LATE_BANK")
            }) return@withTransaction
            val latestOrder = dao.transaction(orderTransaction.id) ?: return@withTransaction
            if(latestOrder.entryOrigin != "PARSER" || latestOrder.status != "ACTIVE" || dao.paymentOccurrence(latestOrder.id) != null || latestOrder.typeOverride != null ||
                latestOrder.categoryOverride != null || latestOrder.descriptionOverride != null || dao.membership(latestOrder.id) != null ||
                dao.evidence(latestOrder.id).singleOrNull()?.rawId != orderRaw.id) return@withTransaction
            val latestRaw = dao.raw(orderRaw.id)?.takeIf { it.reason == "ORDER_AUTO_RECORDED" && dao.linkedTransaction(it.id)?.id == latestOrder.id }
                ?: return@withTransaction
            dao.linkRaw(TransactionRawLink(latestRaw.id,latestBank.id))
            dao.updateRaw(latestRaw.copy(reason = "ORDER_MATCHED_LATE_BANK"))
            dao.deleteTransaction(latestOrder)
        }
    }

    private suspend fun hasIdentityConflict(
        linked: TransactionEntity?,
        referenced: TransactionEntity?,
        fresh: TransactionEntity,
    ): Boolean {
        if (linked != null && referenced != null && linked.id != referenced.id) return true
        val previous = linked ?: referenced ?: return false
        if (previous.transactionId != null && previous.transactionId != fresh.transactionId) return true
        // Never preserve a user's type override against an incompatible parser direction.
        if(previous.typeOverride == "EXPENSE" && fresh.direction != "DEBIT") return true
        if(previous.typeOverride in listOf("INCOME","REFUND") && fresh.direction != "CREDIT") return true
        val recurringPayment = dao.paymentOccurrence(previous.id) != null
        if(recurringPayment && previous.effectiveType() != (previous.typeOverride ?: fresh.parsedType)) return true
        val immutableIdentity = previous.transactionId != null || dao.membership(previous.id) != null || recurringPayment
        if (!immutableIdentity) return false
        return previous.amount != fresh.amount || previous.direction != fresh.direction ||
            previous.currency != fresh.currency || previous.accountIdentifier != fresh.accountIdentifier ||
            previous.accountType != fresh.accountType || previous.transactionTime != fresh.transactionTime
    }

    suspend fun resumePending() = recovery.withLock {
        while (true) {
            val batch = dao.pending()
            if (batch.isEmpty()) break
            batch.forEach { processRecord(it.id, force = false) }
            kotlinx.coroutines.yield()
        }
        refreshKnownVibBookings()
        dismissNonMonetaryReviews()
        processing.withLock {
            val configuration = extendedSources()
            dao.openOrderNotifications().forEach { raw ->
                val source = configuration.singleOrNull { it.enabled && it.packageName == raw.packageName && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS }
                    ?: return@forEach
                if(raw.reason?.startsWith(USER_REOPENED_REVIEW) != true &&
                    !com.hipeteam.autoledger.notification.OrderNotificationPolicy.isRelevant(raw.input()) &&
                    dao.linkedTransaction(raw.id) == null &&
                    dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime) == null) {
                    dao.updateRaw(raw.copy(reviewState = "DISMISSED",parseStatus = "UNSUPPORTED",reason = "ORDER_NO_MONEY_EVIDENCE"))
                    return@forEach
                }
                reconcileOrderNotification(raw.id,source,configuration)
            }
            mutableOrderDecisionFailed.value = false
        }
    }

    /** Remove historical noise from review while retaining raw evidence and user decisions. */
    private suspend fun dismissNonMonetaryReviews() = processing.withLock {
        val through = dao.maxRawId() ?: return@withLock
        var after = 0L
        while(true) {
            val batch = dao.openReviewBatch(after,through)
            if(batch.isEmpty()) break
            db.withTransaction {
                batch.filter { raw ->
                    val isReopened = raw.reason?.startsWith(USER_REOPENED_REVIEW) == true
                    !isReopened && !com.hipeteam.autoledger.notification.MonetaryEvidence.hasAmount(raw.input())
                }.forEach { raw ->
                    if(dao.linkedTransaction(raw.id) == null && dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime) == null)
                        dao.updateRaw(raw.copy(reviewState = "DISMISSED", reason = raw.reason ?: "NO_MONETARY_EVIDENCE"))
                }
            }
            after = batch.last().id
            kotlinx.coroutines.yield()
        }
    }

    /** Upgrade only complete, dated debit evidence previously rejected by an older parser. */
    private suspend fun refreshKnownVibBookings() {
        val through = dao.maxRawId() ?: return
        val bookingRegistry = ParserRegistry(listOf(com.hipeteam.autoledger.parser.vib.VibParser()))
        for(source in listOf(com.hipeteam.autoledger.source.TransactionSource.VIB,
                com.hipeteam.autoledger.source.TransactionSource.GENERIC)) {
            val version = registry.version(source) ?: continue
            var after = 0L
            while(true) {
                val batch = dao.reprocessBatch(after,through,source.name,"UNSUPPORTED",version)
                if(batch.isEmpty()) break
                for(candidate in batch) processing.withLock {
                    val raw = dao.raw(candidate.id) ?: return@withLock
                    if(raw.reviewState != "OPEN" || raw.parseStatus != "UNSUPPORTED" ||
                        dao.linkedTransaction(raw.id) != null ||
                        dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime) != null) return@withLock
                    val booking = bookingRegistry.parse(raw.input().copy(source = com.hipeteam.autoledger.source.TransactionSource.VIB))
                    if(booking !is ParseResult.Success) return@withLock
                    val parsed = registry.parse(raw.input(),extendedSources())
                    if(parsed is ParseResult.Success) process(raw)
                }
                after = batch.last().id
                kotlinx.coroutines.yield()
            }
        }
    }

    suspend fun reprocess(filter: ReprocessFilter = ReprocessFilter(), progress: (Int,Int) -> Unit = { _,_ -> }) {
        val through = dao.maxRawId() ?: run { progress(0,0); return }
        val total = dao.reprocessCount(through,filter.source,filter.status,filter.olderThanVersion)
        var done = 0
        progress(done,total)
        var after = 0L
        while (true) {
            val batch = dao.reprocessBatch(after,through,filter.source,filter.status,filter.olderThanVersion)
            if (batch.isEmpty()) break
            batch.forEach { processRecord(it.id,force = true); progress(++done,total) }
            after = batch.last().id
            kotlinx.coroutines.yield()
        }
        dismissNonMonetaryReviews()
    }
    suspend fun confirmManual(first: Long, second: Long) = processing.withLock {
        db.withTransaction {
            val a = requireNotNull(dao.transaction(first)); val b = requireNotNull(dao.transaction(second))
            require(a.bookingState == "CONFIRMED" && b.bookingState == "CONFIRMED")
            require(a.id != b.id && a.status == "ACTIVE" && b.status == "ACTIVE")
            require(a.amount == b.amount && a.currency == b.currency && a.direction != b.direction)
            require(dao.membership(first) == null && dao.membership(second) == null)
            require(dao.paymentOccurrence(first) == null && dao.paymentOccurrence(second) == null)
            val pair = UUID.randomUUID().toString()
            listOf(a,b).forEach { dao.linkTransfer(TransferLink(it.id,pair,"INTERNAL_TRANSFER",Instant.now().toEpochMilli(),it.status)) }
        }
    }
    suspend fun clearAll() = intake.withLock {
        epoch.incrementAndGet()
        invalidateIntake()
        processing.withLock {
            cancelOrderDecisions()
            db.withTransaction {
                dao.clearCheckpoints(); dao.clearTransactions(); dao.clearRaw(); dao.clearRules(); dao.clearCategories(); dao.clearBudgets(); dao.clearRecurring()
                dao.seedCategories(DefaultCategories.values)
            }
        }
    }
    suspend fun deleteAllRaw() = cleanupRaw(Long.MAX_VALUE)

    suspend fun cleanupRaw(before: Long) {
        // A fixed boundary prevents new captures from extending a user-requested cleanup.
        val through = dao.maxRawId() ?: return
        while (true) {
            val removed = processing.withLock {
                db.withTransaction {
                    val ids = dao.expiredRawBatch(before,through)
                    if (ids.isEmpty()) return@withTransaction false
                    val affected = dao.transactionsWithEvidence(ids)
                    dao.deleteRawBatch(ids)
                    if (affected.isNotEmpty()) dao.refreshEvidenceText(affected)
                    true
                }
            }
            if (!removed) return
            kotlinx.coroutines.yield()
        }
    }
    suspend fun confirm(candidate: RelationCandidate) = processing.withLock {
        db.withTransaction {
            val a = requireNotNull(dao.transaction(candidate.first))
            val b = requireNotNull(dao.transaction(candidate.second))
            require(InternalTransferMatcher.candidate(a.summary(), b.summary()) == candidate)
            require(dao.membership(a.id) == null && dao.membership(b.id) == null)
            require(dao.paymentOccurrence(a.id) == null && dao.paymentOccurrence(b.id) == null)
            val pair = UUID.randomUUID().toString()
            val now = Instant.now().toEpochMilli()
            listOf(a, b).forEach { dao.linkTransfer(TransferLink(it.id, pair, candidate.kind.name, now, it.status)) }
            // Both opposite legs survive; membership excludes them from income/expense totals.
            if (candidate.kind == RelationKind.DUPLICATE_EVIDENCE) dao.updateTransaction(b.copy(status = "IGNORED", updatedAt = now))
        }
    }
    suspend fun unlink(transactionId: Long) = processing.withLock {
        db.withTransaction {
            val member = dao.membership(transactionId) ?: return@withTransaction
            val members = dao.pair(member.pairId)
            if (member.kind == RelationKind.DUPLICATE_EVIDENCE.name) members.forEach { link ->
                dao.transaction(link.transactionId)?.let { dao.updateTransaction(it.copy(status = link.previousStatus)) }
            }
            dao.unlink(member.pairId)
        }
    }
    suspend fun deleteRaw(id: Long) = processing.withLock {
        db.withTransaction {
            val t = dao.linkedTransaction(id)
            dao.deleteRaw(id)
            // Avoid retaining a hidden duplicate of deleted debug content in the common model.
            if (t != null) dao.updateTransaction(t.copy(rawText = dao.latestRawText(t.id).orEmpty()))
        }
    }
}
