package com.hipeteam.autoledger.ui.ledger



import com.hipeteam.autoledger.R

import com.hipeteam.autoledger.i18n.tr

import com.hipeteam.autoledger.i18n.categoryLabel



import androidx.core.net.toUri

import androidx.activity.compose.rememberLauncherForActivityResult

import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background

import androidx.compose.foundation.horizontalScroll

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

internal fun LedgerScreen(vm: LedgerViewModel, capture: IngestionViewModel, hasAccess: () -> Boolean, openAccess: () -> Unit, openQuickRecord: Boolean = false, onQuickRecordHandled: () -> Unit = {}) {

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

        if(message == savedMessage) {

            snackbar.showSnackbar(savedMessage,duration = SnackbarDuration.Short)

            vm.dismissMessage()

        }

    }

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

    val tabs = listOf(tr(R.string.ui_tong_quan), tr(R.string.ux_navigation_history), tr(R.string.navigation_planning), tr(R.string.ui_cai_at))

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

                        modifier = Modifier.testTag("history-amount-visibility").semantics { contentDescription = tr(if(hidden) R.string.amounts_show else R.string.amounts_hide) }) { LedgerIcon(if(hidden) LedgerSymbol.EYE_OFF else LedgerSymbol.EYE) }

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

            (message?.takeUnless { it == savedMessage } ?: captureMessage?.takeUnless { it == tr(R.string.ui_a_cap_nhat) })?.let { text ->

                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp),

                    verticalAlignment = Alignment.CenterVertically) {

                    Text(com.hipeteam.autoledger.i18n.AppText.localizeMessage(text),Modifier.weight(1f),style = MaterialTheme.typography.bodySmall)

                    TextButton(onClick = { vm.dismissMessage(); capture.dismissMessage() }) { Text(tr(R.string.ui_ong)) }

                }

            }

            when(tab) {

                0 -> Dashboard(vm,capture,access,openAccess,onHealth = { settingsPage = SettingsPage.HEALTH; tab = 3 },onSourcePicker = { requestSourcePicker = true; tab = 3; settingsPage = SettingsPage.SOURCES; capture.dismissSourceSetup() },onChartHistory = { bucket,type -> vm.showChartHistory(bucket,type); tab = 1; reviewInbox = false },onAdd = { adding = true },onMonthHistory = { vm.showRecentHistory(); tab = 1 },onReview = { tab = 1; reviewInbox = true; capture.showDismissed(false) })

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

internal fun TransactionRow(t: TransactionSummary,categories: List<CategoryEntity>,zone: String,extended: List<com.hipeteam.autoledger.source.ExtendedSource>,onClick: () -> Unit) {

    val context = androidx.compose.ui.platform.LocalContext.current

    val separateCards by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.separateCards.collectAsStateWithLifecycle(initialValue = false)

    val hidden by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.amountsHidden.collectAsStateWithLifecycle(initialValue = true)

    val datePattern = tr(R.string.history_date_pattern)

    val formatter = remember(zone,datePattern) { DateTimeFormatter.ofPattern(datePattern,com.hipeteam.autoledger.i18n.AppText.locale()).withZone(ZoneId.of(zone)) }

    val category = categories.find { it.id == t.category }?.let(::categoryLabel) ?: tr(R.string.ui_chua_phan_loai)

    val incoming = t.type in listOf("INCOME","REFUND")

    val amount = if(hidden) "••••••" else (if(incoming) "+" else if(t.type == "EXPENSE") "−" else "") + money(t.amount)

    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()

    val density = androidx.compose.ui.platform.LocalDensity.current

    val headingStyle = MaterialTheme.typography.titleMedium

    val amountColor = if(incoming) MaterialTheme.colorScheme.secondary else if(t.type == "EXPENSE") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface

    val displaySource = extended.firstOrNull { t.source == "GENERIC" && it.packageName == com.hipeteam.autoledger.source.ExtendedAccountIdentity.packageName(t.accountIdentifier) }?.let { source ->

        if(separateCards) com.hipeteam.autoledger.source.ExtendedAccountIdentity.cardSuffix(t.accountIdentifier)?.let { "${source.label} • **** $it" } ?: source.label else source.label

    }

        ?: if(t.source == "UNKNOWN") tr(R.string.manual_source) else sourceLabel(t.source)

    Card(onClick = onClick,modifier = Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {

        Row(Modifier.padding(16.dp),horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.Top) {

            CategoryAvatar(t.category,incoming = incoming)

            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(5.dp)) {

                BoxWithConstraints(Modifier.fillMaxWidth()) {

                    val requiredWidth = textMeasurer.measure(category,headingStyle,softWrap = false).size.width +

                        textMeasurer.measure(amount,headingStyle,softWrap = false).size.width + with(density) { 12.dp.roundToPx() }

                    if(requiredWidth <= with(density) { maxWidth.roundToPx() }) {

                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {

                            Text(category,Modifier.weight(1f),style = headingStyle)

                            Text(amount,style = headingStyle,color = amountColor,softWrap = false)

                        }

                    } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {

                        Text(category,style = headingStyle)

                        Text(amount,style = headingStyle,color = amountColor)

                    }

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



@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class,androidx.compose.foundation.ExperimentalFoundationApi::class)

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

    var amountsExpanded by rememberSaveable { mutableStateOf(false) }

    var from by rememberSaveable { mutableStateOf("") }

    var to by rememberSaveable { mutableStateOf("") }

    var minAmountText by rememberSaveable { mutableStateOf("") }

    var maxAmountText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(filter.minAmount, filter.maxAmount) {

        minAmountText = if(filter.minAmount > 0) filter.minAmount.toString() else ""

        maxAmountText = if(filter.maxAmount > 0) filter.maxAmount.toString() else ""

    }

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

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp),verticalAlignment = Alignment.CenterVertically) {

                FilledTonalButton(onClick = onReview) { Text(tr(R.string.ui_can_kiem_tra, reviewCount),style = MaterialTheme.typography.labelMedium,maxLines = 1) }

                FilterChip(selected = filter.category == "__UNCATEGORIZED__",onClick = {

                    vm.setFilter(filter.copy(category = if(filter.category == "__UNCATEGORIZED__") "" else "__UNCATEGORIZED__",page = 0))

                },label = { Text(tr(R.string.ui_chua_phan_loai)) })

                if(filter.category.isNotBlank() && filter.category != "__UNCATEGORIZED__") {
                    val catName = categories.find { it.id == filter.category }?.let(::categoryLabel) ?: filter.category
                    FilterChip(selected = true,onClick = { vm.setFilter(filter.copy(category = "",page = 0)) },
                        label = { Text(catName) },trailingIcon = { LedgerIcon(LedgerSymbol.CLOSE, Modifier.size(14.dp)) })
                }
                if(filter.account.isNotBlank()) {
                    val accName = accounts.values.firstOrNull { it.key == filter.account }?.let { accountLabel(it,extendedSources,sources) } ?: filter.account
                    FilterChip(selected = true,onClick = { vm.setFilter(filter.copy(account = "",page = 0)) },
                        label = { Text(accName) },trailingIcon = { LedgerIcon(LedgerSymbol.CLOSE, Modifier.size(14.dp)) })
                }

                if(filter.start != Long.MIN_VALUE || filter.end != Long.MAX_VALUE) {

                    val df = DateTimeFormatter.ofPattern("dd/MM", com.hipeteam.autoledger.i18n.AppText.locale())

                    val tz = ZoneId.of(zone)

                    val sStr = if(filter.start == Long.MIN_VALUE) "..." else Instant.ofEpochMilli(filter.start).atZone(tz).format(df)

                    val eStr = if(filter.end == Long.MAX_VALUE) "..." else Instant.ofEpochMilli(filter.end-1).atZone(tz).format(df)

                    FilterChip(selected = true,onClick = { from = ""; to = ""; vm.dates("","") },

                        label = { Text("$sStr – $eStr") },trailingIcon = { LedgerIcon(LedgerSymbol.CLOSE, Modifier.size(14.dp)) })

                }

                if(filter.minAmount > 0 || filter.maxAmount > 0) {

                    val aLabel = when {

                        filter.minAmount > 0 && filter.maxAmount > 0 -> "${money(filter.minAmount)} – ${money(filter.maxAmount)}"

                        filter.minAmount > 0 -> "≥ ${money(filter.minAmount)}"

                        else -> "≤ ${money(filter.maxAmount)}"

                    }

                    FilterChip(selected = true,onClick = { minAmountText = ""; maxAmountText = ""; vm.amounts(0, 0) },

                        label = { Text(aLabel) },trailingIcon = { LedgerIcon(LedgerSymbol.CLOSE, Modifier.size(14.dp)) })

                }

            }

            if(filter.start != Long.MIN_VALUE && filter.end != Long.MAX_VALUE) {

                val formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",com.hipeteam.autoledger.i18n.AppText.locale())

                Text("${Instant.ofEpochMilli(filter.start).atZone(ZoneId.of(zone)).format(formatter)} \u2013 ${Instant.ofEpochMilli(filter.end-1).atZone(ZoneId.of(zone)).format(formatter)}",style = MaterialTheme.typography.bodySmall)

            }

            val activeFilters = listOf(filter.type.isNotBlank(),filter.source.isNotBlank(),filter.category.isNotBlank(),

                filter.status.isNotBlank(),filter.account.isNotBlank(),filter.start != Long.MIN_VALUE || filter.end != Long.MAX_VALUE,

                filter.minAmount > 0 || filter.maxAmount > 0).count { it }

            TextButton(onClick = { filtersExpanded = !filtersExpanded }) {

                LedgerIcon(LedgerSymbol.FILTER,Modifier.size(18.dp))

                Spacer(Modifier.width(6.dp))

                Text(tr(R.string.history_show_filters,activeFilters))

            }

            if(filter.copy(page = 0) != HistoryFilter()) TextButton(onClick = { vm.setFilter(HistoryFilter()); from = ""; to = ""; minAmountText = ""; maxAmountText = "" }) { Text(tr(R.string.clear_filters)) }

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

            stickyHeader(key = "day-$day") {
                val totalDayExpense = transactions.filter { it.type == "EXPENSE" && it.status == "ACTIVE" }.sumOf { it.amount }
                val totalDayIncome = transactions.filter { it.type in listOf("INCOME","REFUND") && it.status == "ACTIVE" }.sumOf { it.amount }
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(day.format(dayFormatter),style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!hidden && (totalDayExpense > 0 || totalDayIncome > 0)) {
                        val parts = listOfNotNull(
                            if (totalDayExpense > 0) tr(R.string.ui_chi_tieu) + ": −" + money(totalDayExpense) else null,
                            if (totalDayIncome > 0) tr(R.string.ui_thu_nhap) + ": +" + money(totalDayIncome) else null
                        )
                        val daySpendText = parts.joinToString(" · ")
                        val textColor = when {
                            totalDayExpense > 0 && totalDayIncome > 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            totalDayExpense > 0 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        Text(daySpendText, style = MaterialTheme.typography.labelMedium, color = textColor)

                    }
                }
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

                    OutlinedButton(onClick = {

                        val today = LocalDate.now(ZoneId.of(zone))

                        val lastMonth = today.minusMonths(1)

                        from = lastMonth.withDayOfMonth(1).toString()

                        to = lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()).toString()

                        vm.dates(from,to)

                    }) { Text(tr(R.string.period_last_month)) }

                }

                DateChoice(tr(R.string.date_from),from) { from = it }

                DateChoice(tr(R.string.date_to),to) { to = it }

                val validRange = from.isBlank() || to.isBlank() || from <= to

                if(!validRange) Text(tr(R.string.date_range_error),color = MaterialTheme.colorScheme.error)

                Row { TextButton(onClick = { vm.dates(from,to) },enabled = validRange) { Text(tr(R.string.ui_ap_dung)) }; TextButton(onClick = { from = ""; to = ""; vm.dates("","") }) { Text(tr(R.string.ui_xoa_khoang_ngay)) } }

            }

            TextButton(onClick = { amountsExpanded = !amountsExpanded }) { Text(tr(R.string.filter_amount_title)) }

            if(amountsExpanded) {

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {

                    listOf(

                        tr(R.string.filter_amount_all) to (0L to 0L),

                        tr(R.string.filter_amount_under_100k) to (0L to 100000L),

                        tr(R.string.filter_amount_100k_500k) to (100000L to 500000L),

                        tr(R.string.filter_amount_500k_2m) to (500000L to 2000000L),

                        tr(R.string.filter_amount_over_2m) to (2000000L to 0L)

                    ).forEach { (aLabel,aRange) ->

                        val selected = filter.minAmount == aRange.first && filter.maxAmount == aRange.second

                        FilterChip(selected = selected,onClick = {

                            minAmountText = if(aRange.first > 0) aRange.first.toString() else ""

                            maxAmountText = if(aRange.second > 0) aRange.second.toString() else ""

                            vm.amounts(aRange.first,aRange.second)

                        },label = { Text(aLabel) })

                    }

                }

                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {

                    OutlinedTextField(value = minAmountText,onValueChange = { minAmountText = it.filter(Char::isDigit) },

                        label = { Text(tr(R.string.filter_amount_min)) },modifier = Modifier.weight(1f),singleLine = true,

                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))

                    OutlinedTextField(value = maxAmountText,onValueChange = { maxAmountText = it.filter(Char::isDigit) },

                        label = { Text(tr(R.string.filter_amount_max)) },modifier = Modifier.weight(1f),singleLine = true,

                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))

                }

                Row {

                    TextButton(onClick = {

                        val min = minAmountText.toLongOrNull() ?: 0L

                        val max = maxAmountText.toLongOrNull() ?: 0L

                        vm.amounts(min,max)

                    }) { Text(tr(R.string.ui_ap_dung)) }

                    TextButton(onClick = { minAmountText = ""; maxAmountText = ""; vm.amounts(0, 0) }) { Text(tr(R.string.clear_filters)) }

                }

            }

            Button(onClick = { filtersExpanded = false },modifier = Modifier.fillMaxWidth()) {

                val count = listOf(filter.type.isNotBlank(),filter.source.isNotBlank(),filter.category.isNotBlank(),filter.status.isNotBlank(),filter.account.isNotBlank(),filter.start != Long.MIN_VALUE || filter.end != Long.MAX_VALUE,filter.minAmount > 0 || filter.maxAmount > 0).count { it }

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

