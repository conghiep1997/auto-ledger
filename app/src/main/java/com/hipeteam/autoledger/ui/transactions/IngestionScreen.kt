package com.hipeteam.autoledger.ui.transactions

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.ui.ledger.LedgerAlertDialog
import com.hipeteam.autoledger.ui.ledger.LedgerIcon
import com.hipeteam.autoledger.ui.ledger.LedgerSymbol
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IngestionScreen(vm: IngestionViewModel,modifier: Modifier,hasAccess: () -> Boolean,openAccess: () -> Unit,
    requestPicker: Boolean = false,onPickerShown: () -> Unit = {},onHealth: () -> Unit = {},
    separateCards: Boolean = false,onSeparateCardsChange: ((Boolean) -> Unit)? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var appRefresh by remember { mutableIntStateOf(0) }
    var appError by remember { mutableStateOf(false) }
    var appLoading by remember { mutableStateOf(true) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var removingBuiltin by rememberSaveable { mutableStateOf<String?>(null) }
    var showPermissionHelp by rememberSaveable { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(requestPicker) { if(requestPicker) { showPicker = true; onPickerShown() } }
    var installed by remember { mutableStateOf<List<InstalledSourceApp>>(emptyList()) }
    LaunchedEffect(appRefresh) {
        appLoading = true
        try {
            installed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { installedSourceApps(context) }
            appError = false
        } catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(_: Exception) { appError = true }
        finally { appLoading = false }
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val access = rememberNotificationAccess(hasAccess)
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { appRefresh++ }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val connected by vm.captureConnected.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val status by vm.captureStatus.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canCancel by vm.canCancel.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    var reprocessSource by rememberSaveable { mutableStateOf("") }
    var reprocessStatus by rememberSaveable { mutableStateOf("") }
    var version by rememberSaveable { mutableStateOf("") }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val sampleState = when(mode) {
        1 -> vm.rawReadState.collectAsStateWithLifecycle().value
        2 -> vm.momoReadState.collectAsStateWithLifecycle().value
        else -> com.hipeteam.autoledger.ui.ledger.CatalogReadState()
    }
    var deleting by remember { mutableStateOf<Long?>(null) }
    var preparingSample by remember { mutableStateOf(false) }
    var learning by remember { mutableStateOf<com.hipeteam.autoledger.data.db.RawNotificationEntity?>(null) }
    val extendedSources by vm.extendedSources.collectAsStateWithLifecycle()
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("source-settings-list"),verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(R.string.ux_notification_access),style = MaterialTheme.typography.titleMedium)
                    Text(tr(if(!access) R.string.ux_access_needed else if(connected) R.string.ux_access_ready else R.string.ux_access_reconnecting),style = MaterialTheme.typography.bodyMedium)
                    if(!access) Button(onClick = openAccess,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ux_allow_access)) }
                    else TextButton(onClick = onHealth) { Text(tr(R.string.health_title)) }
                    TextButton(onClick = { showPermissionHelp = !showPermissionHelp }) {
                        Text(tr(if(showPermissionHelp) R.string.ux_hide_help else R.string.ux_setup_help))
                    }
                    if(showPermissionHelp) {
                        Text(tr(R.string.ui_android_cap_quyen_truy_cap_thong_bao),style = MaterialTheme.typography.bodySmall)
                        DeviceCompatibilityHelp(access)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if(sources.values.none { it.isNotBlank() } && extendedSources.isEmpty()) Text(tr(R.string.ux_sources_intro),style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { showPicker = true },enabled = !busy,modifier = Modifier.fillMaxWidth()) { LedgerIcon(LedgerSymbol.PLUS); Spacer(Modifier.width(8.dp)); Text(tr(R.string.source_add_apps)) }
                    if(appLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        items(sources.filterValues { it.isNotBlank() }.entries.toList(),key = { "configured-${it.key}" }) { (source,name) ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(installed.firstOrNull { it.packageName == name }?.label ?: source.name,style = MaterialTheme.typography.titleMedium)
                    Text(tr(if(!access) R.string.ux_access_needed else if(!connected) R.string.ux_access_reconnecting else R.string.source_capture_on),style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { removingBuiltin = source.name },enabled = !busy) {
                        LedgerIcon(LedgerSymbol.DELETE); Spacer(Modifier.width(6.dp)); Text(tr(R.string.ux_remove_source))
                    }
                }
            }
        }
        item { ExtendedSourcesPanel(vm,installed,showManualAdd = false,access = access) }
        if(appError) item { Text(tr(R.string.selection_load_error),color = MaterialTheme.colorScheme.error) }
        item { TextButton(onClick = { showAdvanced = !showAdvanced }) {
            LedgerIcon(LedgerSymbol.SETTINGS); Spacer(Modifier.width(8.dp)); Text(tr(R.string.source_advanced_options))
        } }
        if(showAdvanced) item {
            onSeparateCardsChange?.let { change ->
                com.hipeteam.autoledger.ui.ledger.LabeledCheckbox(tr(R.string.grouping_separate_cards),separateCards) { change(it) }
                Text(tr(R.string.grouping_help),style = MaterialTheme.typography.bodySmall)
            }
            Text(tr(R.string.ux_advanced_source_help),style = MaterialTheme.typography.bodySmall)
            ExtendedSourcesPanel(vm,installed,showManualAdd = true,showSources = false,access = access)
            Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(status),style = MaterialTheme.typography.bodySmall)
        }
        if(showAdvanced) items(TransactionSource.entries.filter { it != TransactionSource.UNKNOWN && it != TransactionSource.GENERIC }) { source ->
            var packageName by rememberSaveable(source.name,sources[source]) {
                mutableStateOf(sources[source].orEmpty().ifBlank { if(source == TransactionSource.MOMO) MoMoSource.PACKAGE_NAME else "" })
            }
            var customPackage by rememberSaveable(source.name) { mutableStateOf(false) }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(source.name,style = MaterialTheme.typography.titleMedium)
                    Text(if(sources[source].isNullOrBlank()) tr(R.string.ui_ang_tat) else tr(R.string.ui_ang_thu_notification),style = MaterialTheme.typography.labelMedium)
                    if(source == TransactionSource.MOMO) {
                        Text(tr(R.string.source_official_momo))
                        Text(tr(R.string.ui_package_momo_chinh_thuc_ho_tro_nhan),style = MaterialTheme.typography.bodySmall)
                    } else {
                        val options = installed.filter { matchesSourceApp(source,it) }.map { it.packageName to "${it.label} (${it.packageName})" }
                        com.hipeteam.autoledger.ui.ledger.SearchableChoice(tr(R.string.select_source_app),packageName,options,enabled = !busy) { packageName = it }
                        Text(tr(if(options.isEmpty()) R.string.source_no_app else R.string.source_app_help),style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { customPackage = !customPackage },enabled = !busy) { Text(tr(R.string.source_advanced)) }
                        if(customPackage) OutlinedTextField(packageName,{ packageName = it.take(255) },label = { Text(tr(R.string.ui_package_ung_dung)) },singleLine = true,enabled = !busy,modifier = Modifier.fillMaxWidth())
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.setPackage(source,packageName) },enabled = !busy && packageName.isNotBlank()) { Text(tr(R.string.ui_bat_luu)) }
                        TextButton(onClick = { vm.setPackage(source,"") },enabled = !busy && !sources[source].isNullOrBlank()) { Text(tr(R.string.ui_dung_thu)) }
                    }
                }
            }
        }
        if(showAdvanced) item {
            HorizontalDivider()
            Text(tr(R.string.ui_kiem_tra_xu_ly_lai),style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { advanced = !advanced }) { Text(tr(R.string.ui_bo_loc_xu_ly_lai)) }
            if(advanced) {
                com.hipeteam.autoledger.ui.ledger.Choice(tr(R.string.ui_nguon),reprocessSource,listOf("" to tr(R.string.ui_tat_ca),"TPBANK" to "TPBank","VIB" to "VIB","MOMO" to "MoMo","GENERIC" to tr(R.string.extended_source_label))) { reprocessSource = it }
                com.hipeteam.autoledger.ui.ledger.Choice(tr(R.string.ui_trang_thai),reprocessStatus,listOf("" to tr(R.string.ui_tat_ca)) + listOf("PENDING","PARSED","UNSUPPORTED","INVALID","AMBIGUOUS","RETRYABLE_ERROR").map { it to it }) { reprocessStatus = it }
                val versions = remember { TransactionSource.entries.mapNotNull { com.hipeteam.autoledger.parser.ParserRegistry().version(it) }.distinct().sorted() }
                com.hipeteam.autoledger.ui.ledger.Choice(tr(R.string.parser_version_choice),version,listOf("" to tr(R.string.ui_tat_ca)) + versions.map { it.toString() to it.toString() },enabled = !busy) { version = it }
            }
            OutlinedButton(onClick = { vm.reprocess(com.hipeteam.autoledger.data.repository.ReprocessFilter(reprocessSource.ifEmpty { null },reprocessStatus.ifEmpty { null },version.toIntOrNull())) },enabled = !busy && (version.isBlank() || (version.toIntOrNull() ?: 0) > 0)) { Text(tr(R.string.ui_xu_ly_lai_thong_bao_a_luu)) }
            if(progress.isNotBlank()) Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(progress),style = MaterialTheme.typography.bodySmall)
            if(canCancel) TextButton(onClick = vm::cancelReprocess) { Text(tr(R.string.ui_dung_xu_ly_lai)) }
            Column(Modifier.selectableGroup()) {
                com.hipeteam.autoledger.ui.ledger.LabeledRadio(tr(R.string.ui_an_mau),mode == 0) { mode = 0 }
                com.hipeteam.autoledger.ui.ledger.LabeledRadio(tr(R.string.ui_tat_ca),mode == 1) { mode = 1 }
                com.hipeteam.autoledger.ui.ledger.LabeledRadio(tr(R.string.ui_mau_momo),mode == 2) { mode = 2 }
            }
            if(mode != 0) Text(tr(R.string.ui_mau_co_thong_tin_tai_chinh_kiem),style = MaterialTheme.typography.bodySmall)
        }
        if(showAdvanced && mode != 0 && sampleState.status == com.hipeteam.autoledger.ui.ledger.CatalogReadStatus.ERROR) item {
            Text(tr(R.string.ui_khong_oc_uoc_thong_bao_can_kiem),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::retryReads) { Text(tr(R.string.retry_action)) }
        }
        items(if(showAdvanced) sampleState.values else emptyList(),key = { it.id }) { row ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${row.packageName} • ${row.parseStatus}",style = MaterialTheme.typography.labelLarge)
                    Text("${java.time.Instant.ofEpochMilli(row.postTime)}",style = MaterialTheme.typography.bodySmall)
                    Text(row.title.orEmpty(),maxLines = 2)
                    Text(row.preview,maxLines = 3,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    TextButton(onClick = { vm.openRawDetail(row.id) },enabled = !busy) { Text(tr(R.string.ui_xem_thong_bao_goc)) }
                    Text(row.reason.orEmpty(),style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { deleting = row.id },enabled = !busy) { Text(tr(R.string.ui_xoa_thong_bao_goc)) }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    removingBuiltin?.let { name ->
        LedgerAlertDialog(onDismissRequest = { removingBuiltin = null },title = { Text(tr(R.string.ux_remove_source)) },
            text = { Text(tr(R.string.ux_stop_builtin_help,name)) },
            confirmButton = { TextButton(onClick = { vm.setPackage(TransactionSource.valueOf(name),""); removingBuiltin = null },enabled = !busy) { Text(tr(R.string.ui_dung_thu)) } },
            dismissButton = { TextButton(onClick = { removingBuiltin = null }) { Text(tr(R.string.ui_huy)) } })
    }
    if(showPicker) SourceAppPicker(vm,installed,appLoading,appError,onRefresh = { appRefresh++ }) { showPicker = false }
    val detail by vm.rawDetail.collectAsStateWithLifecycle()
    detail?.let { row -> LedgerAlertDialog(onDismissRequest = vm::closeRawDetail,title = { Text(tr(R.string.ui_thong_bao,row.id)) },text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            SelectionContainer { Text("title: ${row.title.orEmpty()}\ntext: ${row.text.orEmpty()}\nbigText: ${row.bigText.orEmpty()}\nsubText: ${row.subText.orEmpty()}\ntextLines: ${row.textLines}") }
            TextButton(onClick = { preparingSample = true }) { Text(tr(R.string.sample_fixture)) }
            TextButton(onClick = { learning = row; vm.closeRawDetail() },enabled = !busy && !row.groupSummary) { Text(tr(R.string.extended_learn)) }
        }
    },confirmButton = { TextButton(onClick = vm::closeRawDetail) { Text(tr(R.string.ui_ong)) } },dismissButton = {}) }
    if(preparingSample && detail != null) ParserSampleDialog(requireNotNull(detail)) { preparingSample=false }
    learning?.let { raw -> ExtendedSourceDialog(vm,extendedSources.firstOrNull { it.packageName == raw.packageName },installed,
        initialPackage = raw.packageName,initialSample = raw.rawText) { learning = null } }
    deleting?.let { id -> LedgerAlertDialog(onDismissRequest = { deleting = null },title = { Text(tr(R.string.ui_xoa_thong_bao_goc_more)) },text = { Text(tr(R.string.ui_giao_dich_a_ghi_nhan_van_uoc)) },
        confirmButton = { TextButton(onClick = { vm.deleteRaw(id); deleting = null }) { Text(tr(R.string.ui_xoa)) } },dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr(R.string.ui_huy)) } }) }
}
