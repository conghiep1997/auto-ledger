package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.ui.transactions.*
import androidx.activity.compose.BackHandler

internal enum class SettingsPage { MAIN, CATALOG, ACCOUNTS, HEALTH, SOURCES }

@Composable
internal fun SettingsScreen(vm: LedgerViewModel,capture: IngestionViewModel,hasAccess: () -> Boolean,openAccess: () -> Unit,page: SettingsPage,onPageChange: (SettingsPage) -> Unit,onBackup: () -> Unit,onRestore: () -> Unit,
    requestSourcePicker: Boolean = false,onSourcePickerShown: () -> Unit = {},onAccountHistory: (() -> Unit)? = null,onReview: () -> Unit = {},onExport: () -> Unit) {
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    var cleanup by rememberSaveable { mutableStateOf(false) }
    var zoneDialog by rememberSaveable { mutableStateOf(false) }
    val zone by vm.zone.collectAsStateWithLifecycle()
    val retention by vm.retention.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val separateCards by vm.separateCards.collectAsStateWithLifecycle()
    val reminders by vm.remindersEnabled.collectAsStateWithLifecycle()
    val access = rememberNotificationAccess(hasAccess)
    val connected by capture.captureConnected.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val remindersAllowed = rememberNotificationAccess { context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    val reminderPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        vm.setRemindersEnabled(granted)
    }
    val localeManager = context.getSystemService(android.app.LocaleManager::class.java)
    val language = if(localeManager.applicationLocales.isEmpty) "" else localeManager.applicationLocales[0].language
    BackHandler(enabled = page != SettingsPage.MAIN) { onPageChange(SettingsPage.MAIN) }
    if(page == SettingsPage.CATALOG) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { onPageChange(SettingsPage.MAIN) }) { Text(tr(R.string.ui_quay_lai_cai_at)) }
            CatalogScreen(vm)
        }
        return
    }
    if(page == SettingsPage.ACCOUNTS) {
        AccountsScreen(vm,capture,showTitle = false,onOpenHistory = onAccountHistory,hasAccess = hasAccess,openAccess = openAccess,onHealth = { onPageChange(SettingsPage.HEALTH) }) { onPageChange(SettingsPage.MAIN) }
        return
    }
    if(page == SettingsPage.HEALTH) {
        CaptureHealthScreen(capture,hasAccess,openAccess,showTitle = false,onSources = { onPageChange(SettingsPage.SOURCES) },onReview = onReview) { onPageChange(SettingsPage.MAIN) }
        return
    }
    if(page == SettingsPage.SOURCES) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { onPageChange(SettingsPage.MAIN) }) { Text(tr(R.string.ui_quay_lai_cai_at)) }
            IngestionScreen(capture,Modifier.weight(1f),hasAccess,openAccess,requestSourcePicker,onSourcePickerShown,onHealth = { onPageChange(SettingsPage.HEALTH) },separateCards = separateCards,onSeparateCardsChange = vm::setSeparateCards)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().testTag("settings-list").padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {

        item {
            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(R.string.ui_nguon_quyen_notification),style = MaterialTheme.typography.titleMedium)
                Text(tr(if(!access) R.string.ux_access_needed else if(connected) R.string.ux_access_ready else R.string.ux_access_reconnecting),style = MaterialTheme.typography.bodyMedium)
                if(!access) Button(onClick = openAccess) { Text(tr(R.string.ux_allow_access)) }
                Button(onClick = { onPageChange(SettingsPage.SOURCES) }) { Text(tr(R.string.ui_thiet_lap_nguon_xem_mau)) }
                OutlinedButton(onClick = { onPageChange(SettingsPage.HEALTH) }) { Text(tr(R.string.health_title)) }
            } }
        }
        item {
            val activity = context as? com.hipeteam.autoledger.MainActivity
            if (activity != null) SettingsSection {
                Text(tr(R.string.security_title),style = MaterialTheme.typography.titleMedium)
                LabeledCheckbox(tr(R.string.security_lock),activity.lockEnabled) { activity.setAppLock(it) }
                LabeledCheckbox(tr(R.string.security_screen),activity.screenProtected) { activity.setScreenProtection(it) }
                Text(tr(R.string.security_help),style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SettingsSection {
                Text(tr(R.string.navigation_management),style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { onPageChange(SettingsPage.CATALOG) },modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ui_danh_muc)) }
                OutlinedButton(onClick = { onPageChange(SettingsPage.ACCOUNTS) },modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.accounts_title)) }
            }
        }
        item {
            SettingsSection {
                Choice(tr(R.string.language),language,listOf("" to tr(R.string.language_system),"vi" to "Tiếng Việt","en" to "English")) {
                    localeManager.applicationLocales = android.os.LocaleList.forLanguageTags(it)
                }
                Text(tr(R.string.language_help),style = MaterialTheme.typography.bodySmall)
                Text(tr(R.string.notification_language_help),style = MaterialTheme.typography.bodySmall)
                LabeledCheckbox(tr(R.string.trust_reminders),reminders,enabled = !busy) { enabled ->
                    if(!enabled) vm.setRemindersEnabled(false)
                    else if(context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) vm.setRemindersEnabled(true)
                    else reminderPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                Text(tr(R.string.trust_reminders_help),style = MaterialTheme.typography.bodySmall)
                if(reminders && !remindersAllowed) TextButton(onClick = { reminderPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) { Text(tr(R.string.trust_allow_reminders)) }
            }
        }
        item {
            SettingsSection {
            Text(tr(R.string.ui_bao_cao),style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { zoneDialog = true },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ui_mui_gio, zone)) }
            Text(tr(R.string.ui_thoi_gian_uoc_luu_theo_utc_bao),style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SettingsSection {
            Text(tr(R.string.ui_du_lieu_tren_thiet_bi),style = MaterialTheme.typography.titleMedium)
            Choice(tr(R.string.ui_giu_thong_bao_goc),retention.toString(),listOf("0" to tr(R.string.ui_en_khi_tu_xoa),"30" to tr(R.string.ui_30_ngay),"90" to tr(R.string.ui_90_ngay))) { vm.setRetention(it.toInt()) }
            Text(tr(R.string.ui_chon_thoi_han_khong_tu_xoa_nhan),style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { cleanup = true },enabled = !busy && retention > 0,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ui_don_thong_bao_theo_thoi_han)) }
            OutlinedButton(onClick = onExport,enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ui_xuat_tat_ca_giao_dich_ra_csv)) }
            Text(tr(R.string.ui_csv_khong_chua_thong_bao_goc_hoac),style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onBackup,enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.backup_create)) }
            OutlinedButton(onClick = onRestore,enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.backup_restore)) }
            Text(tr(R.string.backup_help),style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedButton(onClick = { deleteAll = true },enabled = !busy,modifier = Modifier.fillMaxWidth(),colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(tr(R.string.ui_xoa_toan_bo_du_lieu)) }
            }
        }
        item {
            SettingsSection {
            Text(tr(R.string.ui_quyen_rieng_tu),style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.ui_khong_server_khong_analytics_khong_quyen_internet))
            Text(tr(R.string.ui_notification_co_the_khong_en_khi_app),style = MaterialTheme.typography.bodySmall)
            Text(tr(R.string.ui_autoledger_1_0_android_13_tro_len),style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if(deleteAll) LedgerEditDialog(vm,LedgerDialog.DELETE_ALL,onClose = { deleteAll = false },onSave = vm::deleteAll,
        saveLabel = tr(R.string.ui_xoa_toan_bo),title = { Text(tr(R.string.ui_xoa_toan_bo_du_lieu_more)) },
        text = { Text(tr(R.string.ui_xoa_giao_dich_thong_bao_goc_lien)) })
    if(cleanup) LedgerEditDialog(vm,LedgerDialog.CLEANUP,onClose = { cleanup = false },onSave = vm::cleanup,
        saveLabel = tr(R.string.ui_don_thong_bao),canSave = retention > 0,title = { Text(tr(R.string.ui_don_thong_bao_cu)) },
        text = { Text(tr(R.string.ui_xoa_thong_bao_goc_cu_hon_ngay, retention)) })
    if(zoneDialog) {
        var value by rememberSaveable { mutableStateOf(zone) }
        LedgerEditDialog(vm,LedgerDialog.ZONE,onClose = { zoneDialog = false },onSave = { vm.setZone(value.trim()) },
            saveLabel = tr(R.string.ui_luu),canSave = value.isNotBlank(),title = { Text(tr(R.string.ui_mui_gio_bao_cao)) },text = { enabled ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val deviceZone = java.time.ZoneId.systemDefault().id
                    val options = remember(zone,deviceZone) {
                        (listOf(zone,deviceZone,"Asia/Ho_Chi_Minh","Asia/Bangkok","UTC") + java.time.ZoneId.getAvailableZoneIds().sorted()).distinct().map { id ->
                            id to "$id (UTC${java.time.ZoneId.of(id).rules.getOffset(java.time.Instant.now())})"
                        }
                    }
                    Text(tr(R.string.zone_select_help))
                    OutlinedButton(onClick = { value = deviceZone },enabled = enabled) { Text(tr(R.string.zone_use_device,deviceZone)) }
                    SearchableChoice(tr(R.string.ui_mui_gio_bao_cao),value,options,enabled) { value = it }
                }
            })
    }
}

@Composable
private fun SettingsSection(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(12.dp),content = content)
    }
}
