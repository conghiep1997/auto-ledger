package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.repository.*
import java.time.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualEntryDialog(vm: LedgerViewModel,onClose: () -> Unit) {
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categoryReadState.collectAsStateWithLifecycle()
    val accountsState by vm.accountReadState.collectAsStateWithLifecycle()
    val now = remember { ZonedDateTime.now(ZoneId.of(zone)) }
    val draftId = rememberSaveable { java.util.UUID.randomUUID().toString() }
    var type by rememberSaveable { mutableStateOf("EXPENSE") }
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(now.toLocalDate().toString()) }
    var time by rememberSaveable { mutableStateOf(now.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))) }
    var details by rememberSaveable { mutableStateOf(false) }
    val value = ManualEntryValues.amount(amount)
    val occurred = ManualEntryValues.time(date,time,zone)
    val selected = categories.values.find { it.id == category }
    val keyboard = LocalSoftwareKeyboardController.current
    val existingAccounts = remember(accountsState.values) {
        accountsState.values.mapNotNull { it.accountIdentifier?.takeIf(String::isNotBlank) }.distinct()
    }
    ManualEntryFrame(vm,onClose = onClose,
        onSave = {
            val dir = if(type == "INCOME" || type == "REFUND") "CREDIT" else "DEBIT"
            vm.createManual(draftId,ManualEntry(type,dir,
                requireNotNull(value),category.ifBlank { null },note,requireNotNull(occurred),
                ownershipConfirmed = (type == "TRANSFER"),
                accountName = account.ifBlank { null }))
        },
        saveLabel = tr(R.string.manual_save),
        canSave = value != null && occurred != null && (type == "TRANSFER" || category.isBlank() || selected?.enabled == true),
        title = { Text(tr(R.string.manual_add)) },text = { enabled ->
            Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(20.dp)) {

                SegmentedOptions(type,listOf("EXPENSE","INCOME","REFUND","TRANSFER").map { it to typeLabel(it) },enabled) { type = it; category = "" }
                OutlinedTextField(amount,{ amount = it.take(40) },enabled = enabled,label = { Text(tr(R.string.ui_so_tien_nhap_tay_vnd)) },
                    modifier = Modifier.fillMaxWidth(),textStyle = MaterialTheme.typography.headlineLarge,placeholder = { Text("0",style = MaterialTheme.typography.headlineLarge) },suffix = { Text("VND",style = MaterialTheme.typography.labelMedium) },shape = MaterialTheme.shapes.medium,singleLine = true,keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,imeAction = ImeAction.Done),keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    isError = amount.isNotBlank() && value == null,
                    supportingText = { Text(value?.let { tr(R.string.ui_se_ghi_nhan,money(it)) } ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        tr(R.string.quick_add_10k) to 10000L,
                        tr(R.string.quick_add_20k) to 20000L,
                        tr(R.string.quick_add_50k) to 50000L,
                        tr(R.string.quick_add_100k) to 100000L,
                        tr(R.string.quick_add_500k) to 500000L
                    ).forEach { (qLabel,qDelta) ->
                        SuggestionChip(onClick = {
                            val cur = value ?: 0L
                            amount = (cur + qDelta).toString()
                        },label = { Text(qLabel,style = MaterialTheme.typography.labelSmall) })
                    }
                    SuggestionChip(onClick = {
                        if(amount.isNotBlank()) amount = "${amount}000"
                    },label = { Text(tr(R.string.quick_add_000),style = MaterialTheme.typography.labelSmall) })
                }
                if(type != "TRANSFER") {
                    QuickCategoryPicker(category,categories.values,compact = true,type = type,label = tr(R.string.ui_danh_muc)) {
                        category = it
                        keyboard?.hide()
                    }
                    if(categories.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryCatalog)
                }

                // Quick account selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(R.string.manual_account), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val quickAccounts = (listOf("") + existingAccounts).take(6)
                        quickAccounts.forEach { acc ->
                            val isSelected = account == acc
                            val label = if (acc.isEmpty()) tr(R.string.manual_source) else acc
                            FilterChip(
                                selected = isSelected,
                                onClick = { account = if (isSelected && acc.isNotEmpty()) "" else acc },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                OutlinedTextField(note,{ note = it.take(2000) },enabled = enabled,label = { Text(tr(R.string.manual_note)) },shape = MaterialTheme.shapes.medium,modifier = Modifier.fillMaxWidth(),singleLine = true)
                TextButton(onClick = { details = !details },enabled = enabled) { Text(tr(R.string.manual_optional_details)) }
                if(details) {
                    OutlinedTextField(account,{ account = it.take(80) },enabled = enabled,
                        label = { Text(tr(R.string.manual_account)) },shape = MaterialTheme.shapes.medium,modifier = Modifier.fillMaxWidth(),singleLine = true)
                    DateChoice(tr(R.string.select_date),date,enabled) { date = it }
                    TimeChoice(time,enabled) { time = it }
                }
                if(occurred == null) Text(tr(R.string.manual_time_error),color = MaterialTheme.colorScheme.error)
            }
        })
}
