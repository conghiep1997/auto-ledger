package com.hipeteam.autoledger.ui.transactions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ClipDescription
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.ledger.LedgerTaskDialog
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@Composable
internal fun DebugDiagnosticsPanel() {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val events by CaptureDiagnostics.events.collectAsStateWithLifecycle()
    val ignored by CaptureDiagnostics.ignoredNotifications.collectAsStateWithLifecycle()
    OutlinedButton(onClick = { open = true }) { Text(tr(R.string.debug_diagnostics_title)) }
    if(open) LedgerTaskDialog(onDismissRequest = { open = false },scrollContent = false,
        title = { Text(tr(R.string.debug_diagnostics_title)) },text = {
            Column(Modifier.fillMaxSize(),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(R.string.debug_diagnostics_help),style = MaterialTheme.typography.bodySmall)
                Text(tr(R.string.debug_diagnostics_ignored,ignored),style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if(events.isEmpty()) item { Text(tr(R.string.debug_diagnostics_empty)) }
                    items(events.asReversed()) { event -> SelectionContainer { Text(event,style = MaterialTheme.typography.bodySmall) } }
                }
            }
        },confirmButton = {
            Button(onClick = {
                val clip = ClipData.newPlainText("AutoLedger debug diagnostics",CaptureDiagnostics.report())
                clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true) }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            },enabled = events.isNotEmpty() || ignored > 0) { Text(tr(R.string.debug_diagnostics_copy)) }
        },dismissButton = { TextButton(onClick = CaptureDiagnostics::clear,enabled = events.isNotEmpty() || ignored > 0) { Text(tr(R.string.debug_diagnostics_clear)) } })
}
