package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.db.AccountOverview
import com.hipeteam.autoledger.data.repository.HistoryFilter
import com.hipeteam.autoledger.ui.transactions.IngestionViewModel
import androidx.activity.compose.BackHandler

internal fun accountLabel(account: AccountOverview,extended: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList(),sources: Map<com.hipeteam.autoledger.source.TransactionSource,String> = emptyMap()): String {
    if(account.source == "APP") return extended.firstOrNull { it.packageName == account.accountIdentifier }?.label
        ?: sources.entries.firstOrNull { it.value.isNotBlank() && it.value == account.accountIdentifier }?.key?.name?.let(::sourceLabel)
        ?: account.accountIdentifier.orEmpty()
    if(account.accountIdentifier?.startsWith("@app:") == true) {
        val packageName = account.accountIdentifier.removePrefix("@app:")
        return extended.firstOrNull { account.source == "GENERIC" && it.packageName == packageName }?.label
            ?: if(account.source == "GENERIC") packageName.ifBlank { sourceLabel(account.source) } else sourceLabel(account.source)
    }
    val named = extended.firstOrNull { account.source == "GENERIC" && it.packageName == com.hipeteam.autoledger.source.ExtendedAccountIdentity.packageName(account.accountIdentifier) }
    if(named != null) return com.hipeteam.autoledger.source.ExtendedAccountIdentity.cardSuffix(account.accountIdentifier)?.let { "${named.label} • **** $it" } ?: named.label
    return "${if(account.source == "UNKNOWN") tr(R.string.manual_source) else sourceLabel(account.source)} \u2022 ${account.accountIdentifier ?: tr(R.string.account_unspecified)}"
}

@Composable
internal fun AccountsScreen(vm: LedgerViewModel,capture: IngestionViewModel,showTitle: Boolean = true,onOpenHistory: (() -> Unit)? = null,hasAccess: () -> Boolean,openAccess: () -> Unit,onHealth: () -> Unit,onBack: () -> Unit) {
    val extended by capture.extendedSources.collectAsStateWithLifecycle()
    val sources by capture.sources.collectAsStateWithLifecycle()
    val state by vm.accountReadState.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    var history by rememberSaveable { mutableStateOf(false) }
    var review by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var reconciling by rememberSaveable { mutableStateOf<String?>(null) }
    val goBack = { if(review) review = false else if(history) history = false else onBack() }
    BackHandler { goBack() }
    Column(Modifier.fillMaxSize()) {
        if(!review) TextButton(onClick = goBack) { Text(tr(if(history) R.string.navigation_back else R.string.ui_quay_lai_cai_at)) }
        if(review) NotificationReviewScreen(capture,hasAccess = hasAccess,openAccess = openAccess,onHealth = onHealth) { review = false }
        else if(history) HistoryScreen(vm,capture,onAdd = { adding = true },onReview = { review = true; capture.showDismissed(false) })
        else LazyColumn(Modifier.testTag("accounts-list").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                if(showTitle) Text(tr(R.string.accounts_title),style = MaterialTheme.typography.headlineSmall)
                Text(tr(R.string.accounts_help),style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = { adding = true }) { Text(tr(R.string.manual_add)) }
            }
            if(state.status == CatalogReadStatus.ERROR) item { CatalogReadError(vm::retryCatalog) }
            if(state.status == CatalogReadStatus.LOADING) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if(state.status == CatalogReadStatus.READY && state.values.isEmpty()) item {
                Text(tr(R.string.accounts_empty))
            }
            items(state.values,key = { it.key }) { account ->
                AccountCard(
                    account = account,
                    extended = extended,
                    sources = sources,
                    vm = vm,
                    hidden = hidden,
                    onClick = { vm.setFilter(HistoryFilter(account = account.key)); if(onOpenHistory != null) onOpenHistory() else history = true },
                    onReconcile = { reconciling = account.key }
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if(adding) ManualEntryDialog(vm) { adding = false }
    reconciling?.let { key ->
        val label = state.values.firstOrNull { it.key == key }?.let { accountLabel(it,extended,sources) } ?: key
        AccountReconcileDialog(key,label,vm) { reconciling = null; vm.dismissDialog(LedgerDialog.RECONCILE) }
    }
}

@Composable
private fun AccountCard(
    account: AccountOverview,
    extended: List<com.hipeteam.autoledger.source.ExtendedSource>,
    sources: Map<com.hipeteam.autoledger.source.TransactionSource, String>,
    vm: LedgerViewModel,
    hidden: Boolean,
    onClick: () -> Unit,
    onReconcile: () -> Unit
) {
    val cutoff = remember(account.key) { System.currentTimeMillis() }
    val checkpointState by remember(account.key) { vm.checkpoint(account.key) }.collectAsStateWithLifecycle(initialValue = null)
    val balanceState by remember(checkpointState, cutoff) {
        checkpointState?.let { vm.accountBalance(it, cutoff) } ?: kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(accountLabel(account, extended, sources), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (balanceState != null) {
                    val balText = if (hidden) "••••••" else money(balanceState!!)
                    Text(balText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(tr(R.string.account_transaction_count, account.count.toString()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onReconcile) { Text(tr(R.string.trust_reconcile)) }
        }
    }
}
