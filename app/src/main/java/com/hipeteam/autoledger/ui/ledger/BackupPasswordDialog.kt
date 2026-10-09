package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

@Composable
internal fun BackupPasswordDialog(restore: Boolean,onDismiss: () -> Unit,onConfirm: (CharArray) -> Unit) {
    // Password drafts intentionally do not enter saved-state or persistent preferences.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    LedgerTaskDialog(onDismissRequest = onDismiss,title = { Text(tr(if(restore) R.string.backup_restore else R.string.backup_create)) },text = {
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(if(restore) R.string.backup_restore_warning else R.string.backup_help))
            OutlinedTextField(password,{ password = it.take(256) },label = { Text(tr(R.string.backup_password)) },singleLine = true,
                visualTransformation = PasswordVisualTransformation(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),modifier = Modifier.fillMaxWidth())
            if(!restore) OutlinedTextField(confirmation,{ confirmation = it.take(256) },label = { Text(tr(R.string.backup_confirm_password)) },singleLine = true,
                visualTransformation = PasswordVisualTransformation(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),modifier = Modifier.fillMaxWidth())
            Text(tr(R.string.backup_password_help),style = MaterialTheme.typography.bodySmall)
            if(restore) LabeledCheckbox(tr(R.string.backup_replace_confirm),accepted) { accepted = it }
        }
    },confirmButton = {
        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),onClick = { val secret = password.toCharArray(); password = ""; confirmation = ""; onConfirm(secret) },
            enabled = password.length>=12 && if(restore) accepted else password==confirmation) { Text(tr(if(restore) R.string.backup_restore else R.string.backup_create)) }
    },dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.ui_huy)) } })
}
