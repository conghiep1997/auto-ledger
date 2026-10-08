package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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

@Composable
internal fun ExtendedSourcesPanel(vm: IngestionViewModel,installed: List<InstalledSourceApp>) {
    val sources by vm.extendedSources.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(R.string.extended_title),style = MaterialTheme.typography.titleLarge)
        Text(tr(R.string.extended_help),style = MaterialTheme.typography.bodySmall)
        sources.forEach { source ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(source.label,style = MaterialTheme.typography.titleMedium)
                    Text(source.packageName,style = MaterialTheme.typography.bodySmall)
                    Text(tr(R.string.extended_rules_count,source.rules.size.toString()))
                    LabeledCheckbox(tr(R.string.extended_enabled),source.enabled) { if(!busy) vm.saveExtendedSource(source.copy(enabled = it)) }
                    Row {
                        TextButton(onClick = { editing = source.packageName },enabled = !busy) { Text(tr(R.string.extended_edit)) }
                        TextButton(onClick = { vm.removeExtendedSource(source.packageName) },enabled = !busy) { Text(tr(R.string.ui_xoa)) }
                    }
                }
            }
        }
        Button(onClick = { editing = "" },enabled = !busy) { Text(tr(R.string.extended_add)) }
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
    var sample by rememberSaveable { mutableStateOf(initialSample) }
    var amount by rememberSaveable { mutableStateOf(initialAmount?.let { value -> Regex("[0-9][0-9.,]*").findAll(initialSample).firstOrNull { com.hipeteam.autoledger.transaction.normalize.ParsingValues.vnd(it.value) == value }?.value }.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(initialType) }
    var variableFields by rememberSaveable { mutableStateOf(false) }
    var addingRule by rememberSaveable { mutableStateOf(initialSample.isNotBlank()) }
    var clearRules by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ExtendedSource?>(null) }
    var previewed by remember { mutableStateOf<ExtendedSource?>(null) }
    var previewInput by remember { mutableStateOf<List<String>?>(null) }
    var preview by remember { mutableStateOf<List<Pair<Long,ParseResult>>?>(null) }
    var previewBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val inputRevision = listOf(sample,amount,type,variableFields.toString(),name,packageName,kind,clearRules.toString())
    fun candidate(): ExtendedSource {
        val learned = if(addingRule) GenericNotificationParser.learn(sample,amount,TransactionType.valueOf(type),variableFields) else null
        return ExtendedSource(packageName.trim(),name.trim(),AccountType.valueOf(kind),original?.enabled ?: true,
            ((if(clearRules) emptyList() else original?.rules.orEmpty()) + listOfNotNull(learned)).distinct()).also {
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
    LedgerAlertDialog(onDismissRequest = { if(!busy) onClose() },title = { Text(tr(if(original == null) R.string.extended_add else R.string.extended_edit)) },text = {
        Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchableChoice(tr(R.string.select_source_app),packageName,installed.map { it.packageName to it.label },enabled = !busy && original == null) { selected ->
                packageName = selected
                if(name.isBlank()) name = installed.firstOrNull { it.packageName == selected }?.label.orEmpty()
            }
            TextButton(onClick = { advanced = !advanced },enabled = !busy && original == null) { Text(tr(R.string.source_advanced)) }
            if(advanced || original != null) OutlinedTextField(packageName,{ packageName = it.take(255) },label = { Text(tr(R.string.ui_package_ung_dung)) },enabled = !busy && original == null,singleLine = true)
            OutlinedTextField(name,{ name = it.take(80) },label = { Text(tr(R.string.extended_name)) },enabled = !busy,singleLine = true)
            Choice(tr(R.string.extended_kind),kind,listOf("BANK_ACCOUNT" to tr(R.string.extended_bank),"CREDIT_CARD" to tr(R.string.extended_card),"WALLET" to tr(R.string.extended_wallet)),enabled = !busy) { kind = it }
            Text(tr(R.string.extended_review_help),style = MaterialTheme.typography.bodySmall)
            Text(tr(R.string.extended_timestamp_help),style = MaterialTheme.typography.bodySmall)
            LabeledCheckbox(tr(R.string.extended_learn),addingRule,enabled = !busy && initialAmount == null) { addingRule = it }
            if(addingRule) {
                Text(tr(R.string.extended_learn_help),style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(sample,{ sample = it.take(2048) },label = { Text(tr(R.string.extended_sample)) },enabled = !busy,readOnly = initialAmount != null,minLines = 3)
                OutlinedTextField(amount,{ amount = it.take(30) },label = { Text(tr(R.string.extended_amount)) },enabled = !busy,readOnly = initialAmount != null,singleLine = true)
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
        TextButton(onClick = {
            try {
                val source = candidate()
                require(!addingRule || previewed == source && previewInput == inputRevision)
                error = false
                if(onConfirmLearn != null) onConfirmLearn(source)
                else { pending = source; vm.saveExtendedSource(source) }
            } catch(_: IllegalArgumentException) { error = true }
        },enabled = !busy && !previewBusy && current != null && (!addingRule || previewed == current && previewInput == inputRevision)) { Text(tr(R.string.ui_luu)) }
    },dismissButton = { TextButton(onClick = onClose,enabled = !busy) { Text(tr(R.string.ui_huy)) } })
}
