package com.hipeteam.autoledger.data.repository

import androidx.room.withTransaction
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.category.CategoryRules
import com.hipeteam.autoledger.export.CsvExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.map
import java.io.OutputStream
import java.io.File
import java.time.*
import java.util.UUID

data class HistoryFilter(val source: String = "", val type: String = "", val category: String = "",
    val status: String = "", val search: String = "", val start: Long = Long.MIN_VALUE,
    val end: Long = Long.MAX_VALUE, val page: Int = 0, val account: String = "",
    val minAmount: Long = 0, val maxAmount: Long = 0)

data class TransactionDetail(val transaction: TransactionEntity, val raw: List<RawNotificationEntity>, val relation: TransferLink?, val recurringPayment: RecurringPayment? = null)

class LedgerRepository(private val db: AutoLedgerDatabase,private val snapshotDirectory: File = File(requireNotNull(System.getProperty("java.io.tmpdir")))) {
    private val dao = db.ledgerDao()
    val categories = dao.observeCategories()
    val rules = dao.observeRules()
    val accounts = dao.observeAccounts()
    val provisionalCount = dao.provisionalCount()
    val uncategorizedCount = dao.uncategorizedCount()
    fun checkpoint(key: String) = dao.checkpoint(key)
    fun accountBalance(value: AccountCheckpoint,end: Long) = dao.accountMovement(value.id,value.asOf,end)
        .map { Math.addExact(value.balance,it) }
    suspend fun saveCheckpoint(key: String,balance: Long,asOf: Long) = db.withTransaction {
        require(key.length in 2..240 && key.contains('|') && asOf in 0..System.currentTimeMillis())
        dao.saveCheckpoint(AccountCheckpoint(key,balance,asOf))
    }
    suspend fun confirmProvisional(id: Long) = db.withTransaction {
        val old = requireNotNull(dao.transaction(id))
        require(old.status == "ACTIVE" && dao.membership(id) == null)
        if(old.bookingState == "PROVISIONAL") dao.updateTransaction(old.copy(bookingState = "CONFIRMED",updatedAt = System.currentTimeMillis()))
    }
    fun accountGroups(separateCards: Boolean) = dao.observeAccountGroups(separateCards)
    suspend fun appAccountKey(key: String): String {
        val source = key.substringBefore('|')
        if(source !in listOf("TPBANK","VIB","MOMO","GENERIC")) return key
        // Preserve a live legacy group; migrate a saved key once its rows have
        // all moved to package-backed groups. This check has no display limit.
        if(key.substringAfter('|',"").startsWith("@app:") && dao.hasLegacyAccountGroup(key)) return key
        if(source == "GENERIC") {
            val pkg = key.substringAfter('|',"").removePrefix("@app:").substringBefore("#card:")
            return if(pkg.isNotBlank()) "APP|$pkg" else key
        }
        val packages = dao.packagesForSource(source)
        return when(packages.size) { 1 -> "APP|${packages.single()}"; 0 -> "$source|@app:"; else -> "" }
    }
    val planning by lazy { PlanningRepository(db,this) }
    fun series(buckets: List<TimeBucket>) = reportSeries(db,buckets)
    /** A draft UUID makes retries idempotent while allowing identical real cash purchases. */
    suspend fun createManual(draftId: String, entry: ManualEntry): Long = db.withTransaction {
        UUID.fromString(draftId)
        ManualEntryValues.validate(entry)
        require(entry.type in listOf("INCOME","EXPENSE","REFUND","TRANSFER"))
        require(entry.category.isNullOrEmpty() || dao.category(entry.category)?.enabled == true)
        val identity = "standalone:$draftId"
        dao.byIdentity(identity)?.let { return@withTransaction it.id }
        val now = Instant.now().toEpochMilli()
        dao.insertTransaction(TransactionEntity(identity = identity, source = "UNKNOWN",accountType = "UNKNOWN",
            accountIdentifier = entry.accountName?.trim()?.ifEmpty { null },transactionTime = entry.occurredAt ?: now,direction = entry.direction,
            amount = entry.amount,currency = "VND",balance = null,availableBalance = null,
            description = entry.description.trim().ifEmpty { null },counterparty = null,transactionId = null,
            category = entry.category?.ifEmpty { null },rawText = "",parserVersion = 0,createdAt = now,updatedAt = now,
            timestampOrigin = "USER_ENTERED",parsedType = entry.type,entryOrigin = "MANUAL",
            categoryOverride = entry.category.orEmpty()))
    }
    fun history(filter: HistoryFilter) = with(filter) {
        dao.history(source,type,category,status,start,end,search,50,page.coerceIn(0,1000000)*50,account,minAmount,maxAmount)
    }
    fun transferChoices(first: Long,page: Int): kotlinx.coroutines.flow.Flow<List<TransferChoice>> =
        dao.transferChoices(first,page.coerceIn(0,1000000)*30)
    fun monthlyBreakdown(start: Long,end: Long) = dao.monthlyBreakdown(start,end)
    fun totals(start: Long, end: Long) = dao.monthTotals(start,end)
    fun categoryTotals(start: Long, end: Long) = dao.monthCategories(start,end)
    suspend fun detail(id: Long,includeEvidence: Boolean = true): TransactionDetail = db.withTransaction {
        TransactionDetail(requireNotNull(dao.transaction(id)), if(includeEvidence) dao.evidenceRecords(id) else emptyList(), dao.membership(id),dao.paymentOccurrence(id))
    }
    suspend fun edit(id: Long, type: String, category: String?, description: String, ignored: Boolean, manualAmount: Long? = null, ownershipConfirmed: Boolean = false, manualDirection: String? = null,rememberCategory: Boolean = false) = db.withTransaction {
        val old = requireNotNull(dao.transaction(id))
        val direction = manualDirection ?: old.direction
        require(manualDirection == null || old.entryOrigin == "MANUAL" && manualDirection in listOf("CREDIT","DEBIT"))
        require(type in listOf("INCOME","EXPENSE","TRANSFER","REFUND","UNKNOWN"))
        require(type !in listOf("INCOME","REFUND") || direction == "CREDIT")
        require(type != "EXPENSE" || direction == "DEBIT")
        require(type != "TRANSFER" || old.effectiveType() == "TRANSFER" || ownershipConfirmed)
        require(dao.membership(id) == null) { "Unlink this transaction before editing" }
        require(dao.paymentOccurrence(id) == null || (!ignored && type == old.effectiveType() && direction == old.direction && (manualAmount == null || manualAmount == old.amount))) { "Recurring payment accounting fields are locked" }
        // An archived selection may be retained while editing notes/type; it cannot be newly assigned.
        val selectedCategory = category?.takeIf { it.isNotEmpty() }?.let { dao.category(it) }
        require(category.isNullOrEmpty() || selectedCategory != null &&
            (selectedCategory.enabled || category == (old.categoryOverride ?: old.category)))
        require(description.length <= 2000)
        require(manualAmount == null || old.entryOrigin == "MANUAL" && manualAmount > 0L)
        if(rememberCategory && selectedCategory?.enabled == true && category != (old.categoryOverride ?: old.category) && old.entryOrigin == "PARSER") {
            val pattern = old.description?.trim().orEmpty()
            val genericDescriptions = setOf("giao dich the tin dung", "giao dich the", "thanh toan", "giao dich", "gd qua the", "chuyen tien")
            if(!genericDescriptions.contains(pattern.lowercase()) && pattern.length in 3..200) {
                val normalized = com.hipeteam.autoledger.transaction.normalize.ParsingValues.normalize(pattern)
                val existing = dao.enabledRules().firstOrNull { it.source == old.source && it.operator == "EQUALS" &&
                    com.hipeteam.autoledger.transaction.normalize.ParsingValues.normalize(it.pattern).equals(normalized,true) }
                // An existing explicit rule is never silently rewritten by a transaction edit.
                if(existing == null) dao.saveRule(CategoryRuleEntity(categoryId = selectedCategory.id,pattern = pattern,operator = "EQUALS",source = old.source,priority = -100))
            }
        }
        dao.updateTransaction(old.copy(typeOverride = type, categoryOverride = category.orEmpty(),
            descriptionOverride = description.trim(), amount = manualAmount ?: old.amount,direction = direction,status = if (ignored) "IGNORED" else "ACTIVE", updatedAt = Instant.now().toEpochMilli()))
    }
    suspend fun resetOverrides(id: Long) = db.withTransaction {
        val old = requireNotNull(dao.transaction(id))
        require(dao.membership(id) == null)
        require(old.entryOrigin != "MANUAL")
        require(dao.paymentOccurrence(id) == null || old.parsedType == old.effectiveType()) { "Recurring payment type is locked" }
        dao.updateTransaction(old.copy(typeOverride = null, categoryOverride = null, descriptionOverride = null,
            status = "ACTIVE", updatedAt = Instant.now().toEpochMilli()))
    }
    suspend fun saveCategory(id: String?, name: String) = db.withTransaction {
        require(name.trim().length in 1..80)
        val old = id?.let { dao.category(it) }
        require(old?.isDefault != true)
        dao.saveCategory(CategoryEntity(id ?: UUID.randomUUID().toString(),name.trim(), enabled = old?.enabled ?: true))
    }
    suspend fun enableCategory(id: String, enabled: Boolean) = db.withTransaction {
        val old = requireNotNull(dao.category(id))
        dao.saveCategory(old.copy(enabled = enabled))
    }
    suspend fun saveRule(rule: CategoryRuleEntity) = db.withTransaction {
        require(dao.category(rule.categoryId)?.enabled == true)
        require(rule.pattern.trim().length in 1..200)
        require(rule.operator in listOf("CONTAINS","EQUALS"))
        require(rule.source == null || rule.source in listOf("TPBANK","VIB","MOMO","GENERIC"))
        dao.saveRule(rule.copy(pattern = rule.pattern.trim()))
    }
    suspend fun deleteRule(id: Long) = dao.deleteRule(id)
    suspend fun applyRules() {
        val through = dao.maxTransactionId() ?: return
        var after = 0L
        while (true) {
            val last = db.withTransaction {
                val rows = dao.ruleBatch(after,through)
                if(rows.isEmpty()) return@withTransaction null
                val match = CategoryRules.matcher(dao.enabledRules())
                val enabledCategories = dao.enabledCategoryIds().toSet()
                val hiddenCategories = dao.hiddenCategoryIds().toSet()
                val now = Instant.now().toEpochMilli()
                rows.forEach { current ->
                    val matched = match(current.source,current.description) ?: current.parsedCategory
                        ?: com.hipeteam.autoledger.category.AutomaticCategories.category(current.description,current.type)
                    val category = current.category?.takeIf { it in hiddenCategories }
                        ?: matched?.takeIf { it in enabledCategories }
                    dao.updateDerivedCategory(current.id,category,now)
                }
                rows.last().id
            }
            after = last ?: return
            yield()
        }
    }
    suspend fun export(output: OutputStream, start: Long, end: Long, zone: ZoneId) = withContext(Dispatchers.IO) {
        require(start < end)
        output.use { destination ->
        val snapshot = File.createTempFile("ledger-export-",".csv",snapshotDirectory)
        try {
        // Materialize a consistent snapshot locally, then release Room before external writes.
        db.withTransaction { snapshot.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF")
            writer.write(CsvExport.row(listOf("id","source","type","status","direction","amount_vnd","currency",
                "occurred_at_utc","reporting_timezone","category","description","booking_state")))
            val through = dao.maxTransactionId() ?: 0L
            var after = 0L
            while (true) {
                val rows = dao.exportBatch(after,through,start,end)
                if (rows.isEmpty()) break
                rows.forEach { t ->
                    val type = t.type
                    writer.write(CsvExport.row(listOf(t.id.toString(),t.source,type,t.status,t.direction,t.amount.toString(),
                        t.currency,Instant.ofEpochMilli(t.transactionTime).toString(),zone.id,
                        t.category.orEmpty(),t.description.orEmpty(),t.bookingState)))
                }
                after = rows.last().id
                yield()
            }
        } }
        snapshot.inputStream().use { input ->
            val buffer = ByteArray(32768)
            while(true) {
                val size = input.read(buffer)
                if(size < 0) break
                yield()
                destination.write(buffer,0,size)
            }
        }
        } finally { snapshot.delete() }
        }
    }
}
