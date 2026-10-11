package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

@Composable
internal fun SourceAccessCard(access: Boolean,connected: Boolean,openAccess: () -> Unit,onHealth: () -> Unit) {
    var showHelp by rememberSaveable(access) { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.ux_notification_access),style = MaterialTheme.typography.titleMedium)
            Text(tr(if(!access) R.string.ux_access_needed else if(connected) R.string.ux_access_ready else R.string.ux_access_reconnecting),style = MaterialTheme.typography.bodyMedium)
            if(!access) Button(onClick = openAccess,modifier = Modifier.fillMaxWidth()) { Text(tr(R.string.ux_allow_access)) }
            else TextButton(onClick = onHealth) { Text(tr(R.string.health_title)) }
            if(!access) TextButton(onClick = { showHelp = !showHelp }) {
                Text(tr(if(showHelp) R.string.ux_hide_help else R.string.ux_setup_help))
            }
            if(!access && showHelp) {
                Text(tr(R.string.ui_android_cap_quyen_truy_cap_thong_bao),style = MaterialTheme.typography.bodySmall)
                DeviceCompatibilityHelp(access)
            }
        }
    }
}
