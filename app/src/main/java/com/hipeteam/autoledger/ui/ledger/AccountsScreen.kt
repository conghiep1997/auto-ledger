package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.db.AccountOverview
import com.hipeteam.autoledger.data.repository.HistoryFilter
import com.hipeteam.autoledger.ui.transactions.IngestionViewModel
import androidx.activity.compose.BackHandler

internal fun accountLabel(account: AccountOverview): String =
    "${if(account.source == "UNKNOWN") tr(R.string.manual_source) else sourceLabel(account.source)} • ${account.accountIdentifier ?: tr(R.string.account_unspecified)}"

@Composable
internal fun AccountsScreen(vm: LedgerViewModel,capture: IngestionViewModel,showTitle: Boolean = true,onBack: () -> Unit) {
    val state by vm.accountReadState.collectAsStateWithLifecycle()
    var history by rememberSaveable { mutableStateOf(false) }
    var review by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val goBack = { if(review) review = false else if(history) history = false else onBack() }
    BackHandler { goBack() }
    Column(Modifier.fillMaxSize()) {
        if(!review) TextButton(onClick = goBack) { Text(tr(if(history) R.string.navigation_back else R.string.ui_quay_lai_cai_at)) }
        if(review) NotificationReviewScreen(capture) { review = false }
        else if(history) HistoryScreen(vm,capture,onAdd = { adding = true },onReview = { review = true; capture.showDismissed(false) })
        else LazyColumn(Modifier.padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                Card(onClick = { vm.setFilter(HistoryFilter(account = account.key)); history = true },modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(accountLabel(account),style = MaterialTheme.typography.titleMedium)
                        Text(tr(R.string.account_transaction_count,account.count.toString()))
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if(adding) ManualEntryDialog(vm) { adding = false }
}
