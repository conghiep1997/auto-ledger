package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

@Composable
internal fun rememberNotificationAccess(hasAccess: () -> Boolean): Boolean {
    val check by rememberUpdatedState(hasAccess)
    val owner = LocalLifecycleOwner.current
    var access by remember(owner) { mutableStateOf(check()) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) access = check()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return access
}

@Composable
internal fun CaptureAccessReminder(access: Boolean, connected: Boolean, openAccess: () -> Unit, onHealth: () -> Unit,compact: Boolean = false) {
    if (access && connected) return
    var expanded by rememberSaveable(access) { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth().testTag("capture-access-reminder")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if(compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(if(access) R.string.ux_connection_short else R.string.ux_access_short),Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = if(access) onHealth else openAccess,modifier = Modifier.testTag("capture-access-action")) {
                        Text(tr(if(access) R.string.ux_check_short else R.string.ux_allow_short))
                    }
                }
                TextButton(onClick = { expanded = !expanded }) { Text(tr(if(expanded) R.string.ux_hide_help else R.string.ux_setup_help)) }
                if(expanded) Text(tr(if(access) R.string.ux_access_reconnecting else R.string.ux_access_needed),style = MaterialTheme.typography.bodySmall)
            } else {
                Text(tr(R.string.ux_notification_access), style = MaterialTheme.typography.titleMedium)
                Text(tr(if (access) R.string.ux_access_reconnecting else R.string.ux_access_needed), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = if (access) onHealth else openAccess, modifier = Modifier.testTag("capture-access-action")) {
                    Text(tr(if (access) R.string.health_title else R.string.ux_allow_access))
                }
            }
        }
    }
}
