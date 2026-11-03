package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.OutputStream
import java.time.*

data class MonthlyReport(val totals: AccountingTotals?, val categories: List<CategoryTotal> = emptyList(), val error: Boolean = false, val previousTotals: AccountingTotals? = null)
enum class LedgerDialog { CATEGORY, RULE, HIDE_CATEGORY, APPLY_RULES, TRANSFER, ZONE, CLEANUP, DELETE_ALL, MANUAL_ENTRY, BUDGET, RECURRING, RECONCILE, RECURRING_PAYMENT }
enum class DialogSaveStatus { IDLE, SAVING, SAVED, ERROR, CANCELLED }
data class DialogSaveState(val dialog: LedgerDialog? = null, val status: DialogSaveStatus = DialogSaveStatus.IDLE)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LedgerViewModel(private val ledger: LedgerRepository, private val notifications: NotificationRepository,
    private val settings: SettingsRepository,
    private val backup: com.hipeteam.autoledger.backup.EncryptedBackup? = null) : ViewModel() {
    private val sharing = SharingStarted.WhileSubscribed(5000)
    private val dataRetry = MutableStateFlow(0)
    val zone = settings.reportingZone.stateIn(viewModelScope,sharing,"Asia/Ho_Chi_Minh")
    val amountsHidden = settings.amountsHidden.stateIn(viewModelScope,sharing,true)
    val separateCards = settings.separateCards.stateIn(viewModelScope,sharing,false)
    val remindersEnabled = settings.remindersEnabled.stateIn(viewModelScope,sharing,false)
    fun setRemindersEnabled(value: Boolean) = task(success = null) { settings.setRemindersEnabled(value) }
    val provisionalReadState = ledger.provisionalCount.map { listOf(it) }.readCatalog(dataRetry).stateIn(viewModelScope,sharing,CatalogReadState())
    val uncategorizedReadState = ledger.uncategorizedCount.map { listOf(it) }.readCatalog(dataRetry).stateIn(viewModelScope,sharing,CatalogReadState())
    val provisionalCount = provisionalReadState.map { it.values.singleOrNull() ?: 0 }.stateIn(viewModelScope,sharing,0)
    val uncategorizedCount = uncategorizedReadState.map { it.values.singleOrNull() ?: 0 }.stateIn(viewModelScope,sharing,0)
    fun checkpoint(key: String) = ledger.checkpoint(key)
    fun accountBalance(value: AccountCheckpoint,end: Long) = ledger.accountBalance(value,end)
    fun saveCheckpoint(key: String,balance: Long,asOf: Long) = task(dialog = LedgerDialog.RECONCILE) { ledger.saveCheckpoint(key,balance,asOf) }
    fun confirmProvisional(id: Long) = task { ledger.confirmProvisional(id); mutableDetail.value = ledger.detail(id,false) }
    fun recurringCandidates(plan: RecurringEntryEntity) = ledger.planning.candidates(plan,plan.nextDate,ZoneId.of(zone.value))
    fun matchRecurring(id: String,date: String,payment: Long) = task(dialog = LedgerDialog.RECURRING_PAYMENT) { ledger.planning.match(id,date,payment,ZoneId.of(zone.value)) }
    fun setSeparateCards(value: Boolean) = task(success = null) {
        settings.setSeparateCards(value)
        setFilter(filter.value.copy(account = "",page = 0))
    }
    // Display privacy must remain available during a long-running ledger operation.
    fun setAmountsHidden(value: Boolean) { viewModelScope.launch {
        try { settings.setAmountsHidden(value) }
        catch(e: CancellationException) { throw e }
        catch(_: Exception) { mutableMessage.value = tr(R.string.selection_save_failed) }
    } }
    private val mutableRange = MutableStateFlow(ReportRange(date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))))
    val range = mutableRange.asStateFlow()
    fun choosePeriod(period: ReportPeriod) {
        val today = LocalDate.now(ZoneId.of(zone.value))
        val (start,end) = range.value.dates()
        val date = if(period in listOf(ReportPeriod.DAY,ReportPeriod.WEEK) && today >= start && today < end) today else range.value.date
        selectionEdited = true
        mutableRange.value = range.value.copy(period = period,date = date)
    }
    fun shiftPeriod(delta: Long) {
        selectionEdited = true
        mutableRange.value = range.value.shift(delta)
        mutableMonth.value = YearMonth.from(range.value.date)
    }
    fun customPeriod(from: String,to: String) {
        val start = LocalDate.parse(from); val end = LocalDate.parse(to)
        require(end >= start && start.year in 1970..9998 && end.year in 1970..9998)
        selectionEdited = true; mutableRange.value = ReportRange(ReportPeriod.CUSTOM,start,end)
        mutableMonth.value = YearMonth.from(start)
    }
    fun createManual(draftId: String,entry: ManualEntry) = task(dialog = LedgerDialog.MANUAL_ENTRY) { ledger.createManual(draftId,entry) }
    val retention = settings.retentionDays.stateIn(viewModelScope,sharing,0)
    private val catalogRetry = MutableStateFlow(0)
    val categoryReadState = ledger.categories.readCatalog(catalogRetry).stateIn(viewModelScope,sharing,CatalogReadState())
    val ruleReadState = ledger.rules.readCatalog(catalogRetry).stateIn(viewModelScope,sharing,CatalogReadState())
    val categories = categoryReadState.map { it.values }.stateIn(viewModelScope,sharing,emptyList())
    val rules = ruleReadState.map { it.values }.stateIn(viewModelScope,sharing,emptyList())
    val accountReadState = settings.separateCards.flatMapLatest { ledger.accountGroups(it).readCatalog(catalogRetry) }.stateIn(viewModelScope,sharing,CatalogReadState())
    val recurringReadState = ledger.planning.recurring.readCatalog(catalogRetry).stateIn(viewModelScope,sharing,CatalogReadState())
    val budgetReadState = combine(range,zone) { range,zone -> YearMonth.from(range.date) to ZoneId.of(zone) }
        .flatMapLatest { (month,zone) -> ledger.planning.budgetProgress(month,zone).readCatalog(catalogRetry) }
        .stateIn(viewModelScope,sharing,CatalogReadState())
    fun saveBudget(value: BudgetEntity) = task(dialog = LedgerDialog.BUDGET) { ledger.planning.saveBudget(value) }
    fun removeBudget(id: String) = task { ledger.planning.removeBudget(id) }
    fun saveRecurring(value: RecurringEntryEntity) = task(dialog = LedgerDialog.RECURRING) { ledger.planning.saveRecurring(value) }
    fun removeRecurring(id: String) = task { ledger.planning.removeRecurring(id) }
    fun postRecurring(id: String,date: String,recordSeparatePayment: Boolean = false) = task(dialog = LedgerDialog.RECURRING_PAYMENT) { ledger.planning.post(id,date,ZoneId.of(zone.value),recordSeparatePayment) }
    fun skipRecurring(id: String,date: String) = task { ledger.planning.skip(id,date) }
    fun transferChoices(first: Long,page: Int): Flow<List<TransferChoice>> = ledger.transferChoices(first,page)
    fun retryCatalog() { catalogRetry.update { it + 1 } }
    private val mutableMonth = MutableStateFlow(YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh")))
    private val mutableFilter = MutableStateFlow(HistoryFilter())
    private var selectionEdited = false
    val month = mutableMonth.asStateFlow()
    val filter = mutableFilter.asStateFlow()
    val previousSpending = combine(range,zone,dataRetry) { r,z,_ -> r.shift(-1).bounds(ZoneId.of(z)) }
        .flatMapLatest { (start,end) -> ledger.totals(start,end).map { listOf(AccountingTotals.fromTotals(it).expenses) }.readCatalog(dataRetry) }
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val chartReadState = combine(range,zone) { range,zone -> range to zone }
        .flatMapLatest { (range,zone) ->
            flow {
                val buckets = range.buckets(ZoneId.of(zone))
                if(buckets.isEmpty()) emit(emptyList<ChartPoint>()) else emitAll(ledger.series(buckets))
            }.readCatalog(dataRetry)
        }
        .stateIn(viewModelScope,sharing,CatalogReadState())
    fun retryData() { dataRetry.update { it + 1 } }
    val historyReadState = filter.debounce(200).flatMapLatest { selected ->
        ledger.history(selected).readCatalog(dataRetry)
    }.stateIn(viewModelScope,sharing,CatalogReadState())
    val history = historyReadState.map { it.values }.stateIn(viewModelScope,sharing,emptyList())
    val report = combine(range,zone,dataRetry) { r,z,_ ->
        val zoneId = ZoneId.of(z)
        val currentBounds = r.bounds(zoneId)
        val prevBounds = r.shift(-1).bounds(zoneId)
        Triple(currentBounds, prevBounds, r)
    }.flatMapLatest { (currentBounds, prevBounds, _) ->
        val (start, end) = currentBounds
        val (prevStart, prevEnd) = prevBounds
        combine(
            ledger.monthlyBreakdown(start, end),
            ledger.monthlyBreakdown(prevStart, prevEnd)
        ) { groups, prevGroups ->
            val types = groups.groupBy { it.type }.map { (type,rows) ->
                com.hipeteam.autoledger.transaction.model.TypeTotal(type,rows.fold(0L) { sum,row -> Math.addExact(sum,row.total) })
            }
            val prevTypes = prevGroups.groupBy { it.type }.map { (type,rows) ->
                com.hipeteam.autoledger.transaction.model.TypeTotal(type,rows.fold(0L) { sum,row -> Math.addExact(sum,row.total) })
            }
            val computed = AccountingTotals.fromTotals(types)
            val prevComputed = AccountingTotals.fromTotals(prevTypes)
            computed.net
            MonthlyReport(
                totals = computed,
                categories = groups.filter { it.type in listOf("EXPENSE","REFUND") }.sortedByDescending { it.total },
                previousTotals = prevComputed
            )
        }.onStart { emit(MonthlyReport(null)) }.catch { emit(MonthlyReport(null,error = true)) }
    }.stateIn(viewModelScope,sharing,MonthlyReport(null))
    private val mutableMessage = MutableStateFlow<String?>(null)
    private val mutableBusy = MutableStateFlow(false)
    private val mutableDetail = MutableStateFlow<TransactionDetail?>(null)
    private val mutableCanCancel = MutableStateFlow(false)
    private val mutableDialogSave = MutableStateFlow(DialogSaveState())
    val message = mutableMessage.asStateFlow()
    val busy = mutableBusy.asStateFlow()
    val detail = mutableDetail.asStateFlow()
    val canCancel = mutableCanCancel.asStateFlow()
    val dialogSave = mutableDialogSave.asStateFlow()
    fun prepareDialog(dialog: LedgerDialog) {
        if (!busy.value && dialogSave.value.dialog != dialog) mutableDialogSave.value = DialogSaveState(dialog)
    }
    fun dismissDialog(dialog: LedgerDialog) {
        if (!busy.value && dialogSave.value.dialog == dialog) mutableDialogSave.value = DialogSaveState()
    }
    fun dismissMessage() { mutableMessage.value = null }
    fun closeDetail() { mutableDetail.value = null }
    fun showRecentHistory() { setFilter(HistoryFilter(status = "ACTIVE")) }
    fun showMonthHistory() {
        val (start,end) = range.value.bounds(ZoneId.of(zone.value))
        setFilter(HistoryFilter(start = start,end = end,status = "ACTIVE"))
    }
    fun showChartHistory(bucket: TimeBucket,type: String = "") {
        setFilter(HistoryFilter(start = bucket.start,end = bucket.end,status = "ACTIVE",type = type))
    }
    fun shiftMonth(delta: Long) { selectionEdited = true; mutableMonth.value = month.value.plusMonths(delta); mutableRange.value = ReportRange(date = month.value.atDay(1)) }
    fun setFilter(value: HistoryFilter) { selectionEdited = true; mutableFilter.value = value.copy(page = value.page.coerceIn(0,1000000),search = value.search.take(2000)) }
    init {
        viewModelScope.launch {
            try {
                val saved = settings.ledgerSelection.first()
                val currentZone = try { ZoneId.of(settings.reportingZone.first()) } catch (_: Exception) { ZoneId.of("Asia/Ho_Chi_Minh") }
                val currentMonth = YearMonth.now(currentZone)
                val today = LocalDate.now(currentZone)
                if (!selectionEdited) {
                    val isRecentRecreation = saved.savedAt > 0L && (System.currentTimeMillis() - saved.savedAt in 0..120_000L)
                    val targetMonth = if (isRecentRecreation) {
                        saved.month?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: currentMonth
                    } else currentMonth
                    mutableMonth.value = targetMonth
                    if (saved.period == "CUSTOM" && saved.anchor != null && saved.customEnd != null) {
                        mutableRange.value = ReportRange(ReportPeriod.CUSTOM, LocalDate.parse(saved.anchor), LocalDate.parse(saved.customEnd))
                    } else {
                        val period = runCatching { ReportPeriod.valueOf(saved.period) }.getOrDefault(ReportPeriod.MONTH)
                        val anchorDate = if (isRecentRecreation && saved.anchor != null) {
                            runCatching { LocalDate.parse(saved.anchor) }.getOrDefault(today)
                        } else today
                        mutableRange.value = ReportRange(period, date = anchorDate, endDate = anchorDate)
                    }
                    val selectedAccount = saved.filter.account
                    val appAccount = if(!settings.separateCards.first()) ledger.appAccountKey(selectedAccount) else selectedAccount
                    if(!selectionEdited) mutableFilter.value = saved.filter.copy(account = appAccount)
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { mutableMessage.value = tr(R.string.selection_restore_failed) }
            combine(month,filter,range) { m,f,r -> com.hipeteam.autoledger.settings.LedgerSelection(m.toString(),f,r.period.name,r.date.toString(),r.endDate.toString(),System.currentTimeMillis()) }
                .distinctUntilChanged().debounce(400).collect { selected ->
                    try { settings.saveLedgerSelection(selected) } catch (e: CancellationException) { throw e } catch (_: Exception) { mutableMessage.value = tr(R.string.selection_save_failed) }
                }
        }
    }
    private var job: Job? = null
    private fun task(cancellable: Boolean = false,success: String? = tr(R.string.ui_a_luu),dialog: LedgerDialog? = null,
        failure: String = tr(R.string.ui_khong_the_thuc_hien_kiem_tra_du),block: suspend () -> Unit) {
        if (busy.value) { mutableMessage.value = tr(R.string.ui_ang_co_tac_vu_khac_thu_lai); return }
        mutableBusy.value = true
        mutableCanCancel.value = cancellable
        if (dialog != null) mutableDialogSave.value = DialogSaveState(dialog,DialogSaveStatus.SAVING)
        job = viewModelScope.launch {
            try {
                mutableMessage.value = null; block()
                if(mutableMessage.value == null) mutableMessage.value = success
                if (dialog != null) mutableDialogSave.value = DialogSaveState(dialog,DialogSaveStatus.SAVED)
            } catch (e: CancellationException) {
                if (dialog != null) mutableDialogSave.value = DialogSaveState(dialog,DialogSaveStatus.CANCELLED)
                throw e
            } catch (_: Exception) {
                mutableMessage.value = failure
                if (dialog != null) mutableDialogSave.value = DialogSaveState(dialog,DialogSaveStatus.ERROR)
            } finally { mutableBusy.value = false; mutableCanCancel.value = false }
        }
    }
    fun cancel() { if(!canCancel.value) return; job?.cancel(); mutableMessage.value = tr(R.string.ui_a_dung_du_lieu_a_luu_uoc) }
    fun open(id: Long) = task(success = null) { mutableDetail.value = ledger.detail(id,includeEvidence = false) }
    fun loadEvidence(id: Long) = task(success = null) {
        val loaded = ledger.detail(id)
        if (mutableDetail.value?.transaction?.id == id) mutableDetail.value = loaded
    }
    fun edit(id: Long,type: String,category: String?,description: String,ignored: Boolean,manualAmount: Long? = null,ownershipConfirmed: Boolean = false,manualDirection: String? = null,rememberCategory: Boolean = false) = task {
        ledger.edit(id,type,category,description,ignored,manualAmount,ownershipConfirmed,manualDirection,rememberCategory); mutableDetail.value = null
    }
    fun resetOverrides(id: Long) = task { ledger.resetOverrides(id); mutableDetail.value = null }
    fun unlink(id: Long) = task { notifications.unlink(id); mutableDetail.value = ledger.detail(id,includeEvidence = false) }
    fun link(first: Long, second: Long) = task(dialog = LedgerDialog.TRANSFER) { notifications.confirmManual(first,second) }
    fun category(id: String?,name: String) = task(dialog = LedgerDialog.CATEGORY) { ledger.saveCategory(id,name) }
    fun enableCategory(category: CategoryEntity) = task { ledger.enableCategory(category.id,!category.enabled) }
    fun hideCategory(id: String) = task(dialog = LedgerDialog.HIDE_CATEGORY) { ledger.enableCategory(id,false) }
    fun rule(rule: CategoryRuleEntity) = task { ledger.saveRule(rule) }
    fun saveRule(rule: CategoryRuleEntity) = task(dialog = LedgerDialog.RULE) { ledger.saveRule(rule) }
    fun deleteRule(id: Long) = task { ledger.deleteRule(id) }
    fun applyRules() = task(cancellable = true,dialog = LedgerDialog.APPLY_RULES) { ledger.applyRules() }
    fun setZone(value: String) = task(dialog = LedgerDialog.ZONE) { settings.setZone(value) }
    fun setRetention(value: Int) = task { settings.setRetention(value) }
    fun cleanup() = task(cancellable = true,dialog = LedgerDialog.CLEANUP) {
        val days = settings.retentionDays.first()
        require(days > 0)
        notifications.cleanupRaw(Instant.now().minusSeconds(days*86400L).toEpochMilli())
    }
    fun deleteAll() = task(dialog = LedgerDialog.DELETE_ALL) {
        // Disable capture before clearing history. Explicitly reseed defaults in one Room transaction.
        withContext(NonCancellable) { settings.reset(); notifications.clearAll() }
        mutableDetail.value = null; mutableFilter.value = HistoryFilter()
    }
    fun createBackup(open: () -> OutputStream?,password: CharArray) {
        if(busy.value) { password.fill('\u0000'); return }
        task(cancellable = true,success = tr(R.string.backup_created),failure = tr(R.string.backup_export_failed)) {
            try { withContext(Dispatchers.IO) { requireNotNull(open()).use { requireNotNull(backup).export(it,password) } } } finally { password.fill('\u0000') }
        }
    }
    fun restoreBackup(open: () -> java.io.InputStream?,password: CharArray) {
        if(busy.value) { password.fill('\u0000'); return }
        task(cancellable = true,success = tr(R.string.backup_restored),failure = tr(R.string.backup_restore_failed)) {
            try {
                withContext(Dispatchers.IO) { requireNotNull(open()).use { requireNotNull(backup).restore(it,password) } }
                mutableDetail.value = null; setFilter(HistoryFilter()); retryCatalog(); retryData()
            } finally { password.fill('\u0000') }
        }
    }
    fun backupInterrupted() { mutableMessage.value = tr(R.string.backup_interrupted) }
    fun export(open: () -> OutputStream?, all: Boolean) {
        val selectedRange = range.value
        task(cancellable = true) {
        withContext(Dispatchers.IO) {
            val z = ZoneId.of(settings.reportingZone.first())
            val (start,end) = if (all) Long.MIN_VALUE to Long.MAX_VALUE else selectedRange.bounds(z)
            requireNotNull(open()).use { ledger.export(it,start,end,z) }
        }
        mutableMessage.value = tr(R.string.ui_a_xuat_csv)
        }
    }
    fun dates(from: String,to: String) {
        try {
            val z = ZoneId.of(zone.value)
            val start = if (from.isBlank()) Long.MIN_VALUE else LocalDate.parse(from).atStartOfDay(z).toInstant().toEpochMilli()
            val end = if (to.isBlank()) Long.MAX_VALUE else LocalDate.parse(to).plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
            require(start < end)
            setFilter(filter.value.copy(start = start,end = end,page = 0))
        } catch (_: Exception) { mutableMessage.value = tr(R.string.ui_ngay_phai_co_dang_yyyy_mm_dd) }
    }
    fun amounts(min: Long, max: Long) {
        setFilter(filter.value.copy(minAmount = min, maxAmount = max, page = 0))
    }
    companion object {
        fun bounds(month: YearMonth,zone: ZoneId): Pair<Long,Long> = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
            month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
