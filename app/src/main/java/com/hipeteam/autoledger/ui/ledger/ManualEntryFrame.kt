package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

@Composable
internal fun ManualEntryFrame(vm: LedgerViewModel,onClose: () -> Unit,onSave: () -> Unit,saveLabel: String,canSave: Boolean,
    title: @Composable () -> Unit,text: @Composable (Boolean) -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val result by vm.dialogSave.collectAsStateWithLifecycle()
    val close = { if(!vm.busy.value) { vm.dismissDialog(LedgerDialog.MANUAL_ENTRY); onClose() } }
    LaunchedEffect(Unit) { vm.prepareDialog(LedgerDialog.MANUAL_ENTRY) }
    LaunchedEffect(result) { if(result.dialog == LedgerDialog.MANUAL_ENTRY && result.status == DialogSaveStatus.SAVED) close() }
    Dialog(onDismissRequest = close,properties = DialogProperties(usePlatformDefaultWidth = false,decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val light = MaterialTheme.colorScheme.background.luminance() > .5f
        DisposableEffect(window,light) {
            window?.let { androidx.core.view.WindowInsetsControllerCompat(it,it.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            } }
            onDispose { }
        }
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding(),horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 12.dp,vertical = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close,enabled = !busy,modifier = Modifier.semantics { contentDescription = tr(R.string.ui_huy) }) { LedgerIcon(LedgerSymbol.CLOSE) }
                    Box(Modifier.weight(1f).padding(start = 8.dp)) { androidx.compose.runtime.CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.headlineSmall) { title() } }
                }
                Column(Modifier.weight(1f).widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    text(!busy)
                    if(result.dialog == LedgerDialog.MANUAL_ENTRY && result.status == DialogSaveStatus.ERROR) Text(tr(R.string.dialog_save_error),color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp,vertical = 14.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Button(onClick = onSave,enabled = !busy && canSave,modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),shape = MaterialTheme.shapes.medium) {
                            LedgerIcon(LedgerSymbol.CHECK,Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(saveLabel)
                        }
                    }
                }
            }
        }
    }
}

