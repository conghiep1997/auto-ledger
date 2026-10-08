package com.hipeteam.autoledger.source

/** Package ownership is explicitly configured by the user; content never establishes trust. */
object SourceDetector {
    fun detect(packageName: String, selectedPackages: Map<TransactionSource, String>,extended: List<ExtendedSource> = emptyList()): TransactionSource? =
        selectedPackages.entries.singleOrNull {
            it.key != TransactionSource.UNKNOWN && it.key != TransactionSource.GENERIC &&
                (it.key != TransactionSource.MOMO || MoMoSource.accepts(packageName)) && it.value.isNotBlank() && it.value == packageName
        }?.key ?: TransactionSource.GENERIC.takeIf { extended.any { it.enabled && it.packageName == packageName } }
}
