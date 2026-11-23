@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.data.repository.TransactionDetail

@Composable
internal fun TransactionEditor(detail: TransactionDetail,vm: LedgerViewModel) {
    val t = detail.transaction
    val categoryState by vm.categoryReadState.collectAsStateWithLifecycle()
    val categories = categoryState.values
    val busy by vm.busy.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val localizedMessage = message?.let(com.hipeteam.autoledger.i18n.AppText::localizeMessage)
    var type by rememberSaveable(t.id) { mutableStateOf(t.effectiveType()) }
    var category by rememberSaveable(t.id) { mutableStateOf(t.categoryOverride ?: t.category.orEmpty()) }
    var description by rememberSaveable(t.id) { mutableStateOf(t.descriptionOverride ?: t.description.orEmpty()) }
    var rememberCategory by rememberSaveable(t.id) { mutableStateOf(false) }
    var ignored by rememberSaveable(t.id) { mutableStateOf(t.status == "IGNORED") }
    var manualAmount by rememberSaveable(t.id) { mutableStateOf(t.amount.toString()) }
    var ownsAccounts by rememberSaveable(t.id) { mutableStateOf(t.effectiveType() == "TRANSFER") }
    var direction by rememberSaveable(t.id) { mutableStateOf(t.direction) }
    val parsedAmount = com.hipeteam.autoledger.data.repository.ManualEntryValues.amount(manualAmount)
    var editAmount by rememberSaveable(t.id) { mutableStateOf(false) }
    var editNote by rememberSaveable(t.id) { mutableStateOf(false) }
    var showRaw by remember { mutableStateOf(false) }
    val linked = detail.relation != null
    val recurringLinked = detail.recurringPayment != null
    LedgerTaskDialog(closeEnabled = !busy,onDismissRequest = { if(!busy) vm.closeDetail() },title = { Text(tr(R.string.ui_giao_dich, t.id)) },text = {
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val headerAmount = if (hidden) "••••••" else money(t.amount)
            Text("${t.source} • $headerAmount",style = MaterialTheme.typography.titleMedium)
            if(t.bookingState == "PROVISIONAL") {
                Text(tr(R.string.trust_provisional_help),color = MaterialTheme.colorScheme.tertiary)
                if(t.status == "ACTIVE") OutlinedButton(onClick = { vm.confirmProvisional(t.id) },enabled = !busy) { Text(tr(R.string.trust_confirm_payment)) }
            }
            if(t.entryOrigin == "MANUAL") Text(tr(if(t.identity.startsWith("standalone:")) R.string.manual_origin else R.string.ui_do_ban_xac_nhan_tu_thong_bao),style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.primary)
            if(!t.accountIdentifier.isNullOrBlank()) Text(t.accountIdentifier,style = MaterialTheme.typography.bodySmall)
            Text("${java.time.Instant.ofEpochMilli(t.transactionTime)} • ${when(t.timestampOrigin) { "SOURCE" -> tr(R.string.ui_thoi_gian_nguon); "USER_ENTERED" -> tr(R.string.ui_thoi_gian_do_ban_chon); else -> tr(R.string.ui_thoi_gian_nhan_thong_bao) }}",style = MaterialTheme.typography.bodySmall)
            if(linked) {
                Text(tr(R.string.ui_a_lien_ket_huy_lien_ket_truoc))
                OutlinedButton(onClick = { vm.unlink(t.id) },enabled = !busy) { Text(tr(R.string.ui_huy_lien_ket)) }
            } else {
                if(recurringLinked) Text(tr(R.string.trust_linked_payment_locked))
                if(t.entryOrigin == "MANUAL" && !recurringLinked) TextButton(onClick = { editAmount = !editAmount },enabled = !busy) { Text(tr(R.string.edit_transaction_amount)) }
                if(t.entryOrigin == "MANUAL" && editAmount) OutlinedTextField(manualAmount,{ manualAmount = it.take(40) },
                    label = { Text(tr(R.string.ui_so_tien_nhap_tay_vnd)) },singleLine = true,modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    isError = parsedAmount == null,supportingText = { Text(parsedAmount?.let { tr(R.string.ui_se_ghi_nhan, money(it)) } ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
                val types = if(t.entryOrigin == "MANUAL") listOf("EXPENSE","INCOME","REFUND","TRANSFER") else
                    listOf(if(t.direction == "CREDIT") "INCOME" else "EXPENSE", "TRANSFER", "UNKNOWN") + if(t.direction == "CREDIT") listOf("REFUND") else emptyList()
                if(!recurringLinked) QuickTypePicker(type,types) {
                    type = it
                    if(t.entryOrigin == "MANUAL") direction = when(it) { "EXPENSE" -> "DEBIT"; "INCOME","REFUND" -> "CREDIT"; else -> direction }
                }
                if(t.entryOrigin == "MANUAL" && type == "TRANSFER") FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(direction == "CREDIT",{ direction = "CREDIT" },label = { Text(tr(R.string.ui_tien_vao)) })
                    FilterChip(direction == "DEBIT",{ direction = "DEBIT" },label = { Text(tr(R.string.ui_tien_ra)) })
                }
                if(type == "TRANSFER" && t.effectiveType() != "TRANSFER") LabeledCheckbox(tr(R.string.ui_toi_xac_nhan_cac_tai_khoan_eu),ownsAccounts,enabled = !busy) { ownsAccounts = it }
                QuickCategoryPicker(category,categories.filter { !it.isDefault || it.id in com.hipeteam.autoledger.data.db.DefaultCategories.idsFor(type) }) { category = it }
                val genericDescriptions = setOf("giao dich the tin dung", "giao dich the", "thanh toan", "giao dich", "gd qua the", "chuyen tien")
                val isGenericDesc = genericDescriptions.contains(t.description.orEmpty().trim().lowercase())
                if(!isGenericDesc && t.entryOrigin == "PARSER" && t.description.orEmpty().trim().length in 3..200 && category.isNotBlank() && category != (t.categoryOverride ?: t.category)) {
                    LabeledCheckbox(tr(R.string.remember_category_choice),rememberCategory,enabled = !busy) { rememberCategory = it }
                }
                categories.find { it.id == category && !it.enabled }?.let {
                    Text(tr(R.string.category_hidden_selected,com.hipeteam.autoledger.i18n.categoryLabel(it)),style = MaterialTheme.typography.bodySmall)
                }
                if(categoryState.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryCatalog)
                if(!hidden && !editNote && description.isNotBlank()) Text(description)
                TextButton(onClick = { editNote = !editNote },enabled = !busy) { Text(tr(R.string.option_edit_note)) }
                if(editNote) OutlinedTextField(description,{ description = it.take(2000) },label = { Text(tr(R.string.ui_mo_ta)) },modifier = Modifier.fillMaxWidth(),minLines = 2)
                LabeledCheckbox(tr(R.string.ui_bo_qua_trong_bao_cao),ignored,enabled = !busy && !recurringLinked) { ignored = it }
                if(t.entryOrigin != "MANUAL" && !recurringLinked) TextButton(onClick = { vm.resetOverrides(t.id) },enabled = !busy) { Text(tr(R.string.ui_khoi_phuc_du_lieu_parser)) }
            }
            if(!hidden) {
                TextButton(onClick = { showRaw = !showRaw; if(showRaw) vm.loadEvidence(t.id) },enabled = !busy) { Text(if(showRaw) tr(R.string.ui_an_thong_bao_goc) else tr(R.string.ui_xem_thong_bao_goc)) }
                if(showRaw) {
                    if(busy) CircularProgressIndicator()
                    else if(detail.raw.isEmpty()) Text(tr(R.string.ui_thong_bao_goc_a_uoc_xoa))
                    detail.raw.forEach { r -> SelectionContainer { Text(r.rawText,style = MaterialTheme.typography.bodySmall) } }
                }
            }
            if(localizedMessage?.startsWith(tr(R.string.ui_khong_the)) == true) Text(localizedMessage,color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall)
        }
    },confirmButton = { if(!linked) Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = { vm.edit(t.id,type,category,description,ignored,if(t.entryOrigin == "MANUAL") parsedAmount else null,ownsAccounts,if(t.entryOrigin == "MANUAL") direction else null,rememberCategory) },enabled = !busy && (t.entryOrigin != "MANUAL" || parsedAmount != null) && (type != "TRANSFER" || ownsAccounts)) { Text(tr(R.string.ui_luu_thay_oi)) } },
        dismissButton = { TextButton(onClick = { vm.closeDetail() }) { Text(tr(R.string.ui_ong)) } })
}

@Composable
internal fun ManualTransferDialog(vm: LedgerViewModel,onClose: () -> Unit) {
    var first by rememberSaveable { mutableLongStateOf(0L) }
    var second by rememberSaveable { mutableLongStateOf(0L) }
    var firstLabel by rememberSaveable { mutableStateOf("") }
    var secondLabel by rememberSaveable { mutableStateOf("") }
    var choosing by rememberSaveable { mutableIntStateOf(0) }
    val zone by vm.zone.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    LedgerEditDialog(vm,LedgerDialog.TRANSFER,onClose = onClose,
        onSave = { vm.link(first,second) },saveLabel = tr(R.string.ui_xac_nhan_so_huu_ca_hai),
        canSave = first > 0 && second > 0 && first != second,
        title = { Text(tr(R.string.ui_chuyen_giua_tai_khoan_cua_ban)) },text = { enabled ->
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.transfer_select_help))
            OutlinedButton(onClick = { choosing = 1 },enabled = enabled,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.transfer_select_out)) }
            if(firstLabel.isNotBlank()) Text(firstLabel)
            OutlinedButton(onClick = { choosing = 2 },enabled = enabled && first > 0,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.transfer_select_in)) }
            if(secondLabel.isNotBlank()) Text(secondLabel)
            Text(tr(R.string.ui_toi_xac_nhan_cac_tai_khoan_eu),style = MaterialTheme.typography.bodySmall)
        }
    })
    if(choosing != 0) {
        var page by rememberSaveable(choosing) { mutableIntStateOf(0) }
        var retry by remember { mutableIntStateOf(0) }
        val choices = remember(choosing,first,page,retry) {
            vm.transferChoices(if(choosing == 1) 0 else first,page).readCatalog(kotlinx.coroutines.flow.MutableStateFlow(0))
        }
        val state by choices.collectAsStateWithLifecycle(CatalogReadState())
        LedgerTaskDialog(scrollContent = false,onDismissRequest = { choosing = 0 },title = { Text(tr(if(choosing == 1) R.string.transfer_select_out else R.string.transfer_select_in)) },text = {
            Column(Modifier.fillMaxSize()) {
                if(state.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(state.status == CatalogReadStatus.ERROR) { Text(tr(R.string.selection_load_error)); TextButton(onClick = { retry++ }) { Text(tr(R.string.retry_action)) } }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
                    items(state.values.size,key = { state.values[it].id }) { index ->
                        val row = state.values[index]
                        val label = transferLabel(row,zone,hidden)
                        TextButton(onClick = {
                            if(choosing == 1) { first = row.id; firstLabel = label; second = 0; secondLabel = "" }
                            else { second = row.id; secondLabel = label }
                            choosing = 0
                        },modifier = Modifier.fillMaxWidth()) { Text(label) }
                    }
                    if(state.status == CatalogReadStatus.READY && state.values.isEmpty()) item { Text(tr(R.string.transfer_no_matches)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { page-- },enabled = page > 0) { Text(tr(R.string.ui_trang_truoc)) }
                    TextButton(onClick = { page++ },enabled = state.status == CatalogReadStatus.READY && state.values.size == 30) { Text(tr(R.string.next_page)) }
                }
            }
        },confirmButton = {},dismissButton = {})
    }
}

private fun transferLabel(row: com.hipeteam.autoledger.data.db.TransferChoice,zone: String,hidden: Boolean = false): String {
    val date = java.time.Instant.ofEpochMilli(row.transactionTime).atZone(java.time.ZoneId.of(zone))
        .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
    if (hidden) {
        return "${row.source} • •••••• • $date\n${row.accountIdentifier.orEmpty()} • #${row.id}"
    }
    return "${row.source} • ${money(row.amount)} • $date\n${row.description.orEmpty()} • ${row.accountIdentifier.orEmpty()} • #${row.id}"
}

