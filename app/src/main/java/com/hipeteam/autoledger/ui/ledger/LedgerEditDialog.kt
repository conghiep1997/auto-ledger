package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

/** A successful operation closes the dialog; failures retain its saveable draft and allow retry. */
@Composable
internal fun LedgerEditDialog(
    vm: LedgerViewModel,
    dialog: LedgerDialog,
    onClose: () -> Unit,
    onSave: () -> Unit,
    saveLabel: String,
    canSave: Boolean = true,
    title: @Composable () -> Unit,
    text: @Composable (enabled: Boolean) -> Unit,
) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canCancel by vm.canCancel.collectAsStateWithLifecycle()
    val result by vm.dialogSave.collectAsStateWithLifecycle()
    val close = {
        if (!vm.busy.value) { vm.dismissDialog(dialog); onClose() }
    }
    LaunchedEffect(dialog) { vm.prepareDialog(dialog) }
    LaunchedEffect(result) {
        if (result.dialog == dialog && result.status == DialogSaveStatus.SAVED) close()
    }
    LedgerAlertDialog(onDismissRequest = close,title = title,text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            text(!busy)
            if (result.dialog == dialog && result.status == DialogSaveStatus.ERROR) {
                Text(tr(R.string.dialog_save_error),color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall)
            }
            if (result.dialog == dialog && result.status == DialogSaveStatus.CANCELLED) {
                Text(tr(R.string.ui_a_dung_du_lieu_a_luu_uoc),style = MaterialTheme.typography.bodySmall)
            }
            if (result.dialog == dialog && result.status == DialogSaveStatus.SAVING) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    },confirmButton = {
        TextButton(onClick = onSave,enabled = !busy && canSave) { Text(saveLabel) }
    },dismissButton = {
        if(busy && canCancel) TextButton(onClick = vm::cancel) { Text(tr(R.string.ui_dung_tac_vu)) }
        else TextButton(onClick = close,enabled = !busy) { Text(tr(R.string.ui_huy)) }
    })
}

@Composable
internal fun CatalogReadError(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(R.string.catalog_read_error),color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onRetry) { Text(tr(R.string.retry_action)) }
    }
}
