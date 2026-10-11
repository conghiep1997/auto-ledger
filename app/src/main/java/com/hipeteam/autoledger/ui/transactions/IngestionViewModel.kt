package com.hipeteam.autoledger.ui.transactions

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.ledger.CatalogReadState
import com.hipeteam.autoledger.ui.ledger.readCatalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import com.hipeteam.autoledger.transaction.transfer.InternalTransferMatcher
import com.hipeteam.autoledger.transaction.transfer.RelationCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class IngestionViewModel(
    private val notifications: NotificationRepository,
    private val settings: SettingsRepository,
    val captureStatus: StateFlow<String>,
    private val savedState: SavedStateHandle,
    val captureConnected: StateFlow<Boolean> = MutableStateFlow(false),
    val captureWaiting: StateFlow<Int> = MutableStateFlow(0),
    private val recoverCaptureInbox: suspend () -> Unit = { notifications.resumePending() },
    val captureQuarantined: StateFlow<Int> = MutableStateFlow(0),
) : ViewModel() {
    val reviewDraft: android.os.Bundle? get() = savedState["reviewDraft"]
    fun saveReviewDraft(draft: android.os.Bundle) {
        if(draft.getLong("id") == mutableReview.value?.raw?.id) savedState["reviewDraft"] = draft
    }
    private fun clearReviewState() { savedState.remove<Long>("reviewId"); savedState.remove<android.os.Bundle>("reviewDraft") }
    private val sharing = SharingStarted.WhileSubscribed(5000)
    private val readRetry = MutableStateFlow(0)
    fun retryReads() { readRetry.value++ }
    val health = notifications.health.mapLatest { listOf(it) }.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val lastConfirmedCapture = notifications.lastConfirmedCapture.mapLatest { listOf(it) }.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val sourceCaptureProgress = notifications.sourceCaptureProgress.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val orderDecisionFailed = notifications.orderDecisionFailed
    fun recoverPending() = action(cancellable = true) { notifications.completeLearnedSources(settings); recoverCaptureInbox() }
    val transactionReadState = notifications.transactions.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val transactions = transactionReadState.mapLatest { it.values }.stateIn(viewModelScope,sharing,emptyList())
    val momoReadState = notifications.momoPreviews.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    val rawReadState = notifications.rawPreviews.readCatalog(readRetry)
        .stateIn(viewModelScope,sharing,CatalogReadState())
    private val mutableRawDetail = MutableStateFlow<com.hipeteam.autoledger.data.db.RawNotificationEntity?>(null)
    val rawDetail = mutableRawDetail.asStateFlow()
    fun closeRawDetail() { mutableRawDetail.value = null }
    fun openRawDetail(id: Long) = action { mutableRawDetail.value = notifications.rawDetail(id) }
    val sources = settings.sources.stateIn(viewModelScope, sharing, emptyMap())
    val amountsHidden = settings.amountsHidden.stateIn(viewModelScope,sharing,true)
    fun setAmountsHidden(value: Boolean) = action { settings.setAmountsHidden(value) }
    val sourceSetupPrompt = settings.sourceSetupPrompt.mapLatest<Boolean,Boolean?> { it }.stateIn(viewModelScope,sharing,null)
    fun dismissSourceSetup() = action { settings.dismissSourceSetup() }
    private val mutableSourceAddError = MutableStateFlow(false)
    val sourceAddError = mutableSourceAddError.asStateFlow()
    fun addSourceApps(apps: List<com.hipeteam.autoledger.source.InstalledSourceApp>) {
        mutableSourceAddError.value = false
        action {
            try { settings.addSourceApps(apps) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutableSourceAddError.value = true; throw e }
        }
    }
    val extendedSources = settings.extendedSources.stateIn(viewModelScope,sharing,emptyList())
    fun saveExtendedSource(source: com.hipeteam.autoledger.source.ExtendedSource) = action { settings.saveExtendedSource(source) }
    suspend fun previewTemplate(source: com.hipeteam.autoledger.source.ExtendedSource) = notifications.previewTemplate(source)
    fun removeExtendedSource(packageName: String) = action { settings.removeExtendedSource(packageName) }
    val reviewCount = readRetry.flatMapLatest { notifications.reviewCount.catch {
        mutableMessage.value = tr(R.string.ui_khong_oc_uoc_so_thong_bao_can); emit(0)
    } }.stateIn(viewModelScope,sharing,0)
    private val mutableReviewPage = MutableStateFlow(0)
    private val mutableDismissed = MutableStateFlow(false)
    val reviewPage = mutableReviewPage.asStateFlow()
    val dismissed = mutableDismissed.asStateFlow()
    val reviewReadState = combine(reviewPage,dismissed) { page,hidden -> page to hidden }.flatMapLatest { (page,hidden) ->
        notifications.reviewPreviews(hidden,page).readCatalog(readRetry)
    }.stateIn(viewModelScope,sharing,CatalogReadState())
    private val mutableReview = MutableStateFlow<com.hipeteam.autoledger.data.repository.NotificationReview?>(null)
    private val mutableReviewError = MutableStateFlow<String?>(null)
    val review = mutableReview.asStateFlow()
    val reviewError = mutableReviewError.asStateFlow()
    init {
        savedState.get<Long>("reviewId")?.let { id ->
            viewModelScope.launch {
                try {
                    val restored = notifications.reviewDetail(id)
                    if(restored.raw.reviewState == "OPEN" && restored.raw.parseStatus != "PARSED") mutableReview.value = restored
                    else clearReviewState()
                } catch(e: CancellationException) { throw e }
                catch(_: Exception) { clearReviewState() }
            }
        }
    }
    val totals = notifications.totals.stateIn(viewModelScope, sharing, AccountingTotals(0, 0, 0))
    val suggestions = transactions.mapLatest { records ->
        withContext(Dispatchers.Default) { InternalTransferMatcher.suggestions(records, emptySet()) }
    }.stateIn(viewModelScope, sharing, emptyList())
    private val mutableMessage = MutableStateFlow<String?>(null)
    private val mutableBusy = MutableStateFlow(false)
    val message = mutableMessage.asStateFlow()
    val busy = mutableBusy.asStateFlow()
    private val mutableCanCancel = MutableStateFlow(false)
    val canCancel = mutableCanCancel.asStateFlow()
    private var actionJob: Job? = null

    private fun action(cancellable: Boolean = false, task: suspend () -> Unit) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        mutableCanCancel.value = cancellable
        actionJob = viewModelScope.launch {
            try { task(); mutableMessage.value = tr(R.string.ui_a_cap_nhat) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableMessage.value = tr(R.string.ui_khong_the_cap_nhat_kiem_tra_package) }
            finally { mutableBusy.value = false; mutableCanCancel.value = false }
        }
    }
    fun dismissMessage() { mutableMessage.value = null }
    fun setPackage(source: TransactionSource, name: String) = action { settings.setPackage(source, name) }
    private val mutableProgress = MutableStateFlow("")
    val progress = mutableProgress.asStateFlow()
    fun reprocess(filter: com.hipeteam.autoledger.data.repository.ReprocessFilter = com.hipeteam.autoledger.data.repository.ReprocessFilter()) = action(cancellable = true) {
        notifications.reprocess(filter) { done,total -> mutableProgress.value = tr(R.string.ui_a_xu_ly_thong_bao, done, total) }
    }
    fun cancelReprocess() {
        if (!mutableCanCancel.value) return
        mutableMessage.value = tr(R.string.ui_a_dung_xu_ly_lai_du_lieu)
        actionJob?.cancel()
    }
    fun confirm(candidate: RelationCandidate) = action { notifications.confirm(candidate) }
    fun unlink(id: Long) = action { notifications.unlink(id) }
    fun deleteAllRaw() = action {
        notifications.deleteAllRaw()
        closeRawDetail()
        mutableReviewPage.value = 0
    }
    fun deleteRaw(id: Long) = action {
        notifications.deleteRaw(id)
        if (mutableRawDetail.value?.id == id) closeRawDetail()
    }
    fun showDismissed(value: Boolean) { mutableDismissed.value = value; mutableReviewPage.value = 0 }
    fun changeReviewPage(value: Int) { mutableReviewPage.value = value.coerceIn(0,1000000) }
    fun closeReview() { if(!busy.value) { clearReviewState(); mutableReview.value = null; mutableReviewError.value = null } }
    private fun reviewAction(task: suspend () -> Unit) {
        if(busy.value) return
        mutableBusy.value = true
        mutableReviewError.value = null
        actionJob = viewModelScope.launch {
            try { task() }
            catch(e: CancellationException) { throw e }
            catch(e: IllegalArgumentException) { mutableReviewError.value = e.message?.let(com.hipeteam.autoledger.i18n.AppText::localizeMessage) ?: tr(R.string.ui_kiem_tra_lai_thong_tin_nhap) }
            catch(_: Exception) { mutableReviewError.value = tr(R.string.ui_chua_luu_uoc_kiem_tra_dung_luong) }
            finally { mutableBusy.value = false }
        }
    }
    fun openReview(id: Long) = reviewAction { mutableReview.value = notifications.reviewDetail(id); savedState["reviewId"] = id }
    fun confirmNotification(id: Long,entry: com.hipeteam.autoledger.data.repository.ManualEntry) = reviewAction {
        notifications.confirmNotification(id,entry)
        clearReviewState()
        mutableReview.value = null
        mutableMessage.value = tr(R.string.ui_a_ghi_nhan_giao_dich_do_ban)
    }
    fun confirmAndLearn(id: Long,entry: com.hipeteam.autoledger.data.repository.ManualEntry,source: com.hipeteam.autoledger.source.ExtendedSource) = reviewAction {
        notifications.confirmNotification(id,entry,source)
        clearReviewState(); mutableReview.value = null
        try {
            notifications.completeLearnedSources(settings)
            mutableMessage.value = tr(R.string.learning_confirmed)
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { mutableMessage.value = tr(R.string.learning_activation_pending) }
    }
    fun dismissNotification(id: Long, dismissed: Boolean) = reviewAction {
        notifications.dismissNotification(id,dismissed)
        clearReviewState()
        mutableReview.value = null
        mutableMessage.value = if(dismissed) tr(R.string.ui_a_bo_qua_co_the_khoi_phuc) else tr(R.string.ui_a_ua_thong_bao_ve_muc_can)
    }
    fun acknowledgeReview(id: Long) = reviewAction {
        notifications.acknowledgeReview(id)
        clearReviewState()
        mutableReview.value = null
        mutableMessage.value = tr(R.string.ui_a_kiem_tra_giu_nguyen_giao_dich)
    }
}
