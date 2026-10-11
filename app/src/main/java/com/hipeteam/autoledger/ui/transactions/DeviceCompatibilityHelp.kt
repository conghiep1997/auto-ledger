package com.hipeteam.autoledger.ui.transactions

import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

@Composable
internal fun DeviceCompatibilityHelp(hasAccess: Boolean) {
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    if (!hasAccess) {
        Text(tr(R.string.compat_notification_scope))
        Text(tr(R.string.compat_restricted_settings))
        Text(tr(R.string.compat_play_protect))
        TextButton(onClick = {
            try { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri())); unavailable = false }
            catch (_: Exception) { unavailable = true }
        }) { Text(tr(R.string.compat_app_info)) }
    }
    if (unavailable) Text(tr(R.string.compat_settings_unavailable))
    Text(tr(R.string.compat_profile_scope))
    Text(tr(R.string.compat_background_help))
}
