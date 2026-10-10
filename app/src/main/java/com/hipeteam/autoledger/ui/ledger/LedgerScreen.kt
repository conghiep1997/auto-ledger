package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.categoryLabel

import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.HistoryFilter
import com.hipeteam.autoledger.transaction.model.TransactionSummary
import com.hipeteam.autoledger.transaction.transfer.*
import com.hipeteam.autoledger.ui.transactions.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun LedgerScreen(vm: LedgerViewModel, capture: IngestionViewModel, hasAccess: () -> Boolean, openAccess: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var reviewInbox by rememberSaveable { mutableStateOf(false) }
    var returnToAccounts by rememberSaveable { mutableStateOf(false) }
    var requestSourcePicker by rememberSaveable { mutableStateOf(false) }
    val access = rememberNotificationAccess(hasAccess)
    val toolbarDensity = androidx.compose.ui.platform.LocalDensity.current
    val toolbarWindow = androidx.compose.ui.platform.LocalWindowInfo.current
    val compactToolbar = with(toolbarDensity) { toolbarWindow.containerSize.width.toDp() } < 360.dp || toolbarDensity.fontScale > 1.25f
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val reviewCount by capture.reviewCount.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canCancel by vm.canCancel.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val captureMessage by capture.message.collectAsStateWithLifecycle()
    LaunchedEffect(captureMessage) {
        if(captureMessage == tr(R.string.ui_a_cap_nhat)) {
            snackbar.showSnackbar(requireNotNull(captureMessage),duration = SnackbarDuration.Short)
            capture.dismissMessage()
        }
    }
    val context = LocalContext.current
    var backupUri by rememberSaveable { mutableStateOf<String?>(null) }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }
    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        backupUri = uri?.toString()
    }
    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: SecurityException) { /* Some providers offer only a temporary grant. */ }
        }
        restoreUri = uri?.toString()
    }
    var exportAll by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.export({ context.contentResolver.openOutputStream(uri) },exportAll)
    }
    BackHandler(enabled = tab != 0 || reviewInbox) {
        if(reviewInbox) reviewInbox = false
        else if(tab == 1 && returnToAccounts) { tab = 3; settingsPage = SettingsPage.ACCOUNTS; returnToAccounts = false }
        else { tab = 0; settingsPage = SettingsPage.MAIN; returnToAccounts = false }
    }
    val tabs = listOf(tr(R.string.ui_tong_quan), tr(R.string.ui_giao_dich_more), tr(R.string.navigation_planning), tr(R.string.ui_cai_at))
    Scaffold(snackbarHost = { SnackbarHost(snackbar) },bottomBar = {
        Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 960.dp)) { LedgerBottomBar(tab,tabs,onSelect = {
                if(it == 2 && tab != 2) vm.choosePeriod(ReportPeriod.MONTH)
                if(it != tab) settingsPage = SettingsPage.MAIN
                tab = it; reviewInbox = false; returnToAccounts = false
            },onAdd = { adding = true }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding),horizontalAlignment = Alignment.CenterHorizontally) {
          Column(Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp,vertical = 8.dp)) {
                if(!(tab == 3 && settingsPage == SettingsPage.SOURCES)) Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    if(androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f) Text("AUTOLEDGER",Modifier.weight(1f),maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.primary)
                    else Spacer(Modifier.weight(1f))
                    if(!(tab == 3 && settingsPage == SettingsPage.SOURCES)) TextButton(onClick = { tab = 3; reviewInbox = false; settingsPage = SettingsPage.SOURCES; returnToAccounts = false },
                        modifier = Modifier.testTag("manage-money-sources").semantics { contentDescription = tr(R.string.source_toolbar) }) {
                        LedgerIcon(LedgerSymbol.WALLET); Spacer(Modifier.width(6.dp)); Text(tr(if(compactToolbar) R.string.ux_sources_short else R.string.source_toolbar))
                    }
                    if(tab == 1 && !reviewInbox) IconButton(onClick = { vm.setAmountsHidden(!hidden) },
                        modifier = Modifier.semantics { contentDescription = tr(if(hidden) R.string.amounts_show else R.string.amounts_hide) }) { LedgerIcon(LedgerSymbol.EYE) }
                    IconButton(onClick = { if(tab != 1) returnToAccounts = false; tab = 1; settingsPage = SettingsPage.MAIN; reviewInbox = true; capture.showDismissed(false) },
                        modifier = Modifier.semantics {
                            contentDescription = tr(R.string.visual_review_action)
                            stateDescription = tr(R.string.ui_can_kiem_tra,reviewCount)
                        }) {
                        BadgedBox(badge = { if(reviewCount > 0) Badge(Modifier.testTag("review-count-badge")) { Text(if(reviewCount > 99) "99+" else reviewCount.toString()) } }) {
                            LedgerIcon(LedgerSymbol.BELL)
                        }
                    }
                }
                    Text(tr(when {
                        reviewInbox -> R.string.visual_review_action
                        tab == 0 -> R.string.visual_dashboard_title
                        tab == 1 -> R.string.ui_lich_su_giao_dich
                        tab == 2 -> R.string.planning_title
                        settingsPage == SettingsPage.CATALOG -> R.string.ui_danh_muc_quy_tac
                        settingsPage == SettingsPage.ACCOUNTS -> R.string.accounts_title
                        settingsPage == SettingsPage.HEALTH -> R.string.health_title
                        settingsPage == SettingsPage.SOURCES -> R.string.source_manager_title
                        else -> R.string.ui_cai_at
                    }),modifier = Modifier.fillMaxWidth().testTag("screen-title"),style = MaterialTheme.typography.headlineSmall)
            }
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if(canCancel) TextButton(onClick = vm::cancel) { Text(tr(R.string.ui_dung_tac_vu)) }
            }
            (message ?: captureMessage?.takeUnless { it == tr(R.string.ui_a_cap_nhat) })?.let { text ->
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(text),Modifier.weight(1f),style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.dismissMessage(); capture.dismissMessage() }) { Text(tr(R.string.ui_ong)) }
                }
            }
            when(tab) {
                0 -> Dashboard(vm,capture,access,openAccess,onHealth = { settingsPage = SettingsPage.HEALTH; tab = 3 },onSourcePicker = { requestSourcePicker = true; tab = 3; settingsPage = SettingsPage.SOURCES; capture.dismissSourceSetup() },onChartHistory = { bucket,type -> vm.showChartHistory(bucket,type); tab = 1; reviewInbox = false },onAdd = { adding = true },onSetup = { settingsPage = SettingsPage.SOURCES; tab = 3 },onHistory = { tab = 1 },onMonthHistory = { vm.showMonthHistory(); tab = 1 },onReview = { tab = 1; reviewInbox = true; capture.showDismissed(false) },onExport = {
                    exportAll = false; export.launch("AutoLedger-${vm.month.value}.csv")
                })
                1 -> if(reviewInbox) NotificationReviewScreen(capture,showTitle = false,hasAccess = hasAccess,openAccess = openAccess,onHealth = { reviewInbox = false; tab = 3; settingsPage = SettingsPage.HEALTH }) { reviewInbox = false }
                     else HistoryScreen(vm,capture,onAdd = { adding = true },onReview = { reviewInbox = true; capture.showDismissed(false) },showPrivacyControl = false)
                2 -> PlanningScreen(vm)
                else -> SettingsScreen(vm,capture,hasAccess,openAccess,page = settingsPage,onPageChange = { settingsPage = it },onBackup = { backupExport.launch("AutoLedger-${java.time.LocalDate.now()}.albk") },onRestore = { backupImport.launch(arrayOf("application/octet-stream","application/*")) },
                    requestSourcePicker = requestSourcePicker,onSourcePickerShown = { requestSourcePicker = false },onAccountHistory = { tab = 1; reviewInbox = false; returnToAccounts = true },onReview = { tab = 1; reviewInbox = true; returnToAccounts = false; settingsPage = SettingsPage.MAIN; capture.showDismissed(false) }) {
                    exportAll = true; export.launch("AutoLedger-all.csv")
                }
            }
        }
    }
    }
    if(adding) ManualEntryDialog(vm) { adding = false }
    backupUri?.let { destination -> BackupPasswordDialog(false,onDismiss = { backupUri = null }) { password ->
        backupUri = null
        vm.createBackup({ context.contentResolver.openOutputStream(destination.toUri()) },password)
    } }
    restoreUri?.let { uri -> BackupPasswordDialog(true,onDismiss = { restoreUri = null }) { password ->
        restoreUri = null; vm.restoreBackup({ context.contentResolver.openInputStream(uri.toUri()) },password)
    } }
    val detail by vm.detail.collectAsStateWithLifecycle()
    detail?.let { TransactionEditor(it,vm) }
    val review by capture.review.collectAsStateWithLifecycle()
    val learningSources by capture.extendedSources.collectAsStateWithLifecycle()
    var learningEntry by remember { mutableStateOf<com.hipeteam.autoledger.data.repository.ManualEntry?>(null) }
    LaunchedEffect(review?.raw?.id) { learningEntry = null }
    review?.let { selected ->
        val categories by vm.categories.collectAsStateWithLifecycle()
        val zone by vm.zone.collectAsStateWithLifecycle()
        val reviewBusy by capture.busy.collectAsStateWithLifecycle()
        val error by capture.reviewError.collectAsStateWithLifecycle()
        val recent by capture.transactions.collectAsStateWithLifecycle()
        val orderSource = selected.raw.reason == "ORDER_REQUIRES_REVIEW" || learningSources.any {
            it.packageName == selected.raw.packageName && it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS
        }
        ManualNotificationDialog(selected,categories,zone,reviewBusy,error,capture::closeReview,
            onSave = { capture.confirmNotification(selected.raw.id,it) },
            onDismiss = { capture.dismissNotification(selected.raw.id,it) },
            onOpenRelated = { capture.closeReview(); vm.open(it) },onAcceptRelated = { capture.acknowledgeReview(selected.raw.id) },
            recentIds = recent.filter { it.type == "EXPENSE" && it.status == "ACTIVE" }.mapNotNull { it.category?.takeIf(String::isNotBlank) }.distinct(),
            initialDraft = capture.reviewDraft,onDraftChange = capture::saveReviewDraft,
            isOrderSource = orderSource,
            onLearn = if(!orderSource && learningSources.any { it.packageName == selected.raw.packageName }) ({ entry -> learningEntry = entry }) else null)
        learningEntry?.let { entry ->
            com.hipeteam.autoledger.ui.transactions.ExtendedSourceDialog(capture,
                learningSources.firstOrNull { it.packageName == selected.raw.packageName },emptyList(),
                initialPackage = selected.raw.packageName,initialSample = selected.raw.rawText,initialAmount = entry.amount,initialType = entry.type,
                onConfirmLearn = { source -> capture.confirmAndLearn(selected.raw.id,entry,source) }) { learningEntry = null }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Dashboard(vm: LedgerViewModel,capture: IngestionViewModel,access: Boolean,openAccess: () -> Unit,onHealth: () -> Unit,onSourcePicker: () -> Unit,onChartHistory: (com.hipeteam.autoledger.data.repository.TimeBucket,String) -> Unit,onAdd: () -> Unit,onSetup: () -> Unit,onHistory: () -> Unit,onMonthHistory: () -> Unit,onReview: () -> Unit,onExport: () -> Unit) {
    val setupPrompt by capture.sourceSetupPrompt.collectAsStateWithLifecycle()
    val connected by capture.captureConnected.collectAsStateWithLifecycle()
    val chartState by vm.chartReadState.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val sources by capture.sources.collectAsStateWithLifecycle()
    val extendedSources by capture.extendedSources.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val recentState by capture.transactionReadState.collectAsStateWithLifecycle()
    val recent = recentState.values
    val reviewCount by capture.reviewCount.collectAsStateWithLifecycle()
    val provisionalCount by vm.provisionalCount.collectAsStateWithLifecycle()
    val uncategorizedCount by vm.uncategorizedCount.collectAsStateWithLifecycle()
    val budgets by vm.budgetReadState.collectAsStateWithLifecycle()
    val recurring by vm.recurringReadState.collectAsStateWithLifecycle()
    val previousSpending by vm.previousSpending.collectAsStateWithLifecycle()
    val provisionalState by vm.provisionalReadState.collectAsStateWithLifecycle()
    val uncategorizedState by vm.uncategorizedReadState.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().testTag("dashboard").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!access || !connected) item { CaptureAccessReminder(access,connected,openAccess,onHealth,compact = setupPrompt == false) }
        if (setupPrompt == true) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr(R.string.source_welcome_question),style = MaterialTheme.typography.titleMedium)
                        Text(tr(R.string.source_welcome_help),style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                onSourcePicker()
                            }) { Text(tr(R.string.source_find_apps)) }
                            TextButton(onClick = capture::dismissSourceSetup) { Text(tr(R.string.source_later)) }
                        }
                    }
                }
        }
        item { ReportPeriodControls(vm,range,zone) }
        item { DashboardSummary(report.totals,hidden) { vm.setAmountsHidden(!hidden) } }
        item {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(R.string.trust_at_glance),style = MaterialTheme.typography.titleMedium)
                if(!report.error && (provisionalState.status == CatalogReadStatus.ERROR || uncategorizedState.status == CatalogReadStatus.ERROR)) CatalogReadError(vm::retryData)
                if(provisionalCount > 0) TextButton(onClick = {
                    vm.setFilter(com.hipeteam.autoledger.data.repository.HistoryFilter(status = "PROVISIONAL")); onHistory()
                }) { Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.trust_provisional_count,provisionalCount),color = MaterialTheme.colorScheme.tertiary) }
                if(uncategorizedCount > 0) TextButton(onClick = {
                    vm.setFilter(com.hipeteam.autoledger.data.repository.HistoryFilter(category = "__UNCATEGORIZED__",status = "ACTIVE")); onHistory()
                }) { Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.trust_uncategorized_count,uncategorizedCount)) }
                if(!hidden) {
                    val previous = previousSpending.values.singleOrNull()
                    report.totals?.let { current -> if(previous != null && previousSpending.status == CatalogReadStatus.READY) {
                        Text(tr(R.string.trust_previous_comparison,money(current.expenses),money(previous)))
                    } }
                    budgets.values.firstOrNull { it.categoryId.isEmpty() }?.let { budget ->
                        Text(tr(R.string.trust_budget_remaining,money(budget.remaining)),color = if(budget.remaining < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                }
                val today = java.time.LocalDate.now(java.time.ZoneId.of(zone))
                val due = recurring.values.count { it.enabled && java.time.LocalDate.parse(it.nextDate) <= today.plusDays(3) }
                if(due > 0) Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.trust_due_soon,due))
                Text(tr(R.string.trust_capture_scope),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
        }
        item {
            OutlinedButton(onClick = onMonthHistory,modifier = Modifier.fillMaxWidth()) {
                Text(tr(if(range.period == ReportPeriod.MONTH) R.string.history_selected_month else R.string.history_selected_period))
            }
        }
        if(reviewCount > 0) item {
            Card(onClick = onReview,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.notifications_to_review,reviewCount),style = MaterialTheme.typography.titleMedium)
                    Text(tr(R.string.ui_chon_thu_chi_so_tien_va_muc),style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if(report.error || recentState.status == CatalogReadStatus.ERROR) item {
            Text(tr(if(report.error) R.string.ui_khong_tinh_uoc_tong_kiem_tra_du else R.string.ui_khong_oc_uoc_lich_su_giao_dich),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { vm.retryData(); capture.retryReads() }) { Text(tr(R.string.retry_action)) }
        }
        if (sources.values.none { it.isNotBlank() } && extendedSources.none { it.enabled }) item {
            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(16.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(R.string.ui_bat_au_ghi_nhan),style = MaterialTheme.typography.titleMedium)
                        Text(tr(R.string.ui_bat_nguon_thong_bao_tai_chinh),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = onSetup) { Text(tr(R.string.ui_thiet_lap_nguon),style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        if (!report.error && !hidden) {
            item {
                if(chartState.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryData)
                else if(chartState.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                else key(range,zone) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
                        if(maxWidth >= 840.dp && !largeText) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(Modifier.weight(1f)) { TrendChart(chartState.values,zone,range.period,false,onChartHistory) }
                            Box(Modifier.weight(1f)) { TrendChart(chartState.values,zone,range.period,true,onChartHistory) }
                        } else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            TrendChart(chartState.values,zone,range.period,false,onChartHistory)
                            TrendChart(chartState.values,zone,range.period,true,onChartHistory)
                        }
                    }
                }
            }
            item { key(range,zone) { CategoryChart(report.categories,categories,report.totals) } }
        }
        item {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.ui_giao_dich_gan_ay),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onHistory) { Text(tr(R.string.ui_xem_tat_ca)) }
            }
        }
        items(if(hidden) emptyList() else recent.take(5),key = { it.id }) { t -> TransactionRow(t,categories,zone,extendedSources) { vm.open(t.id) } }
        if(recent.isEmpty() && recentState.status == CatalogReadStatus.READY) item { EmptyState(tr(R.string.ui_chua_co_giao_dich), tr(R.string.manual_empty_help),tr(R.string.manual_add),onAdd) }
        item {
            OutlinedButton(onClick = onExport,enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(tr(if(range.period == ReportPeriod.MONTH) R.string.ui_xuat_csv_thang_nay else R.string.export_selected_period)) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TransactionRow(t: TransactionSummary,categories: List<CategoryEntity>,zone: String,extended: List<com.hipeteam.autoledger.source.ExtendedSource>,onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val separateCards by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.separateCards.collectAsStateWithLifecycle(initialValue = false)
    val hidden by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.amountsHidden.collectAsStateWithLifecycle(initialValue = true)
    val datePattern = tr(R.string.history_date_pattern)
    val formatter = remember(zone,datePattern) { DateTimeFormatter.ofPattern(datePattern,com.hipeteam.autoledger.i18n.AppText.locale()).withZone(ZoneId.of(zone)) }
    val category = categories.find { it.id == t.category }?.let(::categoryLabel) ?: tr(R.string.ui_chua_phan_loai)
    val incoming = t.type in listOf("INCOME","REFUND")
    val displaySource = extended.firstOrNull { t.source == "GENERIC" && it.packageName == com.hipeteam.autoledger.source.ExtendedAccountIdentity.packageName(t.accountIdentifier) }?.let { source ->
        if(separateCards) com.hipeteam.autoledger.source.ExtendedAccountIdentity.cardSuffix(t.accountIdentifier)?.let { "${source.label} • **** $it" } ?: source.label else source.label
    }
        ?: if(t.source == "UNKNOWN") tr(R.string.manual_source) else sourceLabel(t.source)
    Card(onClick = onClick,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp),horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.Top) {
            CategoryAvatar(t.category,incoming = incoming)
            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(category,Modifier.fillMaxWidth(),style = MaterialTheme.typography.titleMedium)
                    Text(if(hidden) "••••••" else (if(incoming) "+" else if(t.type == "EXPENSE") "−" else "") + money(t.amount),
                        style = MaterialTheme.typography.titleMedium,color = if(incoming) MaterialTheme.colorScheme.secondary else if(t.type == "EXPENSE") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface)
                }
                if(!hidden && !t.description.isNullOrBlank()) Text(t.description,style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("$displaySource · ${formatter.format(Instant.ofEpochMilli(t.transactionTime))} · ${typeLabel(t.type)}",
                    style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                if(t.status == "IGNORED") Text(tr(R.string.ui_a_bo_qua),style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.tertiary)
                if(t.bookingState == "PROVISIONAL") Text(tr(R.string.trust_provisional),style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(vm: LedgerViewModel,capture: IngestionViewModel,onAdd: () -> Unit,onReview: () -> Unit,showPrivacyControl: Boolean = true) {
    val sources by capture.sources.collectAsStateWithLifecycle()
    val extendedSources by capture.extendedSources.collectAsStateWithLifecycle()
    val historyState by vm.historyReadState.collectAsStateWithLifecycle()
    val rows = historyState.values
    val filter by vm.filter.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accountReadState.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val suggestions by capture.suggestions.collectAsStateWithLifecycle()
    val reviewCount by capture.reviewCount.collectAsStateWithLifecycle()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(filter.start,filter.end,zone) {
        val timezone = ZoneId.of(zone)
        from = if(filter.start==Long.MIN_VALUE) "" else Instant.ofEpochMilli(filter.start).atZone(timezone).toLocalDate().toString()
        to = if(filter.end==Long.MAX_VALUE) "" else Instant.ofEpochMilli(filter.end-1).atZone(timezone).toLocalDate().toString()
    }
    var manual by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<RelationCandidate?>(null) }
    LazyColumn(Modifier.fillMaxSize().testTag("history-list").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {

            if(showPrivacyControl) TextButton(onClick = { vm.setAmountsHidden(!hidden) }) { Text(tr(if(hidden) R.string.amounts_show else R.string.amounts_hide)) }
            TextField(filter.search,{ vm.setFilter(filter.copy(search = it,page = 0)) },label = { Text(tr(R.string.ui_tim_theo_mo_ta)) },
                leadingIcon = { LedgerIcon(LedgerSymbol.SEARCH) },modifier = Modifier.fillMaxWidth(),singleLine = true,
                shape = MaterialTheme.shapes.medium,colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
            Spacer(Modifier.height(12.dp))
            SegmentedOptions(filter.type,listOf("" to tr(R.string.ui_tat_ca),"INCOME" to tr(R.string.ui_thu_nhap),"EXPENSE" to tr(R.string.ui_chi_tieu))) {
                vm.setFilter(filter.copy(type = it,page = 0))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onReview) { Text(tr(R.string.ui_can_kiem_tra, reviewCount),style = MaterialTheme.typography.labelMedium) }
                FilterChip(selected = filter.category == "__UNCATEGORIZED__",onClick = {
                    vm.setFilter(filter.copy(category = if(filter.category == "__UNCATEGORIZED__") "" else "__UNCATEGORIZED__",page = 0))
                },label = { Text(tr(R.string.ui_chua_phan_loai)) })
            }
            if(filter.start != Long.MIN_VALUE && filter.end != Long.MAX_VALUE) {
                val formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",com.hipeteam.autoledger.i18n.AppText.locale())
                Text("${Instant.ofEpochMilli(filter.start).atZone(ZoneId.of(zone)).format(formatter)} \u2013 ${Instant.ofEpochMilli(filter.end-1).atZone(ZoneId.of(zone)).format(formatter)}",style = MaterialTheme.typography.bodySmall)
            }
            val activeFilters = listOf(filter.type.isNotBlank(),filter.source.isNotBlank(),filter.category.isNotBlank(),
                filter.status.isNotBlank(),filter.account.isNotBlank(),filter.start != Long.MIN_VALUE || filter.end != Long.MAX_VALUE).count { it }
            TextButton(onClick = { filtersExpanded = !filtersExpanded }) {
                LedgerIcon(LedgerSymbol.FILTER,Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr(R.string.history_show_filters,activeFilters))
            }
            if(filter.copy(page = 0) != HistoryFilter()) TextButton(onClick = { vm.setFilter(HistoryFilter()); from = ""; to = "" }) { Text(tr(R.string.clear_filters)) }
        }
        if(historyState.status == CatalogReadStatus.ERROR) item {
            Text(tr(R.string.ui_khong_oc_uoc_lich_su_giao_dich),color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::retryData) { Text(tr(R.string.retry_action)) }
        }
        else if(historyState.status == CatalogReadStatus.LOADING) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if(rows.isEmpty()) item { EmptyState(tr(R.string.ui_khong_co_giao_dich), tr(R.string.ui_thu_thay_oi_bo_loc_hoac_kiem),tr(R.string.manual_add),onAdd) }
        val dayFormatter = DateTimeFormatter.ofPattern(tr(R.string.history_day_pattern),com.hipeteam.autoledger.i18n.AppText.locale())
        val timezone = ZoneId.of(zone)
        rows.groupBy { Instant.ofEpochMilli(it.transactionTime).atZone(timezone).toLocalDate() }.forEach { (day,transactions) ->
            item(key = "day-$day") {
                Text(day.format(dayFormatter),style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,modifier = Modifier.padding(top = 8.dp))
            }
            items(transactions,key = { it.id }) { t -> TransactionRow(t,categories,zone,extendedSources) { vm.open(t.id) } }
        }
        item {
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.setFilter(filter.copy(page = filter.page-1)) },enabled = filter.page > 0,
                    modifier = Modifier.semantics { contentDescription = tr(R.string.ui_trang_truoc) }) { LedgerIcon(LedgerSymbol.LEFT) }
                Text(tr(R.string.page_number,filter.page+1))
                IconButton(onClick = { vm.setFilter(filter.copy(page = filter.page+1)) },enabled = rows.size == 50,
                    modifier = Modifier.semantics { contentDescription = tr(R.string.next_page) }) { LedgerIcon(LedgerSymbol.RIGHT) }
            }
            OutlinedButton(onClick = { manual = true },enabled = !busy) { Text(tr(R.string.ui_lien_ket_chuyen_noi_bo)) }
        }
        if(suggestions.isNotEmpty()) item { Text(tr(R.string.ui_goi_y_can_xac_nhan),style = MaterialTheme.typography.titleMedium) }
        items(suggestions.take(10)) { candidate ->
            OutlinedButton(onClick = { confirm = candidate },enabled = !busy) {
                Text("#${candidate.first} ↔ #${candidate.second}: ${if(candidate.kind == RelationKind.INTERNAL_TRANSFER) tr(R.string.ui_chuyen_noi_bo) else tr(R.string.ui_giao_dich_trung)}")
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if(filtersExpanded) ModalBottomSheet(onDismissRequest = { filtersExpanded = false }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 580.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr(R.string.visual_filter_title),style = MaterialTheme.typography.titleLarge)
            SearchableChoice(tr(R.string.accounts_title),filter.account,listOf("" to tr(R.string.ui_tat_ca)) + accounts.values.map { it.key to accountLabel(it,extendedSources,sources) }) {
                vm.setFilter(filter.copy(account = it,page = 0))
            }
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Choice(tr(R.string.ui_loai),filter.type,listOf("" to tr(R.string.ui_tat_ca)) + listOf("INCOME","EXPENSE","TRANSFER","REFUND","UNKNOWN").map { it to typeLabel(it) }) { vm.setFilter(filter.copy(type = it,page = 0)) }
                Choice(tr(R.string.ui_nguon),filter.source,listOf("" to tr(R.string.ui_tat_ca),"TPBANK" to "TPBank","VIB" to "VIB","MOMO" to "MoMo","GENERIC" to tr(R.string.extended_source_label),"UNKNOWN" to tr(R.string.manual_source))) { vm.setFilter(filter.copy(source = it,page = 0)) }
                Choice(tr(R.string.ui_danh_muc),filter.category,listOf("" to tr(R.string.ui_tat_ca),"__UNCATEGORIZED__" to tr(R.string.ui_chua_phan_loai)) + categories.filter { it.enabled }.map { it.id to categoryLabel(it) }) { vm.setFilter(filter.copy(category = it,page = 0)) }
                Choice(tr(R.string.ui_trang_thai),filter.status,listOf("" to tr(R.string.ui_tat_ca),"ACTIVE" to tr(R.string.ui_ang_tinh),"PROVISIONAL" to tr(R.string.trust_provisional),"IGNORED" to tr(R.string.ui_bo_qua))) { vm.setFilter(filter.copy(status = it,page = 0)) }
            }

            TextButton(onClick = { dates = !dates }) { Text(tr(R.string.ui_khoang_ngay)) }
            if(dates) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to R.string.period_today,6 to R.string.period_week,29 to R.string.period_month).forEach { (days,label) ->
                        OutlinedButton(onClick = {
                            val today = LocalDate.now(ZoneId.of(zone))
                            from = today.minusDays(days.toLong()).toString(); to = today.toString(); vm.dates(from,to)
                        }) { Text(tr(label)) }
                    }
                }
                DateChoice(tr(R.string.date_from),from) { from = it }
                DateChoice(tr(R.string.date_to),to) { to = it }
                val validRange = from.isBlank() || to.isBlank() || from <= to
                if(!validRange) Text(tr(R.string.date_range_error),color = MaterialTheme.colorScheme.error)
                Row { TextButton(onClick = { vm.dates(from,to) },enabled = validRange) { Text(tr(R.string.ui_ap_dung)) }; TextButton(onClick = { from = ""; to = ""; vm.dates("","") }) { Text(tr(R.string.ui_xoa_khoang_ngay)) } }
            }
            Button(onClick = { filtersExpanded = false },modifier = Modifier.fillMaxWidth()) {
                val count = listOf(filter.type.isNotBlank(),filter.source.isNotBlank(),filter.category.isNotBlank(),filter.status.isNotBlank(),filter.account.isNotBlank(),filter.start != Long.MIN_VALUE || filter.end != Long.MAX_VALUE).count { it }
                Text(tr(R.string.history_hide_filters,count))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    confirm?.let { candidate ->
        LedgerAlertDialog(onDismissRequest = { confirm = null },title = { Text(tr(R.string.ui_xac_nhan_lien_ket)) },text = {
            Text(if(candidate.kind == RelationKind.INTERNAL_TRANSFER) tr(R.string.ui_ban_xac_nhan_ca_hai_tai_khoan)
                else tr(R.string.ui_ban_xac_nhan_hai_thong_bao_la))
        },confirmButton = { TextButton(onClick = { capture.confirm(candidate); confirm = null }) { Text(tr(R.string.ui_xac_nhan)) } },dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr(R.string.ui_huy)) } })
    }
    if(manual) ManualTransferDialog(vm) { manual = false }
}
