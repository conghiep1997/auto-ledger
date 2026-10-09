package com.hipeteam.autoledger.data.repository

import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import com.hipeteam.autoledger.transaction.transfer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    private val invalidateIntake: () -> Unit = {}) {
    companion object {
        const val RECENT_TRANSACTION_LIMIT = 200
        private const val MAX_AUTO_ATTEMPTS = 3
    }
    private val dao = db.ledgerDao()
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
    suspend fun rawDetail(id: Long) = requireNotNull(dao.raw(id)) { "Thông báo đã được xóa." }
    val transactions = dao.observeTransactions(RECENT_TRANSACTION_LIMIT)
    val totals = dao.observeTotals().map<List<com.hipeteam.autoledger.transaction.model.TypeTotal>, AccountingTotals?> {
        AccountingTotals.fromTotals(it)
    }.catch { emit(null) }
    val links = dao.observeLinks()
    val reviewCount = dao.reviewCount()
    val health = dao.captureHealth()

    /** Invalidate queued callbacks and serialize replacement with capture/parsing. */
    suspend fun replaceHistory(block: suspend () -> Unit) = intake.withLock {
        epoch.incrementAndGet()
        invalidateIntake()
        processing.withLock { db.withTransaction { block() } }
    }
    fun reviewNotifications(dismissed: Boolean, page: Int) = dao.reviewNotifications(if(dismissed) "DISMISSED" else "OPEN",page.coerceIn(0,1000000)*50)
    suspend fun reviewDetail(id: Long): NotificationReview = db.withTransaction {
        val raw = requireNotNull(dao.raw(id)) { "Thông báo đã được xóa." }
        NotificationReview(raw,dao.linkedTransaction(id) ?: dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime))
    }

    suspend fun confirmNotification(id: Long, entry: ManualEntry, learnedSource: com.hipeteam.autoledger.source.ExtendedSource? = null): Long = processing.withLock {
        ManualEntryValues.validate(entry)
        db.withTransaction {
            val raw = requireNotNull(dao.raw(id)) { "Thông báo đã được xóa. Đóng và tải lại danh sách." }
            require(raw.reviewState == "OPEN" && raw.parseStatus != "PARSED" && dao.linkedTransaction(id) == null) { "Thông báo đã được xử lý. Đóng và tải lại danh sách." }
            require(!raw.groupSummary) { "Đây là thông báo tổng hợp. Hãy chọn từng thông báo giao dịch." }
            learnedSource?.let { source ->
                source.validate()
                require(source.packageName == raw.packageName)
                val parsed = GenericNotificationParser.parse(raw.input(),source.copy(enabled = true))
                require(parsed is ParseResult.Success && parsed.transaction.amount == entry.amount && parsed.transaction.type.name == entry.type)
            }
            val related = dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime)
            require(related == null) { "Bản cập nhật này đã có giao dịch nhập tay. Mở giao dịch đã ghi nhận để kiểm tra." }
            require(entry.category.isNullOrEmpty() || dao.category(entry.category)?.enabled == true) { "Danh mục đã bị ẩn. Chọn danh mục khác." }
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
            val raw = requireNotNull(dao.raw(id)) { "Thông báo đã được xóa." }
            require(dao.linkedTransaction(id) == null && raw.parseStatus != "PARSED" && raw.reviewState != "CONFIRMED") { "Thông báo đã có giao dịch." }
            dao.updateRaw(raw.copy(reviewState = if(dismissed) "DISMISSED" else "OPEN"))
        }
    }

    suspend fun acknowledgeReview(id: Long) = processing.withLock {
        db.withTransaction {
            val raw = requireNotNull(dao.raw(id)) { "Thông báo đã được xóa." }
            require(raw.reviewState == "OPEN") { "Thông báo đã được xử lý." }
            val existing = dao.linkedTransaction(id) ?: dao.manualLineage(raw.packageName,raw.notificationKey,raw.postTime)
            require(existing != null) { "Chưa có giao dịch để xác nhận. Hãy nhập thông tin giao dịch." }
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
                groupSummary = input.groupSummary, rawText = input.rawText))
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
        if (force || eligible) process(current)
    }

    private suspend fun process(raw: RawNotificationEntity) {
        val input = raw.input()
        val configuration = extendedSources()
        val attempt = withContext(Dispatchers.Default) { registry.parseAttempt(input,configuration) }
        val result = attempt.result
        var committed: RawNotificationEntity? = null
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
                    val matched = com.hipeteam.autoledger.category.CategoryRules.category(input.source.name,
                        result.transaction.description, dao.enabledRules()) ?: result.transaction.category
                        ?: com.hipeteam.autoledger.category.AutomaticCategories.category(result.transaction.description,result.transaction.type.name)
                    val derived = previous?.category?.takeIf { dao.category(it)?.enabled == false }
                        ?: matched?.takeIf { dao.category(it)?.enabled != false }
                    val fresh = TransactionEntity.from(result.transaction, previous?.identity ?: identity).copy(category = derived,sourcePackage = input.packageName)
                    if (hasIdentityConflict(linked, referenced, fresh)) {
                        status = "AMBIGUOUS"
                        reason = "IDENTITY_OR_RELATION_CHANGED_REVIEW"
                    } else {
                        val id = if (previous == null) dao.insertTransaction(fresh) else {
                            dao.updateTransaction(fresh.copy(id = previous.id, createdAt = previous.createdAt,
                                updatedAt = Instant.now().toEpochMilli(),
                                typeOverride = previous.typeOverride, categoryOverride = previous.categoryOverride,
                                descriptionOverride = previous.descriptionOverride, status = previous.status))
                            previous.id
                        }
                        dao.linkRaw(TransactionRawLink(raw.id, id))
                        status = "PARSED"
                    }
                }
                is ParseResult.Failure -> { status = result.status.name; reason = result.reason }
            }
            val updated = raw.copy(parseStatus = status, reason = reason, parserVersion = attempt.parserVersion,
                attemptedAt = Instant.now().toEpochMilli(), attempts = raw.attempts + 1)
            dao.updateRaw(updated)
            committed = updated
        }
        committed?.let { updated ->
            CaptureDiagnostics.record(DiagnosticEvent.PARSE_COMMITTED,input.packageName,input.source,
                status = updated.parseStatus,reason = updated.reason,parserVersion = updated.parserVersion)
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
        val immutableIdentity = previous.transactionId != null || dao.membership(previous.id) != null
        if (!immutableIdentity) return false
        return previous.amount != fresh.amount || previous.direction != fresh.direction ||
            previous.currency != fresh.currency || previous.accountIdentifier != fresh.accountIdentifier ||
            previous.accountType != fresh.accountType || previous.transactionTime != fresh.transactionTime
    }

    suspend fun resumePending() = recovery.withLock {
        while (true) {
            val batch = dao.pending()
            if (batch.isEmpty()) return@withLock
            batch.forEach { processRecord(it.id, force = false) }
            kotlinx.coroutines.yield()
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
            if (batch.isEmpty()) return
            batch.forEach { processRecord(it.id,force = true); progress(++done,total) }
            after = batch.last().id
            kotlinx.coroutines.yield()
        }
    }
    suspend fun confirmManual(first: Long, second: Long) = processing.withLock {
        db.withTransaction {
            val a = requireNotNull(dao.transaction(first)); val b = requireNotNull(dao.transaction(second))
            require(a.id != b.id && a.status == "ACTIVE" && b.status == "ACTIVE")
            require(a.amount == b.amount && a.currency == b.currency && a.direction != b.direction)
            require(dao.membership(first) == null && dao.membership(second) == null)
            val pair = UUID.randomUUID().toString()
            listOf(a,b).forEach { dao.linkTransfer(TransferLink(it.id,pair,"INTERNAL_TRANSFER",Instant.now().toEpochMilli(),it.status)) }
        }
    }
    suspend fun clearAll() = intake.withLock {
        epoch.incrementAndGet()
        invalidateIntake()
        processing.withLock { db.withTransaction {
            dao.clearTransactions(); dao.clearRaw(); dao.clearRules(); dao.clearCategories(); dao.clearBudgets(); dao.clearRecurring()
            dao.seedCategories(DefaultCategories.values)
        } }
    }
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
