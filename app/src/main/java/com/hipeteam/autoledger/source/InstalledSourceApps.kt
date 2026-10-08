package com.hipeteam.autoledger.source

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.Locale

data class InstalledSourceApp(val packageName: String,val label: String)

private val tpBankBrand = Regex("(^|[^a-z0-9])tp\\s*bank([^a-z0-9]|$)")
private val vibBrand = Regex("(^|[^a-z0-9])(myvib|vib)([^a-z0-9]|$)")

/** Suggestions only: the user must confirm the mapping before capture is enabled. */
internal fun matchesSourceApp(source: TransactionSource,app: InstalledSourceApp): Boolean {
    val name = "${app.label} ${app.packageName}".lowercase(Locale.ROOT)
    return when(source) {
        TransactionSource.MOMO -> app.packageName == MoMoSource.PACKAGE_NAME
        TransactionSource.TPBANK -> tpBankBrand.containsMatchIn(name)
        TransactionSource.VIB -> vibBrand.containsMatchIn(name)
        TransactionSource.UNKNOWN,TransactionSource.GENERIC -> false
    }
}

internal fun installedSourceApps(context: Context): List<InstalledSourceApp> {
    val manager = context.packageManager
    return manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),PackageManager.ResolveInfoFlags.of(0))
        .map { InstalledSourceApp(it.activityInfo.packageName,it.loadLabel(manager).toString()) }
        .distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }
}
