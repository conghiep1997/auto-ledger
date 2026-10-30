package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.notification.ListenerHealth
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.ledger.CatalogReadStatus

@Composable
internal fun CaptureHealthScreen(vm: IngestionViewModel,hasAccess: () -> Boolean,openAccess: () -> Unit,showTitle: Boolean = true,onSources: () -> Unit = {},onReview: () -> Unit = {},onBack: () -> Unit) {
    val health by vm.health.collectAsStateWithLifecycle()
    val lastConfirmed by vm.lastConfirmedCapture.collectAsStateWithLifecycle()
    val sourceProgress by vm.sourceCaptureProgress.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val extended by vm.extendedSources.collectAsStateWithLifecycle()
    val connected by vm.captureConnected.collectAsStateWithLifecycle()
    val waiting by vm.captureWaiting.collectAsStateWithLifecycle()
    val quarantined by vm.captureQuarantined.collectAsStateWithLifecycle()
    val orderDecisionFailed by vm.orderDecisionFailed.collectAsStateWithLifecycle()
    val status by vm.captureStatus.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canCancel by vm.canCancel.collectAsStateWithLifecycle()
    val access = rememberNotificationAccess(hasAccess)
    var details by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var visibleApps by remember { mutableStateOf<List<InstalledSourceApp>?>(null) }
    var discoveryFailed by remember { mutableStateOf(false) }
    var rebindFailed by remember { mutableStateOf(false) }
    val preferences = remember(context) { context.getSharedPreferences(ListenerHealth.PREFERENCES, android.content.Context.MODE_PRIVATE) }
    var lastConnected by remember { mutableLongStateOf(preferences.getLong(ListenerHealth.CONNECTED,0)) }
    var lastInterrupted by remember { mutableLongStateOf(preferences.getLong(ListenerHealth.INTERRUPTED,0)) }
    var lastRedacted by remember { mutableLongStateOf(preferences.getLong(ListenerHealth.SENSITIVE_REDACTED,0)) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs,_ ->
            lastConnected = prefs.getLong(ListenerHealth.CONNECTED,0)
            lastInterrupted = prefs.getLong(ListenerHealth.INTERRUPTED,0)
            lastRedacted = prefs.getLong(ListenerHealth.SENSITIVE_REDACTED,0)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(refresh) {
        visibleApps = null
        discoveryFailed = false
        try { visibleApps = withContext(Dispatchers.IO) { installedSourceApps(context) } }
        catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(_: Exception) { discoveryFailed = true }
    }
    fun timestamp(value: Long): String = if(value == 0L) tr(R.string.health_none) else
        java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
            .withLocale(com.hipeteam.autoledger.i18n.AppText.locale()).withZone(java.time.ZoneId.systemDefault())
            .format(java.time.Instant.ofEpochMilli(value))
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _,event -> if(event == Lifecycle.Event.ON_RESUME) { refresh++ } }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("capture-health-list").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DebugDiagnosticsPanel() }
        item { TextButton(onClick = onBack) { Text(tr(R.string.ui_quay_lai_cai_at)) }; if(showTitle) Text(tr(R.string.health_title),style = MaterialTheme.typography.headlineSmall) }
        item {
            Text(tr(if(access) R.string.ui_quyen_truy_cap_a_uoc_cap else R.string.ui_can_cap_quyen_truy_cap_notification))
            Text(tr(if(connected) R.string.health_connected else R.string.health_disconnected))
            val localizedStatus = com.hipeteam.autoledger.i18n.AppText.localizeMessage(status)
            if(details && localizedStatus != tr(R.string.order_decision_failed)) Text(localizedStatus)
            if(waiting > 0 || details) Text(tr(R.string.compat_intake_waiting,waiting))
            if(quarantined > 0) Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.capture_quarantined,quarantined),color = MaterialTheme.colorScheme.error)
            if(orderDecisionFailed) Text(tr(R.string.order_decision_failed),color = MaterialTheme.colorScheme.error)
            if(lastRedacted > 0) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(tr(R.string.capture_sensitive_redacted),modifier = Modifier.padding(12.dp),color = MaterialTheme.colorScheme.onErrorContainer,style = MaterialTheme.typography.bodySmall)
            }
            if(!access) OutlinedButton(onClick = openAccess) { Text(tr(R.string.ui_mo_cai_at_quyen)) }
            if(details) {
                Text(tr(R.string.capture_connected_at,timestamp(lastConnected)))
                Text(tr(R.string.capture_interrupted_at,timestamp(lastInterrupted)))
            }
            if(!connected) {
                Text(tr(if(access) R.string.capture_connection_help else R.string.capture_access_help))
                OutlinedButton(onClick = {
                    rebindFailed = false
                    try { android.service.notification.NotificationListenerService.requestRebind(
                        android.content.ComponentName(context,com.hipeteam.autoledger.notification.TransactionNotificationListener::class.java)) }
                    catch(_: Exception) { rebindFailed = true }
                },enabled = access) { Text(tr(R.string.capture_reconnect)) }
                if(rebindFailed) Text(tr(R.string.capture_reconnect_failed),color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = { refresh++; vm.retryReads() }) { Text(tr(R.string.capture_check_again)) }
            if(!access && details) DeviceCompatibilityHelp(access)
            TextButton(onClick = { details = !details }) { Text(tr(if(details) R.string.ux_hide_help else R.string.capture_details)) }
            Text(tr(R.string.health_sources,sources.values.count { it.isNotBlank() } + extended.count { it.enabled }))
            val selected = sources.filterValues { it.isNotBlank() }.map { it.key.name to it.value } +
                extended.filter { it.enabled }.map { it.label to it.packageName }
            if(selected.isEmpty()) Text(tr(R.string.capture_no_sources),color = MaterialTheme.colorScheme.error)
            if(discoveryFailed) Text(tr(R.string.capture_discovery_failed),color = MaterialTheme.colorScheme.error)
            else if(visibleApps == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            selected.forEach { (label,packageName) ->
                if(details) Text("$label: $packageName",style = MaterialTheme.typography.bodySmall)
                visibleApps?.let { apps ->
                    val result = sourceHealth(packageName,sources,extended,apps.map { it.packageName }.toSet())
                    if(details || result != SourceHealth.READY) {
                    if(!details) Text(label,style = MaterialTheme.typography.titleSmall)
                    Text(tr(when(result) {
                        SourceHealth.READY -> R.string.capture_source_ready
                        SourceHealth.NOT_VISIBLE -> R.string.capture_source_not_visible
                        SourceHealth.CONFLICT -> R.string.capture_source_conflict
                        SourceHealth.REJECTED -> R.string.capture_source_rejected
                    }),color = if(result == SourceHealth.READY) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                    }
                    if(details && sourceProgress.status == CatalogReadStatus.READY) {
                        val progress = sourceProgress.values.firstOrNull { it.packageName == packageName }
                        val dateFormat = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)
                            .withLocale(com.hipeteam.autoledger.i18n.AppText.locale()).withZone(java.time.ZoneId.systemDefault())
                        Text(tr(R.string.health_last,progress?.receivedAt?.let { dateFormat.format(java.time.Instant.ofEpochMilli(it)) } ?: tr(R.string.health_none)),style = MaterialTheme.typography.bodySmall)
                        Text(tr(R.string.trust_last_success,progress?.confirmedAt?.let { dateFormat.format(java.time.Instant.ofEpochMilli(it)) } ?: tr(R.string.health_none)),style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            OutlinedButton(onClick = onSources) { Text(tr(R.string.ui_thiet_lap_nguon_xem_mau)) }
            if(details) Text(tr(R.string.capture_notification_limit),style = MaterialTheme.typography.bodySmall)
        }
        if(health.status == CatalogReadStatus.ERROR) item {
            Text(tr(R.string.ui_khong_oc_uoc_thong_bao_can_kiem),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::retryReads) { Text(tr(R.string.retry_action)) }
        }
        health.values.singleOrNull()?.let { row -> item {
            if(details) Text(tr(R.string.health_stored,row.stored))
            if(row.pending > 0 || details) Text(tr(R.string.health_pending,row.pending))
            if(row.failed > 0 || details) Text(tr(R.string.health_failed,row.failed))
            Text(tr(R.string.health_review,row.review))
            if(details) Text(tr(R.string.capture_review_help),style = MaterialTheme.typography.bodySmall)
            if(lastConfirmed.status == CatalogReadStatus.READY) Text(tr(R.string.trust_last_success,lastConfirmed.values.singleOrNull()?.let {
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(com.hipeteam.autoledger.i18n.AppText.locale()).withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(it))
            } ?: tr(R.string.health_none)))
            if(details) Text(tr(R.string.trust_capture_verified_help),style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onReview,enabled = row.review > 0) { Text(tr(R.string.ui_thong_bao_can_kiem_tra)) }
            if(details) OutlinedButton(onClick = { vm.reprocess(com.hipeteam.autoledger.data.repository.ReprocessFilter(status = "UNSUPPORTED")) },
                enabled = !busy && row.review > 0) { Text(tr(R.string.capture_retry_unknown)) }
            if(details) Text(tr(R.string.health_last,row.lastReceivedAt?.let {
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(com.hipeteam.autoledger.i18n.AppText.locale()).withZone(java.time.ZoneId.systemDefault())
                    .format(java.time.Instant.ofEpochMilli(it))
            } ?: tr(R.string.health_none)))
            if(details || row.pending > 0 || waiting > 0 || orderDecisionFailed) OutlinedButton(onClick = vm::recoverPending,enabled = !busy && (row.pending > 0 || waiting > 0 || orderDecisionFailed)) { Text(tr(R.string.health_recover)) }
            if(details) OutlinedButton(onClick = { vm.reprocess(com.hipeteam.autoledger.data.repository.ReprocessFilter(status = "RETRYABLE_ERROR")) },enabled = !busy && row.failed > 0) { Text(tr(R.string.health_retry_failed)) }
        } }
        item {
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(canCancel) TextButton(onClick = vm::cancelReprocess) { Text(tr(R.string.ui_dung_tac_vu)) }
            if(details) Text(tr(R.string.health_help),style = MaterialTheme.typography.bodySmall)
        }
    }
}
