package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.repository.*
import java.time.*

@Composable
internal fun ManualEntryDialog(vm: LedgerViewModel,onClose: () -> Unit) {
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categoryReadState.collectAsStateWithLifecycle()
    val accounts by vm.accountReadState.collectAsStateWithLifecycle()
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
    ManualEntryFrame(vm,onClose = onClose,
        onSave = { vm.createManual(draftId,ManualEntry(type,if(type == "EXPENSE") "DEBIT" else "CREDIT",
            requireNotNull(value),category,note,requireNotNull(occurred),accountName = account)) },
        saveLabel = tr(R.string.manual_save),
        canSave = value != null && occurred != null && (category.isBlank() || selected?.enabled == true),
        title = { Text(tr(R.string.manual_add)) },text = { enabled ->
            Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(20.dp)) {

                SegmentedOptions(type,listOf("EXPENSE","INCOME","REFUND").map { it to typeLabel(it) },enabled) { type = it; category = "" }
                OutlinedTextField(amount,{ amount = it.take(40) },enabled = enabled,label = { Text(tr(R.string.ui_so_tien_nhap_tay_vnd)) },
                    modifier = Modifier.fillMaxWidth(),textStyle = MaterialTheme.typography.headlineLarge,placeholder = { Text("0",style = MaterialTheme.typography.headlineLarge) },suffix = { Text("VND",style = MaterialTheme.typography.labelMedium) },shape = MaterialTheme.shapes.medium,singleLine = true,keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = amount.isNotBlank() && value == null,
                    supportingText = { Text(value?.let { tr(R.string.ui_se_ghi_nhan,money(it)) } ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
                ManualCategoryChoice(category,categories.values,type,enabled) { category = it }
                if(categories.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryCatalog)
                OutlinedTextField(note,{ note = it.take(2000) },enabled = enabled,label = { Text(tr(R.string.manual_note)) },shape = MaterialTheme.shapes.medium,modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { details = !details },enabled = enabled) { Text(tr(R.string.manual_change_time)) }
                if(details) {
                    OutlinedTextField(account,{ account = it.take(80) },enabled = enabled,
                        label = { Text(tr(R.string.manual_account)) },shape = MaterialTheme.shapes.medium,modifier = Modifier.fillMaxWidth(),singleLine = true)
                    val names = accounts.values.filter { it.source == "UNKNOWN" }.mapNotNull { it.accountIdentifier }.distinct()
                    if(names.isNotEmpty()) SearchableChoice(tr(R.string.manual_account),account,listOf("" to tr(R.string.account_unspecified)) + names.map { it to it },enabled) { account = it }
                    DateChoice(tr(R.string.select_date),date,enabled) { date = it }
                    TimeChoice(time,enabled) { time = it }
                }
                if(occurred == null) Text(tr(R.string.manual_time_error),color = MaterialTheme.colorScheme.error)
            }
        })
}
