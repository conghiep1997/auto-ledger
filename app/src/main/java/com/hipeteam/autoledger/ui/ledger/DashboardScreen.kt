package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.ui.transactions.*

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun Dashboard(vm: LedgerViewModel,capture: IngestionViewModel,access: Boolean,openAccess: () -> Unit,onHealth: () -> Unit,onSourcePicker: () -> Unit,onChartHistory: (com.hipeteam.autoledger.data.repository.TimeBucket,String) -> Unit,onAdd: () -> Unit,onMonthHistory: () -> Unit,onReview: () -> Unit) {
    val connected by capture.captureConnected.collectAsStateWithLifecycle()
    val chartState by vm.chartReadState.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val sources by capture.sources.collectAsStateWithLifecycle()
    val extendedSources by capture.extendedSources.collectAsStateWithLifecycle()
    val recentState by capture.transactionReadState.collectAsStateWithLifecycle()
    val recent = recentState.values
    val reviewCount by capture.reviewCount.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().testTag("dashboard").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ReportPeriodControls(vm,range,zone,hidden,compact = true) { vm.setAmountsHidden(!hidden) } }
        item { DashboardSummary(report.totals,hidden,compact = true,previousTotals = report.previousTotals) }
        if (!report.error && !hidden) {
            item { key(range,zone) { CategoryChart(report.categories,categories,report.totals,compact = true) } }
            item {
                if(chartState.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryData)
                else if(chartState.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                else key(range,zone) { TrendChart(chartState.values,zone,range.period,false,compact = true,onHistory = onChartHistory) }
            }
        }
        if(hidden) item {
            TextButton(onClick = { vm.setAmountsHidden(false) },modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.charts_show_with_amounts))
            }
        }
        if(reviewCount > 0) item {
            Card(onClick = onReview,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.notifications_to_review,reviewCount),style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if(report.error || recentState.status == CatalogReadStatus.ERROR) item {
            Text(tr(if(report.error) R.string.ui_khong_tinh_uoc_tong_kiem_tra_du else R.string.ui_khong_oc_uoc_lich_su_giao_dich),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { vm.retryData(); capture.retryReads() }) { Text(tr(R.string.retry_action)) }
        }
        item {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.ui_giao_dich_gan_ay),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onMonthHistory) { Text(tr(R.string.ui_xem_tat_ca)) }
            }
        }
        items(if(hidden) emptyList() else recent.take(5),key = { it.id }) { t -> TransactionRow(t,categories,zone,extendedSources) { vm.open(t.id) } }
        if(recent.isEmpty() && recentState.status == CatalogReadStatus.READY) item { EmptyState(tr(R.string.ui_chua_co_giao_dich), tr(R.string.manual_empty_help),tr(R.string.manual_add),onAdd) }
        if (!access || !connected) item { CaptureAccessReminder(access,connected,openAccess,onHealth,compact = true) }
        if (sources.values.none { it.isNotBlank() } && extendedSources.none { it.enabled }) item {
            TextButton(onClick = onSourcePicker,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.source_add_apps)) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
