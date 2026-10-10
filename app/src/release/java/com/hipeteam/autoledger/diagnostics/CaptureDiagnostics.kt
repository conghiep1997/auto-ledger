package com.hipeteam.autoledger.diagnostics

import com.hipeteam.autoledger.source.TransactionSource

/** Release captures no diagnostic event log. */
internal object CaptureDiagnostics {
    @Suppress("UNUSED_PARAMETER")
    fun record(event: DiagnosticEvent, packageName: String? = null,
        source: TransactionSource? = null, status: String? = null, reason: String? = null,
        parserVersion: Int? = null, error: Throwable? = null) = Unit
}
