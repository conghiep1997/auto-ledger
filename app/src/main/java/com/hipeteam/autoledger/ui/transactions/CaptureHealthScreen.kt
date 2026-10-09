package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.ledger.CatalogReadStatus

@Composable
internal fun CaptureHealthScreen(vm: IngestionViewModel,hasAccess: () -> Boolean,openAccess: () -> Unit,showTitle: Boolean = true,onBack: () -> Unit) {
    val health by vm.health.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val extended by vm.extendedSources.collectAsStateWithLifecycle()
    val connected by vm.captureConnected.collectAsStateWithLifecycle()
    val waiting by vm.captureWaiting.collectAsStateWithLifecycle()
    val status by vm.captureStatus.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canCancel by vm.canCancel.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(hasAccess()) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _,event -> if(event == Lifecycle.Event.ON_RESUME) access = hasAccess() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DebugDiagnosticsPanel() }
        item { TextButton(onClick = onBack) { Text(tr(R.string.ui_quay_lai_cai_at)) }; if(showTitle) Text(tr(R.string.health_title),style = MaterialTheme.typography.headlineSmall) }
        item {
            Text(tr(if(access) R.string.ui_quyen_truy_cap_a_uoc_cap else R.string.ui_can_cap_quyen_truy_cap_notification))
            Text(tr(if(connected) R.string.health_connected else R.string.health_disconnected))
            Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(status))
            Text(tr(R.string.compat_intake_waiting,waiting))
            OutlinedButton(onClick = openAccess) { Text(tr(R.string.ui_mo_cai_at_quyen)) }
            DeviceCompatibilityHelp(access)
            Text(tr(R.string.health_sources,sources.values.count { it.isNotBlank() } + extended.count { it.enabled }))
            sources.filterValues { it.isNotBlank() }.forEach { (source,name) -> Text("${source.name}: $name",style = MaterialTheme.typography.bodySmall) }
            extended.filter { it.enabled }.forEach { Text("${it.label}: ${it.packageName}",style = MaterialTheme.typography.bodySmall) }
        }
        if(health.status == CatalogReadStatus.ERROR) item {
            Text(tr(R.string.ui_khong_oc_uoc_thong_bao_can_kiem),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::retryReads) { Text(tr(R.string.retry_action)) }
        }
        health.values.singleOrNull()?.let { row -> item {
            Text(tr(R.string.health_stored,row.stored))
            Text(tr(R.string.health_pending,row.pending))
            Text(tr(R.string.health_failed,row.failed))
            Text(tr(R.string.health_review,row.review))
            Text(tr(R.string.health_last,row.lastReceivedAt?.let {
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(com.hipeteam.autoledger.i18n.AppText.locale()).withZone(java.time.ZoneId.systemDefault())
                    .format(java.time.Instant.ofEpochMilli(it))
            } ?: tr(R.string.health_none)))
            OutlinedButton(onClick = vm::recoverPending,enabled = !busy && row.pending > 0) { Text(tr(R.string.health_recover)) }
            OutlinedButton(onClick = { vm.reprocess(com.hipeteam.autoledger.data.repository.ReprocessFilter(status = "RETRYABLE_ERROR")) },enabled = !busy && row.failed > 0) { Text(tr(R.string.health_retry_failed)) }
        } }
        item {
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(canCancel) TextButton(onClick = vm::cancelReprocess) { Text(tr(R.string.ui_dung_tac_vu)) }
            Text(tr(R.string.health_help),style = MaterialTheme.typography.bodySmall)
        }
    }
}
