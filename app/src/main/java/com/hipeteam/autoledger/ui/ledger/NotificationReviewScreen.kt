package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.categoryLabel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.data.db.CategoryEntity
import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.ui.transactions.IngestionViewModel
import com.hipeteam.autoledger.ui.transactions.CaptureAccessReminder
import com.hipeteam.autoledger.ui.transactions.rememberNotificationAccess
import androidx.compose.ui.platform.testTag
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
internal fun NotificationReviewScreen(capture: IngestionViewModel,showTitle: Boolean = true,hasAccess: () -> Boolean,openAccess: () -> Unit,onHealth: () -> Unit,onBack: () -> Unit) {
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingAll by rememberSaveable { mutableStateOf(false) }
    val access = rememberNotificationAccess(hasAccess)
    val connected by capture.captureConnected.collectAsStateWithLifecycle()
    val waiting by capture.captureWaiting.collectAsStateWithLifecycle()
    val hidden by capture.amountsHidden.collectAsStateWithLifecycle()
    val readState by capture.reviewReadState.collectAsStateWithLifecycle()
    val rows = readState.values
    val page by capture.reviewPage.collectAsStateWithLifecycle()
    val dismissed by capture.dismissed.collectAsStateWithLifecycle()
    val count by capture.reviewCount.collectAsStateWithLifecycle()
    val error by capture.reviewError.collectAsStateWithLifecycle()
    val busy by capture.busy.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().testTag("notification-review-list").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if(!access || !connected) item { CaptureAccessReminder(access,connected,openAccess,onHealth) }
        if(waiting > 0) item {
            Text(tr(R.string.compat_intake_waiting,waiting))
            TextButton(onClick = onHealth) { Text(tr(R.string.health_title)) }
        }
        item {
            TextButton(onClick = onBack) { Text(tr(R.string.ui_quay_lai_giao_dich)) }
            if(showTitle) Text(tr(R.string.ui_thong_bao_can_kiem_tra),style = MaterialTheme.typography.headlineSmall)
            Text(tr(R.string.ui_xac_nhan_noi_dung_truoc_khi_ghi),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { capture.setAmountsHidden(!hidden) },enabled = !busy) {
                Text(tr(if(hidden) R.string.amounts_show else R.string.amounts_hide))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !dismissed,onClick = { capture.showDismissed(false) },label = { Text(tr(R.string.ui_can_kiem_tra, count)) })
                FilterChip(selected = dismissed,onClick = { capture.showDismissed(true) },label = { Text(tr(R.string.ui_a_bo_qua)) })
            }
            TextButton(onClick = { deletingAll = true },enabled = !busy) { Text(tr(R.string.notifications_delete_all)) }
            error?.let { Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(it),color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall) }
        }
        if(readState.status == CatalogReadStatus.ERROR) item {
            Text(tr(R.string.ui_khong_oc_uoc_thong_bao_can_kiem),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = capture::retryReads) { Text(tr(R.string.retry_action)) }
        }
        else if(readState.status == CatalogReadStatus.LOADING) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if(rows.isEmpty()) item {
            EmptyState(if(dismissed) tr(R.string.ui_khong_co_thong_bao_a_bo_qua) else if(!access || !connected || waiting > 0) tr(R.string.review_capture_incomplete) else tr(R.string.ui_a_kiem_tra_het_trang_nay),
                if(page > 0) tr(R.string.ui_quay_ve_trang_truoc_e_xem_cac) else tr(R.string.ui_thong_bao_chua_u_thong_tin_se))
        }
        items(rows,key = { it.id }) { raw ->
            Card(onClick = { capture.openReview(raw.id) },enabled = !busy,modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(notificationSourceName(raw.packageName,raw.source),style = MaterialTheme.typography.labelLarge,color = MaterialTheme.colorScheme.primary)
                        Text(if(dismissed) tr(R.string.ui_a_bo_qua) else tr(R.string.ui_chua_ghi_nhan),style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if(hidden) tr(R.string.ui_thong_bao, raw.id) else raw.title?.ifBlank { null } ?: tr(R.string.ui_thong_bao, raw.id),style = MaterialTheme.typography.titleMedium)
                    Text(if(hidden) tr(R.string.review_hidden_preview) else raw.preview,
                        maxLines = 3,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,style = MaterialTheme.typography.bodyMedium)
                    Text(reviewExplanation(raw.parseStatus,raw.reason,raw.groupSummary),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if(dismissed) tr(R.string.ui_cham_e_khoi_phuc) else tr(R.string.ui_cham_e_xac_nhan_hoac_bo_qua),style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { deleting = raw.id },enabled = !busy) { Text(tr(R.string.ui_xoa_thong_bao_goc), color = MaterialTheme.colorScheme.error) }
                    }

                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { capture.changeReviewPage(page-1) },enabled = page > 0 && !busy,
                    modifier = Modifier.semantics { contentDescription = tr(R.string.ui_trang_truoc) }) { LedgerIcon(LedgerSymbol.LEFT) }
                Text(tr(R.string.page_number,page+1))
                IconButton(onClick = { capture.changeReviewPage(page+1) },enabled = rows.size == 50 && !busy,
                    modifier = Modifier.semantics { contentDescription = tr(R.string.next_page) }) { LedgerIcon(LedgerSymbol.RIGHT) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if(deleting != null || deletingAll) LedgerAlertDialog(
        onDismissRequest = { deleting = null; deletingAll = false },
        title = { Text(tr(if(deletingAll) R.string.notifications_delete_all else R.string.ui_xoa_thong_bao_goc_more)) },
        text = { Text(tr(R.string.ui_giao_dich_a_ghi_nhan_van_uoc)) },
        confirmButton = { TextButton(enabled = !busy,onClick = {
            if(deletingAll) capture.deleteAllRaw() else deleting?.let(capture::deleteRaw)
            deleting = null; deletingAll = false
        }) { Text(tr(R.string.ui_xoa)) } },
        dismissButton = { TextButton(onClick = { deleting = null; deletingAll = false }) { Text(tr(R.string.ui_huy)) } })

}

internal fun sourceLabel(source: String) = when(source) { "TPBANK" -> "TPBank"; "MOMO" -> "MoMo"; "VIB" -> "VIB"; "GENERIC" -> tr(R.string.extended_source_label); else -> tr(R.string.ui_nguon_a_chon) }

@Composable
private fun notificationSourceName(packageName: String,source: String): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication
    val configured by app.settings.extendedSources.collectAsStateWithLifecycle(initialValue = emptyList())
    var installedName by remember(packageName) { mutableStateOf<String?>(null) }
    LaunchedEffect(packageName) {
        installedName = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(packageName,0)).toString() }.getOrNull()
        }
    }
    return configured.firstOrNull { it.packageName == packageName }?.label
        ?: installedName ?: if(source == "GENERIC" || source == "UNKNOWN") packageName else sourceLabel(source)
}
internal fun reviewExplanation(status: String, reason: String?, summary: Boolean): String = when {
    reason?.startsWith("USER_REOPENED_REVIEW:") == true -> reviewExplanation(status,reason.removePrefix("USER_REOPENED_REVIEW:"),summary)
    reason == "ORDER_REQUIRES_REVIEW" -> tr(R.string.order_source_help)
    summary -> tr(R.string.ui_thong_bao_tong_hop_hay_kiem_tra)
    reason in listOf("GENERIC_UNCLEAR_AMOUNT","CONFLICTING_LEARNED_RULES") -> tr(R.string.review_reason_amount)
    reason == "GENERIC_UNCLEAR_DIRECTION" -> tr(R.string.review_reason_direction)
    reason in listOf("GENERIC_CONFLICTING_DIRECTION","LEARNED_DIRECTION_CONFLICT") -> tr(R.string.review_reason_conflict)
    reason in listOf("CARD_CREDIT_REQUIRES_REVIEW","CARD_PAYMENT_PURPOSE_UNCLEAR") -> tr(R.string.review_reason_card)
    reason in listOf("GENERIC_NON_BOOKING_MESSAGE","NON_TRANSACTION","STATEMENT_INFORMATION") -> tr(R.string.review_reason_non_booking)
    reason == "GENERIC_NO_TRANSACTION_EVIDENCE" -> tr(R.string.review_reason_evidence)
    reason == "GENERIC_CURRENCY_OR_SUMMARY" -> tr(R.string.review_reason_currency)
    reason == "MANUAL_REVISION_REVIEW" -> tr(R.string.ui_ban_cap_nhat_cua_thong_bao_a)
    status == "PENDING" -> tr(R.string.ui_thong_bao_ang_cho_xu_ly)
    status == "RETRYABLE_ERROR" -> tr(R.string.ui_chua_xu_ly_uoc_co_the_thu)
    status == "INVALID" -> tr(R.string.ui_noi_dung_thieu_hoac_co_thong_tin)
    status == "AMBIGUOUS" -> tr(R.string.ui_chua_xac_inh_chac_chan_so_tien)
    else -> tr(R.string.ui_inh_dang_thong_bao_chua_uoc_ho)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickTypePicker(value: String,options: List<String>,onSelect: (String) -> Unit) {
    Text(tr(R.string.ui_loai_giao_dich),style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { type -> FilterChip(selected = value == type,onClick = { onSelect(type) },label = { Text(typeLabel(type)) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickCategoryPicker(value: String,categories: List<CategoryEntity>,compact: Boolean = false,recentIds: List<String> = emptyList(),type: String? = null,label: String = tr(R.string.ui_muc_ich_danh_muc),onSelect: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val available = remember(categories,recentIds,type) {
        val ids = type?.let(DefaultCategories::idsFor)
        val preferred = (recentIds + (ids ?: DefaultCategories.expenseIds) + "OTHER").distinct()
        categories.filter { it.enabled && (ids == null || it.id in ids || !it.isDefault) }
            .sortedBy { preferred.indexOf(it.id).let { rank -> if(rank < 0) Int.MAX_VALUE else rank } }
    }
    val visible = if(compact && !expanded) available.take(4).let { rows -> rows + available.filter { it.id == value && it !in rows } } else available
    Text(label,style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf("" to tr(R.string.ui_chua_phan_loai)) + visible.map { it.id to categoryLabel(it) }).forEach { (id,label) ->
            FilterChip(selected = value == id,onClick = { onSelect(id) },label = { Text(label,style = MaterialTheme.typography.labelMedium) })
        }
    }
    if(compact && available.size > 4) TextButton(onClick = { expanded = !expanded }) { Text(tr(if(expanded) R.string.quick_less_categories else R.string.quick_all_categories)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualNotificationDialog(review: NotificationReview,categories: List<CategoryEntity>,zone: String,
    busy: Boolean,error: String?,onClose: () -> Unit,onSave: (ManualEntry) -> Unit,onDismiss: (Boolean) -> Unit,onOpenRelated: (Long) -> Unit,onAcceptRelated: () -> Unit,recentIds: List<String> = emptyList(),
    initialDraft: android.os.Bundle? = null,onDraftChange: (android.os.Bundle) -> Unit = {},onLearn: ((ManualEntry) -> Unit)? = null,isOrderSource: Boolean = false) {
    val raw = review.raw
    var diagnostics by rememberSaveable(raw.id) { mutableStateOf(false) }
    var exportSample by rememberSaveable(raw.id) { mutableStateOf(false) }
    if(exportSample) com.hipeteam.autoledger.ui.transactions.ParserSampleDialog(raw) { exportSample = false }
    val hint = remember(raw.id,raw.rawText) { ReviewSuggestions.from(raw.rawText) }
    val hintedCategory = categories.find { it.enabled && it.id == hint.category }
    val hintedDescription = hintedCategory?.let(::categoryLabel).orEmpty()
    val draft = remember(raw.id) { initialDraft?.takeIf { it.getLong("id") == raw.id } }
    val orderReview = isOrderSource || raw.reason == "ORDER_REQUIRES_REVIEW"
    var orderPaymentChecked by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("orderPaymentChecked") ?: false) }
    var type by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("type") ?: hint.type.orEmpty()) }
    var direction by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("direction") ?: when(hint.type) { "EXPENSE" -> "DEBIT"; "INCOME" -> "CREDIT"; else -> "" }) }
    var amount by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("amount") ?: hint.amount?.toString().orEmpty()) }
    var category by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("category") ?: hintedCategory?.id.orEmpty()) }
    var description by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("description") ?: hintedDescription) }
    var generatedDescription by rememberSaveable(raw.id) { mutableStateOf(if(draft != null) draft.getString("generatedDescription") else hintedDescription.takeIf { it.isNotBlank() }) }
    var purpose by rememberSaveable(raw.id) { mutableStateOf(restoredPurpose(draft?.getString("purpose") ?: category,category)) }
    var customPurpose by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("customPurpose") ?: (description.isNotBlank() && generatedDescription == null)) }
    var showCategories by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("showCategories") ?: false) }
    var allPurposes by rememberSaveable(raw.id) { mutableStateOf(false) }
    var editAmount by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("editAmount") ?: (hint.amount == null)) }
    var customTime by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("customTime") ?: false) }
    val received = remember(raw.id,zone) { Instant.ofEpochMilli(raw.receivedAt).atZone(ZoneId.of(zone)) }
    var date by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("date") ?: received.toLocalDate().toString()) }
    var time by rememberSaveable(raw.id) { mutableStateOf(draft?.getString("time") ?: received.format(DateTimeFormatter.ofPattern("HH:mm"))) }
    var expandedRaw by remember { mutableStateOf(false) }
    var dismissConfirm by remember { mutableStateOf(false) }
    var ownsAccounts by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("ownsAccounts") ?: false) }
    var moreDetails by rememberSaveable(raw.id) { mutableStateOf(draft?.getBoolean("moreDetails") ?: false) }
    // Read fields in composition so every edit schedules a fresh saved-state snapshot.
    val currentDraft = android.os.Bundle().apply {
            putLong("id",raw.id); putString("type",type); putString("direction",direction)
            putBoolean("orderPaymentChecked",orderPaymentChecked)
            putString("amount",amount); putString("category",category); putString("description",description)
            putString("generatedDescription",generatedDescription); putString("date",date); putString("time",time)
            putString("purpose",purpose); putBoolean("customPurpose",customPurpose)
            putBoolean("showCategories",showCategories); putBoolean("editAmount",editAmount)
            putBoolean("customTime",customTime); putBoolean("ownsAccounts",ownsAccounts); putBoolean("moreDetails",moreDetails)
    }
    SideEffect { onDraftChange(currentDraft) }
    val magnitude = ManualEntryValues.amount(amount)
    val timestamp = if(customTime) ManualEntryValues.time(date,time,zone) else null
    val canSave = !busy && type.isNotEmpty() && magnitude != null && direction.isNotEmpty() && (!customTime || timestamp != null) && (type != "TRANSFER" || ownsAccounts) && (!orderReview || orderPaymentChecked)
    val isDismissed = raw.reviewState == "DISMISSED"
    LedgerTaskDialog(closeEnabled = !busy,onDismissRequest = { if(!busy) onClose() },title = { Text(if(isDismissed) tr(R.string.ui_thong_bao_a_bo_qua) else tr(R.string.ui_xac_nhan_giao_dich)) },text = {
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${notificationSourceName(raw.packageName,raw.source)} • ${received.format(DateTimeFormatter.ofPattern(tr(R.string.notification_date_pattern),com.hipeteam.autoledger.i18n.AppText.locale()))}",style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(reviewExplanation(raw.parseStatus,raw.reason,raw.groupSummary),style = MaterialTheme.typography.bodySmall)
            if(orderReview && review.relatedTransaction == null && !isDismissed && !raw.groupSummary) {
                Text(tr(R.string.order_duplicate_help),style = MaterialTheme.typography.bodySmall)
                LabeledCheckbox(tr(R.string.order_payment_check),orderPaymentChecked,enabled = !busy) { orderPaymentChecked = it }
            }
            Text(tr(R.string.review_detected_fields,
                hint.amount?.let(::money) ?: tr(R.string.review_unknown),
                hint.type?.let(::typeLabel) ?: tr(R.string.review_unknown)),style = MaterialTheme.typography.bodySmall)
            if(hint.category == null) Text(tr(R.string.review_purpose_missing),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { diagnostics = !diagnostics }) { Text(tr(R.string.review_diagnostics)) }
            if(diagnostics) {
                SelectionContainer { Text(tr(R.string.review_diagnostic_values,raw.packageName,raw.source,
                    raw.parseStatus,raw.reason ?: "—",raw.parserVersion?.toString() ?: "—",raw.attempts),style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { exportSample = true },enabled = !busy) { Text(tr(R.string.sample_fixture)) }
            }
            if(!expandedRaw) Text(raw.bigText?.takeIf(String::isNotBlank) ?: raw.text?.takeIf(String::isNotBlank) ?: raw.rawText,
                maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            if(expandedRaw) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(12.dp)) {
                    SelectionContainer { Text(raw.rawText,style = MaterialTheme.typography.bodySmall) }
                }
            }
            if(!isDismissed && review.relatedTransaction == null) {
                if(dismissConfirm) {
                    Text(tr(R.string.ui_bo_qua_thong_bao_nay_no_se),style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { onDismiss(true) },enabled = !busy) { Text(tr(R.string.ui_xac_nhan_bo_qua)) }
                        TextButton(onClick = { dismissConfirm = false },enabled = !busy) { Text(tr(R.string.ui_giu_lai)) }
                    }
                }
            }
            if(!isDismissed && review.relatedTransaction == null && !raw.groupSummary) {
                Text(tr(R.string.review_prefilled_help),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                if(!editAmount) {
                    Text(tr(R.string.ui_so_tien_vnd),style = MaterialTheme.typography.labelLarge)
                    if(hint.amount != null) FilterChip(selected = magnitude == hint.amount,onClick = { amount = hint.amount.toString() },
                        enabled = !busy,label = { Text(money(hint.amount),style = MaterialTheme.typography.titleLarge) },modifier = Modifier.fillMaxWidth())
                    if(magnitude != null && magnitude != hint.amount) FilterChip(selected = true,onClick = { editAmount = true },enabled = !busy,
                        label = { Text(money(magnitude),style = MaterialTheme.typography.titleLarge) },modifier = Modifier.fillMaxWidth())
                    Text(tr(R.string.option_amount_help),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { editAmount = true },enabled = !busy) { Text(tr(R.string.option_edit_amount)) }
                }
                if(editAmount) {
                    OutlinedTextField(amount,{ amount = it.take(40) },label = { Text(tr(R.string.ui_so_tien_vnd)) },singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,isError = amount.isNotBlank() && magnitude == null,supportingText = {
                            Text(if(amount.isNotBlank() && magnitude == null) tr(R.string.ui_nhap_so_nguyen_duong_vi_du_50000) else magnitude?.let { tr(R.string.ui_se_ghi_nhan, money(it)) } ?: tr(R.string.ui_nhap_so_tien_khong_nhap_dau_am))
                        })
                    TextButton(onClick = { editAmount = false },enabled = !busy && magnitude != null) { Text(tr(R.string.option_done_amount)) }
                }
                Choice(tr(R.string.ui_loai_giao_dich),type.ifBlank { "UNSELECTED" },
                    listOf("UNSELECTED" to tr(R.string.option_choose_type)) + listOf("EXPENSE","INCOME","REFUND","TRANSFER").map { it to typeLabel(it) },enabled = !busy) {
                    val chosen = if(it == "UNSELECTED") "" else it
                    if(chosen != type) {
                        purpose = ""; customPurpose = false
                        if(description == generatedDescription) description = ""
                        generatedDescription = null; category = ""
                    }
                    type = chosen
                    direction = when(it) { "EXPENSE" -> "DEBIT"; "INCOME","REFUND" -> "CREDIT"; else -> "" }
                }
                if(type == "TRANSFER") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(direction == "CREDIT",{ direction = "CREDIT" },label = { Text(tr(R.string.ui_tien_vao)) })
                        FilterChip(direction == "DEBIT",{ direction = "DEBIT" },label = { Text(tr(R.string.ui_tien_ra)) })
                    }
                    LabeledCheckbox(tr(R.string.ui_toi_xac_nhan_cac_tai_khoan_eu),ownsAccounts,enabled = !busy) { ownsAccounts = it }
                }
                if(type != "TRANSFER") {
                    Text(tr(R.string.option_purpose),style = MaterialTheme.typography.titleSmall)
                    val options = remember(type,categories,recentIds) {
                        val enabledIds = categories.filter { it.enabled }.map { it.id }.toSet()
                        reviewPurposes(type).filter { it.category in enabledIds }.sortedBy { preset ->
                            recentIds.indexOf(preset.category).let { if(it < 0) Int.MAX_VALUE else it }
                        }
                    }
                    val visible = if(allPurposes) options else options.take(6).let { first ->
                        first + options.filter { it.key == purpose && it !in first }
                    }
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visible.forEach { preset ->
                                val label = categoryLabel(categories.first { it.id == preset.category })
                                FilterChip(selected = purpose == preset.key,
                                    onClick = { type = preset.type; direction = if(type == "EXPENSE") "DEBIT" else "CREDIT"; category = preset.category; purpose = preset.key; customPurpose = false
                                        if(description.isBlank() || description == generatedDescription) { description = label; generatedDescription = label }
                                    },enabled = !busy,label = { Text(label) },modifier = Modifier.heightIn(min = 48.dp))
                        }
                        categories.filter { it.enabled && !it.isDefault && (allPurposes || purpose == "category:${it.id}") }.forEach { custom ->
                            val label = categoryLabel(custom)
                            FilterChip(selected = purpose == "category:${custom.id}",onClick = {
                                if(type.isBlank()) type = "EXPENSE"
                                direction = if(type == "EXPENSE") "DEBIT" else "CREDIT"
                                category = custom.id; purpose = "category:${custom.id}"; customPurpose = false
                                if(description.isBlank() || description == generatedDescription) { description = label; generatedDescription = label }
                            },enabled = !busy,label = { Text(label) },modifier = Modifier.heightIn(min = 48.dp))
                        }
                        FilterChip(selected = purpose == "OTHER",onClick = {
                            if(type.isBlank()) { type = "EXPENSE"; direction = "DEBIT" }
                            val label = tr(R.string.option_other)
                            if(description.isBlank() || description == generatedDescription) { description = label; generatedDescription = label }
                            purpose = "OTHER"; customPurpose = false
                            category = categories.find { it.id == "OTHER" && it.enabled }?.id.orEmpty()
                        },enabled = !busy,label = { Text(tr(R.string.option_other)) },modifier = Modifier.heightIn(min = 48.dp))
                    }
                    if(options.size > 6 || categories.any { it.enabled && !it.isDefault }) TextButton(onClick = { allPurposes = !allPurposes },enabled = !busy) { Text(tr(if(allPurposes) R.string.option_less else R.string.option_more)) }
                }
                if(description.isNotBlank() && generatedDescription == null && !customPurpose) Text(tr(R.string.option_note_kept,description),style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { moreDetails = !moreDetails },enabled = !busy) { Text(tr(R.string.option_extra_details)) }
                if(moreDetails) {
                    TextButton(onClick = {
                        if(!customPurpose && description == generatedDescription) { description = ""; generatedDescription = null }
                        customPurpose = !customPurpose
                    },enabled = !busy) { Text(tr(if(customPurpose) R.string.option_done_amount else if(description.isNotBlank() && generatedDescription == null) R.string.option_edit_note else R.string.option_add_note)) }
                    if(customPurpose) OutlinedTextField(description,{ description = it.take(2000); generatedDescription = null },label = { Text(tr(R.string.ui_mo_ta_muc_ich_khong_bat_buoc)) },modifier = Modifier.fillMaxWidth(),enabled = !busy,minLines = 2)
                    TextButton(onClick = { showCategories = !showCategories },enabled = !busy) { Text(tr(R.string.option_category,
                        categories.find { it.id == category }?.let(::categoryLabel) ?: tr(R.string.ui_chua_phan_loai))) }
                    if(showCategories) QuickCategoryPicker(category,categories,compact = true,recentIds = recentIds,type = type) {
                        category = it
                        purpose = if(categories.any { c -> c.id == it && c.isDefault }) it else if(it.isNotBlank()) "category:$it" else ""
                        if(!customPurpose && (description.isBlank() || description == generatedDescription)) {
                            description = categories.find { c -> c.id == it }?.let(::categoryLabel).orEmpty()
                            generatedDescription = description
                        }
                    }
                    LabeledCheckbox(tr(R.string.ui_chon_thoi_gian_giao_dich),customTime,enabled = !busy) { customTime = it }
                    if(customTime) {
                        DateChoice(tr(R.string.select_date),date,enabled = !busy) { date = it }
                        TimeChoice(time,enabled = !busy) { time = it }
                        Text(if(timestamp == null) tr(R.string.ui_ngay_gio_khong_hop_le_hoac_khong, zone) else tr(R.string.ui_theo_mui_gio, zone),color = if(timestamp == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,style = MaterialTheme.typography.bodySmall)
                    } else Text(tr(R.string.ui_dung_thoi_gian_nhan_thong_bao_co),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { expandedRaw = !expandedRaw }) { Text(tr(if(expandedRaw) R.string.ui_thu_gon_noi_dung else R.string.ui_xem_ay_u_noi_dung)) }
            if(!isDismissed && review.relatedTransaction == null && !dismissConfirm) TextButton(onClick = { dismissConfirm = true },enabled = !busy) { Text(tr(R.string.ui_khong_phai_giao_dich_bo_qua)) }
            review.relatedTransaction?.let { related ->
                Text(tr(R.string.ui_thong_bao_nay_a_lien_quan_en, related.id))
                OutlinedButton(onClick = { onOpenRelated(related.id) },enabled = !busy) { Text(tr(R.string.ui_mo_giao_dich_a_ghi_nhan)) }
            }
            if(onLearn != null && !orderReview && review.relatedTransaction == null && !isDismissed && !raw.groupSummary && type in listOf("INCOME","EXPENSE","REFUND")) {
                OutlinedButton(onClick = { onLearn(ManualEntry(type,direction,requireNotNull(magnitude),category,description,timestamp,ownsAccounts)) },enabled = canSave) {
                    Text(tr(R.string.learning_confirm_and_learn))
                }
            }
            error?.let { Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(it),color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall) }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    },confirmButton = {
        if(isDismissed) Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = { onDismiss(false) },enabled = !busy) { Text(tr(R.string.ui_khoi_phuc_e_kiem_tra)) }
        else if(review.relatedTransaction != null) Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = onAcceptRelated,enabled = !busy) { Text(tr(R.string.ui_a_kiem_tra_giu_giao_dich)) }
        else if(!raw.groupSummary) Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = {
            onSave(ManualEntry(type,direction,requireNotNull(magnitude),category,description,timestamp,ownsAccounts,orderPaymentChecked = orderPaymentChecked))
        },enabled = canSave) { Text(tr(R.string.ui_xac_nhan_ghi_nhan)) }
    },dismissButton = { TextButton(onClick = onClose,enabled = !busy) { Text(tr(R.string.ui_e_sau)) } })
}
