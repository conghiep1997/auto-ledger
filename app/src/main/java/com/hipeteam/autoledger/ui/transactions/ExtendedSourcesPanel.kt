package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.ui.ledger.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtendedSourcesPanel(vm: IngestionViewModel,installed: List<InstalledSourceApp>,showManualAdd: Boolean = true,showSources: Boolean = true,access: Boolean = false) {
    val sources by vm.extendedSources.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val connected by vm.captureConnected.collectAsStateWithLifecycle()
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if(showSources) sources.forEach { source ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(source.label,style = MaterialTheme.typography.titleMedium)
                            if(source.purpose == SourcePurpose.ORDERS) Text(tr(R.string.order_source_review_only),style = MaterialTheme.typography.bodySmall)
                            Text(tr(when {
                                !source.enabled -> R.string.ui_ang_tat
                                !access -> R.string.ux_source_access_needed
                                !connected -> R.string.ux_source_reconnecting
                                else -> R.string.ux_access_ready
                            }),style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = source.enabled,onCheckedChange = { vm.saveExtendedSource(source.copy(enabled = it)) },enabled = !busy,
                            modifier = Modifier.semantics { contentDescription = "${tr(R.string.extended_enabled)}: ${source.label}" })
                    }
                    HorizontalDivider()
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editing = source.packageName },enabled = !busy) {
                            LedgerIcon(LedgerSymbol.EDIT); Spacer(Modifier.width(6.dp)); Text(tr(R.string.extended_edit))
                        }
                        TextButton(onClick = { removing = source.packageName },enabled = !busy) {
                            LedgerIcon(LedgerSymbol.DELETE); Spacer(Modifier.width(6.dp)); Text(tr(R.string.ui_xoa))
                        }
                    }
                }
            }
        }
        if(showManualAdd) TextButton(onClick = { editing = "" },enabled = !busy) {
            LedgerIcon(LedgerSymbol.PLUS); Spacer(Modifier.width(8.dp)); Text(tr(R.string.extended_add))
        }
    }
    removing?.let { packageName ->
        LedgerAlertDialog(onDismissRequest = { removing = null },title = { Text(tr(R.string.ux_remove_source)) },
            text = { Text(tr(R.string.ux_remove_source_help,sources.firstOrNull { it.packageName == packageName }?.label.orEmpty())) },
            confirmButton = { TextButton(onClick = { vm.removeExtendedSource(packageName); removing = null },enabled = !busy) { Text(tr(R.string.ui_xoa)) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(tr(R.string.ui_huy)) } })
    }
    editing?.let { packageName ->
        ExtendedSourceDialog(vm,sources.firstOrNull { it.packageName == packageName },installed) { editing = null }
    }
}

@Composable
internal fun ExtendedSourceDialog(vm: IngestionViewModel,original: ExtendedSource?,installed: List<InstalledSourceApp>,
    initialPackage: String = "",initialSample: String = "",initialAmount: Long? = null,initialType: String = "EXPENSE",
    onSaved: () -> Unit = {},onConfirmLearn: ((ExtendedSource) -> Unit)? = null,onClose: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val reviewError by vm.reviewError.collectAsStateWithLifecycle()
    val sources by vm.extendedSources.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(original?.label ?: installed.firstOrNull { it.packageName == initialPackage }?.label ?: initialPackage) }
    var packageName by rememberSaveable { mutableStateOf(original?.packageName ?: initialPackage) }
    var kind by rememberSaveable { mutableStateOf(original?.accountType?.name ?: AccountType.BANK_ACCOUNT.name) }
    var purpose by rememberSaveable { mutableStateOf((original?.purpose ?: suggestedSourcePurpose(InstalledSourceApp(initialPackage,name))).name) }
    var sample by rememberSaveable { mutableStateOf(initialSample) }
    var amount by rememberSaveable { mutableStateOf(initialAmount?.let { value -> Regex("[0-9][0-9.,]*").findAll(initialSample).firstOrNull { com.hipeteam.autoledger.transaction.normalize.ParsingValues.vnd(it.value) == value }?.value }.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(initialType) }
    var variableFields by rememberSaveable { mutableStateOf(false) }
    var addingRule by rememberSaveable { mutableStateOf(initialSample.isNotBlank() && purpose != SourcePurpose.ORDERS.name) }
    var clearRules by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ExtendedSource?>(null) }
    var previewed by remember { mutableStateOf<ExtendedSource?>(null) }
    var previewInput by remember { mutableStateOf<List<String>?>(null) }
    var preview by remember { mutableStateOf<List<Pair<Long,ParseResult>>?>(null) }
    var previewBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val inputRevision = listOf(sample,amount,type,variableFields.toString(),name,packageName,kind,purpose,clearRules.toString())
    fun candidate(): ExtendedSource {
        val learned = if(addingRule && purpose != SourcePurpose.ORDERS.name) GenericNotificationParser.learn(sample,amount,TransactionType.valueOf(type),variableFields) else null
        return ExtendedSource(packageName.trim(),name.trim(),AccountType.valueOf(kind),original?.enabled ?: true,
            ((if(clearRules) emptyList() else original?.rules.orEmpty()) + listOfNotNull(learned)).distinct(),SourcePurpose.valueOf(purpose)).also {
            it.validate()
            require(original != null || sources.none { existing -> existing.packageName == it.packageName })
            if(learned != null) {
                val result = GenericNotificationParser.parse(
                    com.hipeteam.autoledger.notification.NotificationInput(it.packageName,"preview",0,java.time.Instant.now(),TransactionSource.GENERIC,text = sample),it.copy(enabled = true))
                require(result is ParseResult.Success && result.transaction.amount == com.hipeteam.autoledger.transaction.normalize.ParsingValues.vnd(amount) && result.transaction.type.name == type)
            }
        }
    }
    val current = try { candidate() } catch(_: IllegalArgumentException) { null }
    LaunchedEffect(sources,pending,busy) { if(!busy && pending != null && sources.contains(pending)) { onClose(); onSaved() } }
    LedgerTaskDialog(closeEnabled = !busy,onDismissRequest = { if(!busy) onClose() },title = { Text(tr(if(original == null) R.string.extended_add else R.string.extended_edit)) },text = {
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchableChoice(tr(R.string.select_source_app),packageName,installed.map { it.packageName to it.label },enabled = !busy && original == null) { selected ->
                val oldLabel = installed.firstOrNull { it.packageName == packageName }?.label
                if(name.isBlank() || name == oldLabel || name == packageName) name = installed.firstOrNull { it.packageName == selected }?.label.orEmpty().take(80)
                packageName = selected
                purpose = suggestedSourcePurpose(installed.firstOrNull { it.packageName == selected } ?: InstalledSourceApp(selected,name)).name
                if(purpose == SourcePurpose.ORDERS.name) addingRule = false
                suggestedSourceKind(installed.firstOrNull { it.packageName == selected } ?: InstalledSourceApp(selected,name))?.let { kind = it.name }
            }
            TextButton(onClick = { advanced = !advanced },enabled = !busy) { Text(tr(R.string.source_advanced)) }
            if(advanced) OutlinedTextField(packageName,{ packageName = it.take(255) },label = { Text(tr(R.string.ui_package_ung_dung)) },enabled = !busy && original == null,singleLine = true,modifier = Modifier.fillMaxWidth())
            OutlinedTextField(name,{ name = it.take(80) },label = { Text(tr(R.string.extended_name)) },enabled = !busy,singleLine = true,modifier = Modifier.fillMaxWidth())
            Choice(tr(R.string.order_source_purpose),purpose,listOf("FINANCIAL" to tr(R.string.order_source_financial),"ORDERS" to tr(R.string.order_source_orders)),enabled = !busy && onConfirmLearn == null) {
                purpose = it
                if(it == SourcePurpose.ORDERS.name) addingRule = false
            }
            if(purpose == SourcePurpose.ORDERS.name) Text(tr(R.string.order_source_help),style = MaterialTheme.typography.bodySmall)
            else Choice(tr(R.string.extended_kind),kind,listOf("BANK_ACCOUNT" to tr(R.string.extended_bank),"CREDIT_CARD" to tr(R.string.extended_card),"WALLET" to tr(R.string.extended_wallet)),enabled = !busy) { kind = it }
            Text(tr(R.string.extended_review_help),style = MaterialTheme.typography.bodySmall)
            if(purpose != SourcePurpose.ORDERS.name) LabeledCheckbox(tr(R.string.extended_learn),addingRule,enabled = !busy && initialAmount == null) { addingRule = it }
            if(addingRule) {
                Text(tr(R.string.extended_timestamp_help),style = MaterialTheme.typography.bodySmall)
                Text(tr(R.string.extended_learn_help),style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(sample,{ sample = it.take(2048) },label = { Text(tr(R.string.extended_sample)) },enabled = !busy,readOnly = initialAmount != null,minLines = 3,modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount,{ amount = it.take(30) },label = { Text(tr(R.string.extended_amount)) },enabled = !busy,readOnly = initialAmount != null,singleLine = true,modifier = Modifier.fillMaxWidth(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Choice(tr(R.string.extended_transaction_type),type,listOf("EXPENSE","INCOME","REFUND").map { it to typeLabel(it) },enabled = !busy && initialAmount == null) { type = it }
                LabeledCheckbox(tr(R.string.learning_variable_fields),variableFields) { if(!busy) variableFields = it }
                Text(tr(R.string.learning_variable_help),style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = {
                    val source = current
                    val revision = inputRevision
                    if(source == null) error = true else scope.launch {
                        previewBusy = true; error = false; previewed = null
                        try { preview = vm.previewTemplate(source); previewed = source; previewInput = revision }
                        catch(e: CancellationException) { throw e }
                        catch(_: Exception) { error = true }
                        finally { previewBusy = false }
                    }
                },enabled = !busy && !previewBusy) { Text(tr(R.string.learning_preview)) }
                if(previewBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(previewed == current && previewed != null && previewInput == inputRevision) {
                    Text(tr(R.string.learning_preview_help),style = MaterialTheme.typography.bodySmall)
                    if(preview.isNullOrEmpty()) Text(tr(R.string.learning_preview_empty))
                    preview.orEmpty().forEach { (id,result) ->
                        Text(when(result) {
                            is ParseResult.Success -> "#$id: ${typeLabel(result.transaction.type.name)} · ${result.transaction.amount} VND"
                            is ParseResult.Failure -> "#$id: ${tr(R.string.learning_preview_review)}"
                        },style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if(initialAmount == null && !original?.rules.isNullOrEmpty()) LabeledCheckbox(tr(R.string.extended_clear_rules),clearRules) { if(!busy) clearRules = it }
            if(error) Text(tr(R.string.extended_invalid),color = MaterialTheme.colorScheme.error)
            if(onConfirmLearn != null) reviewError?.let { Text(it,color = MaterialTheme.colorScheme.error) }
            if(pending != null && !busy && !sources.contains(pending)) Text(tr(R.string.ui_khong_the_cap_nhat_kiem_tra_package),color = MaterialTheme.colorScheme.error)
        }
    },confirmButton = {
        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = {
            try {
                val source = candidate()
                require(!addingRule || previewed == source && previewInput == inputRevision)
                error = false
                if(onConfirmLearn != null) onConfirmLearn(source)
                else { pending = source; vm.saveExtendedSource(source) }
            } catch(_: IllegalArgumentException) { error = true }
        },enabled = !busy && !previewBusy && current != null && (!addingRule || previewed == current && previewInput == inputRevision)) { Text(tr(R.string.ui_luu)) }
    },dismissButton = {})
}
