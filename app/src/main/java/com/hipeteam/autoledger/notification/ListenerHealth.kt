package com.hipeteam.autoledger.notification

import android.content.Context
import androidx.core.content.edit

/** Only lifecycle timestamps are retained, never notification contents or financial values. */
internal object ListenerHealth {
    const val PREFERENCES = "listener_health"
    const val CONNECTED = "connected_at"
    const val INTERRUPTED = "interrupted_at"
    const val SENSITIVE_REDACTED = "sensitive_redacted_at"
    fun record(context: Context, key: String) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit {
            putLong(key, System.currentTimeMillis())
        }
    }
}
