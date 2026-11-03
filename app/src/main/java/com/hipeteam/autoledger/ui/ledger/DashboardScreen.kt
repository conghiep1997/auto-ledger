package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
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
    val budgetState by vm.budgetReadState.collectAsStateWithLifecycle()
    var showBarChart by rememberSaveable(range) { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().testTag("dashboard").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ReportPeriodControls(vm,range,zone,hidden,compact = true) { vm.setAmountsHidden(!hidden) } }
        item { DashboardSummary(report.totals,hidden,compact = true,previousTotals = report.previousTotals) }

        val overallBudget = budgetState.values.firstOrNull { it.categoryId.isEmpty() }
        if (!hidden && range.period == ReportPeriod.MONTH && overallBudget != null && overallBudget.limit > 0) item {
            val currentMonth = java.time.YearMonth.now(java.time.ZoneId.of(zone))
            val selectedMonth = java.time.YearMonth.from(range.date)
            val isCurrentMonth = selectedMonth == currentMonth
            val today = java.time.LocalDate.now(java.time.ZoneId.of(zone))
            val daysRemaining = if (isCurrentMonth) maxOf(1, today.lengthOfMonth() - today.dayOfMonth + 1) else 0
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(R.string.planning_budget), style = MaterialTheme.typography.titleSmall)
                        Text("${money(overallBudget.spent)} / ${money(overallBudget.limit)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(
                        progress = { overallBudget.fraction },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = if (overallBudget.remaining < 0) MaterialTheme.colorScheme.error else if (overallBudget.fraction > 0.85f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (overallBudget.remaining > 0) {
                            if (isCurrentMonth && daysRemaining > 0) {
                                val daily = overallBudget.remaining / daysRemaining
                                Text(tr(R.string.planning_daily_allowance, money(daily), daysRemaining),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Text("${tr(R.string.planning_remaining)}: ${money(overallBudget.remaining)}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            Text(tr(R.string.planning_over_budget_warning, money(-overallBudget.remaining)),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        if(reviewCount > 0) item {
            Card(onClick = onReview,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(16.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LedgerIcon(LedgerSymbol.BELL, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.notifications_to_review,reviewCount),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f))
                    LedgerIcon(LedgerSymbol.RIGHT, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        if (!report.error && !hidden) {
            item { key(range,zone) { CategoryChart(report.categories,categories,report.totals,compact = true,onCategoryHistory = { cat -> vm.setFilter(com.hipeteam.autoledger.data.repository.HistoryFilter(category = cat, type = "EXPENSE")); onMonthHistory() }) } }
            item {
                if(chartState.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryData)
                else if(chartState.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                else key(range,zone,showBarChart) {
                    if (range.period == ReportPeriod.MONTH && !showBarChart) {
                        MonthCalendarChart(
                            points = chartState.values,
                            date = range.date,
                            zone = zone,
                            compact = true,
                            onHistory = onChartHistory,
                            onToggleView = { showBarChart = true }
                        )
                    } else {
                        TrendChart(
                            points = chartState.values,
                            zone = zone,
                            period = range.period,
                            line = false,
                            compact = true,
                            onToggleView = if (range.period == ReportPeriod.MONTH) { { showBarChart = false } } else null,
                            onHistory = onChartHistory
                        )
                    }
                }
            }
        }
        if(hidden) item {
            TextButton(onClick = { vm.setAmountsHidden(false) },modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.charts_show_with_amounts))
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
        val activeRecent = recent.filter { it.status == "ACTIVE" }
        items(activeRecent.take(5),key = { it.id }) { t -> TransactionRow(t,categories,zone,extendedSources) { vm.open(t.id) } }
        if(activeRecent.isEmpty() && recentState.status == CatalogReadStatus.READY) item { EmptyState(tr(R.string.ui_chua_co_giao_dich), tr(R.string.manual_empty_help),tr(R.string.manual_add),onAdd) }
        if (!access || !connected) item { CaptureAccessReminder(access,connected,openAccess,onHealth,compact = true) }
        if (sources.values.none { it.isNotBlank() } && extendedSources.none { it.enabled }) item {
            TextButton(onClick = onSourcePicker,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.source_add_apps)) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
