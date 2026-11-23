package com.hipeteam.autoledger.diagnostics

import android.util.Log
import com.hipeteam.autoledger.source.TransactionSource

/** Metadata only. Never pass notification text, financial values or exception messages. */
internal object CaptureDiagnostics {
    private val delegate = SafeDiagnosticBuffer(maxEvents = 200) { line ->
        runCatching { Log.d("AutoLedgerCapture", line) }
    }
    val events = delegate.events
    val ignoredNotifications = delegate.ignoredNotifications

    fun record(
        event: DiagnosticEvent,
        packageName: String? = null,
        source: TransactionSource? = null,
        status: String? = null,
        reason: String? = null,
        parserVersion: Int? = null,
        error: Throwable? = null,
    ) = delegate.record(event, packageName, source, status, reason, parserVersion, error)

    fun clear() = delegate.clear()
    fun report(): String = delegate.report()
}
