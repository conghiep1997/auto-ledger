package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.ui.ledger.LedgerTaskDialog
import com.hipeteam.autoledger.ui.ledger.LedgerIcon
import com.hipeteam.autoledger.ui.ledger.LedgerSymbol
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun SourceAppPicker(vm: IngestionViewModel,installed: List<InstalledSourceApp>,loading: Boolean,error: Boolean,
    onRefresh: () -> Unit,onClose: () -> Unit) {
    val keyboardOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val sources by vm.sources.collectAsStateWithLifecycle()
    val extended by vm.extendedSources.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val addError by vm.sourceAddError.collectAsStateWithLifecycle()
    val enabled = sources.values.filter { it.isNotBlank() }.toSet() + extended.filter { it.enabled }.map { it.packageName }
    var query by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var submitted by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val suggestions = installed.filter { suggestedSourceKind(it) != null && suggestedSourcePurpose(it) == SourcePurpose.FINANCIAL }
    val results = (if(showAll || query.isNotBlank()) installed else suggestions).filter { sourceAppMatchesSearch(it,query) }
    val chosen = installed.filter { it.packageName in selected && it.packageName !in enabled }
    LaunchedEffect(enabled,submitted,busy) {
        if (submitted.isNotEmpty() && !busy && enabled.containsAll(submitted)) onClose()
    }
    LedgerTaskDialog(scrollContent = false,closeEnabled = !busy,onDismissRequest = { if(!busy) onClose() },title = { Text(tr(R.string.source_add_apps)) },text = {
        Column(Modifier.fillMaxSize().testTag("source-app-picker-content"),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if(query.isBlank() && !keyboardOpen) Text(tr(R.string.source_picker_help),style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{ query = it.take(120) },singleLine = true,enabled = !busy,
                leadingIcon = { LedgerIcon(LedgerSymbol.SEARCH) },
                trailingIcon = { if(query.isNotEmpty()) IconButton(onClick = { query = "" },enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = tr(R.string.ux_clear_search) }) { LedgerIcon(LedgerSymbol.CLOSE) } },
                label = { Text(tr(R.string.source_search_apps)) },placeholder = { Text(tr(R.string.source_search_example)) },
                modifier = Modifier.fillMaxWidth().testTag("source-app-search"))
            if(query.isBlank() && !keyboardOpen) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showAll,onClick = { showAll = false },label = { Text(tr(R.string.source_suggested)) })
                FilterChip(selected = showAll,onClick = { showAll = true },label = { Text(tr(R.string.source_all_apps)) })
            }
            if(query.isBlank() && !keyboardOpen && suggestions.any { it.packageName !in enabled }) TextButton(onClick = {
                selected = suggestions.filter { it.packageName !in enabled }.map { it.packageName }
            },enabled = !busy && !loading && suggestions.any { it.packageName !in enabled }) { Text(tr(R.string.source_select_suggested)) }
            if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error) Text(tr(R.string.selection_load_error),color = MaterialTheme.colorScheme.error)
            LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("source-app-results")) {
                if(!loading && results.isEmpty()) item { Text(tr(R.string.source_search_empty),style = MaterialTheme.typography.bodyMedium) }
                items(results,key = { it.packageName }) { app ->
                    val added = app.packageName in enabled
                    val checked = app.packageName in selected
                    Row(Modifier.fillMaxWidth().toggleable(checked,enabled = !added && !busy,role = Role.Checkbox) {
                        selected = if(it) selected + app.packageName else selected - app.packageName
                    }.padding(vertical = 10.dp)) {
                        Checkbox(checked = checked || added,onCheckedChange = null,enabled = !added && !busy)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(app.label,style = MaterialTheme.typography.titleSmall)
                            if(suggestedSourcePurpose(app) == SourcePurpose.ORDERS) Text(tr(R.string.order_source_review_only),style = MaterialTheme.typography.bodySmall)
                            if(added) Text(tr(R.string.source_already_added),style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if(!keyboardOpen && (query.isBlank() || results.isEmpty())) IconButton(onClick = onRefresh,enabled = !busy && !loading,
                modifier = Modifier.semantics { contentDescription = tr(R.string.source_scan_again) }) { LedgerIcon(LedgerSymbol.REFRESH) }
            if(submitted.isNotEmpty() && addError) Text(tr(R.string.source_add_failed),color = MaterialTheme.colorScheme.error)
        }
    },confirmButton = {
        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = {
            submitted = chosen.map { it.packageName }; vm.addSourceApps(chosen)
        },enabled = !busy && !loading && chosen.isNotEmpty()) { Text(tr(R.string.source_add_count,chosen.size)) }
    },dismissButton = {})
}
