package com.hipeteam.autoledger.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.transactions.*

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun LedgerScreen(
    vm: LedgerViewModel,
    capture: IngestionViewModel,
    hasAccess: () -> Boolean,
    openAccess: () -> Unit,
    openQuickRecord: Boolean = false,
    onQuickRecordHandled: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openQuickRecord) {
        if (openQuickRecord) {
            adding = true
            onQuickRecordHandled()
        }
    }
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
    val savedMessage = tr(R.string.ui_a_luu)
    LaunchedEffect(message) {
        if (message == savedMessage) {
            snackbar.showSnackbar(savedMessage, duration = SnackbarDuration.Short)
            vm.dismissMessage()
        }
    }
    val captureMessage by capture.message.collectAsStateWithLifecycle()
    LaunchedEffect(captureMessage) {
        if (captureMessage == tr(R.string.ui_a_cap_nhat)) {
            snackbar.showSnackbar(requireNotNull(captureMessage), duration = SnackbarDuration.Short)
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
        if (uri != null) vm.export({ context.contentResolver.openOutputStream(uri) }, exportAll)
    }
    BackHandler(enabled = tab != 0 || reviewInbox) {
        if (reviewInbox) reviewInbox = false
        else if (tab == 1 && returnToAccounts) { tab = 3; settingsPage = SettingsPage.ACCOUNTS; returnToAccounts = false }
        else { tab = 0; settingsPage = SettingsPage.MAIN; returnToAccounts = false }
    }
    val tabs = listOf(tr(R.string.ui_tong_quan), tr(R.string.ux_navigation_history), tr(R.string.navigation_planning), tr(R.string.ui_cai_at))
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.widthIn(max = 960.dp)) {
                LedgerBottomBar(tab, tabs, onSelect = {
                    if (it == 2 && tab != 2) vm.choosePeriod(ReportPeriod.MONTH)
                    if (it != tab) settingsPage = SettingsPage.MAIN
                    tab = it; reviewInbox = false; returnToAccounts = false
                }, onAdd = { adding = true })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 1200.dp).fillMaxSize()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    if (!(tab == 3 && settingsPage == SettingsPage.SOURCES)) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f) Text(
                            "AUTOLEDGER",
                            Modifier.weight(1f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        ) else Spacer(Modifier.weight(1f))
                        if (!(tab == 3 && settingsPage == SettingsPage.SOURCES)) TextButton(
                            onClick = { tab = 3; reviewInbox = false; settingsPage = SettingsPage.SOURCES; returnToAccounts = false },
                            modifier = Modifier.testTag("manage-money-sources").semantics { contentDescription = tr(R.string.source_toolbar) },
                        ) {
                            LedgerIcon(LedgerSymbol.WALLET); Spacer(Modifier.width(6.dp)); Text(tr(if (compactToolbar) R.string.ux_sources_short else R.string.source_toolbar))
                        }
                        if (tab == 1 && !reviewInbox) IconButton(
                            onClick = { vm.setAmountsHidden(!hidden) },
                            modifier = Modifier.testTag("history-amount-visibility").semantics { contentDescription = tr(if (hidden) R.string.amounts_show else R.string.amounts_hide) },
                        ) { LedgerIcon(if (hidden) LedgerSymbol.EYE_OFF else LedgerSymbol.EYE) }
                        IconButton(
                            onClick = { if (tab != 1) returnToAccounts = false; tab = 1; settingsPage = SettingsPage.MAIN; reviewInbox = true; capture.showDismissed(false) },
                            modifier = Modifier.semantics {
                                contentDescription = tr(R.string.visual_review_action)
                                stateDescription = tr(R.string.ui_can_kiem_tra, reviewCount)
                            },
                        ) {
                            BadgedBox(badge = { if (reviewCount > 0) Badge(Modifier.testTag("review-count-badge")) { Text(if (reviewCount > 99) "99+" else reviewCount.toString()) } }) {
                                LedgerIcon(LedgerSymbol.BELL)
                            }
                        }
                    }
                    Text(
                        tr(when {
                            reviewInbox -> R.string.visual_review_action
                            tab == 0 -> R.string.visual_dashboard_title
                            tab == 1 -> R.string.ui_lich_su_giao_dich
                            tab == 2 -> R.string.planning_title
                            settingsPage == SettingsPage.CATALOG -> R.string.ui_danh_muc_quy_tac
                            settingsPage == SettingsPage.ACCOUNTS -> R.string.accounts_title
                            settingsPage == SettingsPage.HEALTH -> R.string.health_title
                            settingsPage == SettingsPage.SOURCES -> R.string.source_manager_title
                            else -> R.string.ui_cai_at
                        }),
                        modifier = Modifier.fillMaxWidth().testTag("screen-title"),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (canCancel) TextButton(onClick = vm::cancel) { Text(tr(R.string.ui_dung_tac_vu)) }
                }
                (message?.takeUnless { it == savedMessage } ?: captureMessage?.takeUnless { it == tr(R.string.ui_a_cap_nhat) })?.let { text ->
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(text), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.dismissMessage(); capture.dismissMessage() }) { Text(tr(R.string.ui_ong)) }
                    }
                }
                when (tab) {
                    0 -> Dashboard(vm, capture, access, openAccess, onHealth = { settingsPage = SettingsPage.HEALTH; tab = 3 }, onSourcePicker = { requestSourcePicker = true; tab = 3; settingsPage = SettingsPage.SOURCES; capture.dismissSourceSetup() }, onChartHistory = { bucket, type -> vm.showChartHistory(bucket, type); tab = 1; reviewInbox = false }, onAdd = { adding = true }, onMonthHistory = { vm.showRecentHistory(); tab = 1 }, onReview = { tab = 1; reviewInbox = true; capture.showDismissed(false) })
                    1 -> if (reviewInbox) NotificationReviewScreen(capture, showTitle = false, hasAccess = hasAccess, openAccess = openAccess, onHealth = { reviewInbox = false; tab = 3; settingsPage = SettingsPage.HEALTH }) { reviewInbox = false }
                    else HistoryScreen(vm, capture, onAdd = { adding = true }, onReview = { reviewInbox = true; capture.showDismissed(false) }, showPrivacyControl = false)
                    2 -> PlanningScreen(vm)
                    else -> SettingsScreen(
                        vm, capture, hasAccess, openAccess, page = settingsPage, onPageChange = { settingsPage = it },
                        onBackup = { backupExport.launch("AutoLedger-${java.time.LocalDate.now()}.albk") },
                        onRestore = { backupImport.launch(arrayOf("application/octet-stream", "application/*")) },
                        requestSourcePicker = requestSourcePicker, onSourcePickerShown = { requestSourcePicker = false },
                        onAccountHistory = { tab = 1; reviewInbox = false; returnToAccounts = true },
                        onReview = { tab = 1; reviewInbox = true; returnToAccounts = false; settingsPage = SettingsPage.MAIN; capture.showDismissed(false) },
                    ) {
                        exportAll = true; export.launch("AutoLedger-all.csv")
                    }
                }
            }
        }
    }
    if (adding) ManualEntryDialog(vm) { adding = false }
    backupUri?.let { destination ->
        BackupPasswordDialog(false, onDismiss = { backupUri = null }) { password ->
            backupUri = null
            vm.createBackup({ context.contentResolver.openOutputStream(destination.toUri()) }, password)
        }
    }
    restoreUri?.let { uri ->
        BackupPasswordDialog(true, onDismiss = { restoreUri = null }) { password ->
            restoreUri = null; vm.restoreBackup({ context.contentResolver.openInputStream(uri.toUri()) }, password)
        }
    }
    val detail by vm.detail.collectAsStateWithLifecycle()
    detail?.let { TransactionEditor(it, vm) }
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
        ManualNotificationDialog(
            selected, categories, zone, reviewBusy, error, capture::closeReview,
            onSave = { capture.confirmNotification(selected.raw.id, it) },
            onDismiss = { capture.dismissNotification(selected.raw.id, it) },
            onOpenRelated = { capture.closeReview(); vm.open(it) },
            onAcceptRelated = { capture.acknowledgeReview(selected.raw.id) },
            recentIds = recent.filter { it.type == "EXPENSE" && it.status == "ACTIVE" }.mapNotNull { it.category?.takeIf(String::isNotBlank) }.distinct(),
            initialDraft = capture.reviewDraft,
            onDraftChange = capture::saveReviewDraft,
            isOrderSource = orderSource,
            onLearn = if (!orderSource && learningSources.any { it.packageName == selected.raw.packageName }) ({ entry -> learningEntry = entry }) else null,
        )
        learningEntry?.let { entry ->
            com.hipeteam.autoledger.ui.transactions.ExtendedSourceDialog(
                capture,
                learningSources.firstOrNull { it.packageName == selected.raw.packageName },
                emptyList(),
                initialPackage = selected.raw.packageName,
                initialSample = selected.raw.rawText,
                initialAmount = entry.amount,
                initialType = entry.type,
                onConfirmLearn = { source -> capture.confirmAndLearn(selected.raw.id, entry, source) },
            ) { learningEntry = null }
        }
    }
}
