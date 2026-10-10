package com.hipeteam.autoledger.source

internal enum class SourceHealth { READY, NOT_VISIBLE, CONFLICT, REJECTED }

/** Package visibility is limited to this profile; absence does not prove uninstallation. */
internal fun sourceHealth(packageName: String, selections: Map<TransactionSource, String>,
    extended: List<ExtendedSource>, visiblePackages: Set<String>): SourceHealth {
    val bindings = selections.filterValues { it.isNotBlank() && it == packageName }
    if (bindings.size > 1) return SourceHealth.CONFLICT
    if (SourceDetector.detect(packageName, selections, extended) == null) return SourceHealth.REJECTED
    return if (packageName in visiblePackages) SourceHealth.READY else SourceHealth.NOT_VISIBLE
}
