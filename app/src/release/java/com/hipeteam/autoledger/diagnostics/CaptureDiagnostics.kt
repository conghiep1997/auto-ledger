package com.hipeteam.autoledger.diagnostics

import com.hipeteam.autoledger.source.TransactionSource

/** Release keeps an in-memory metadata-only ring buffer without logcat output. */
internal object CaptureDiagnostics {
    private val delegate = SafeDiagnosticBuffer(maxEvents = 200)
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
