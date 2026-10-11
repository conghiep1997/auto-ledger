package com.hipeteam.autoledger.source

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.Locale

data class InstalledSourceApp(val packageName: String,val label: String)

/** A conservative review-only suggestion, never a claim that an app is authentic. */
private val customerOrderPackages = setOf(
    "com.grabtaxi.passenger", "xyz.be.customer", "com.shopee.vn", "com.deliverynow", "com.gsm.customer"
)
private val orderBrand = Regex("\\b(?:grab|grabfood|grabcar|shopee|shopee\\s*food|xanh\\s*sm|green\\s*sm)\\b")
private val partnerBrand = Regex("\\b(?:driver|merchant|partner|seller|tai xe|doi tac|nguoi ban)\\b")

internal fun suggestedSourcePurpose(app: InstalledSourceApp): SourcePurpose {
    if (app.packageName in customerOrderPackages) return SourcePurpose.ORDERS
    val text = sourceSearchText("${app.label} ${app.packageName}")
    // Short names such as Be require a known customer package; wallets and partner apps
    // must not be mistaken for customer spending sources by their shared brand.
    if (suggestedSourceKind(app) != null || partnerBrand.containsMatchIn(text)) return SourcePurpose.FINANCIAL
    return if (orderBrand.containsMatchIn(sourceSearchText(app.label))) SourcePurpose.ORDERS else SourcePurpose.FINANCIAL
}

internal fun sourceSearchText(value: String): String = java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"),"").replace('đ','d').replace('Đ','D').lowercase(Locale.ROOT)

/** Discovery hints only. The user's selection, never a name match, enables capture. */
internal fun suggestedSourceKind(app: InstalledSourceApp): com.hipeteam.autoledger.transaction.model.AccountType? {
    val text = sourceSearchText("${app.label} ${app.packageName}")
    val compact = text.replace(Regex("[^a-z0-9]"),"")
    val wallets = listOf("momo","zalopay","vnpay","shopeepay","viettelmoney","viettelpay","googlewallet","googlepay","samsungpay")
    if (wallets.any { compact.contains(it) } || Regex("\\b(wallet|vi dien tu)\\b").containsMatchIn(text))
        return com.hipeteam.autoledger.transaction.model.AccountType.WALLET
    val banks = listOf("vietcombank","vietinbank","agribank","techcombank","mbbank","vpbank","sacombank",
        "tpbank","myvib","hdbank","eximbank","seabank","lpbank","pvcombank","abbank",
        "bacabank","namabank","kienlongbank","vietbank","baovietbank","acbone","acbmobile","tnex","timo")
    return com.hipeteam.autoledger.transaction.model.AccountType.BANK_ACCOUNT.takeIf {
        banks.any { compact.contains(it) } || Regex("\\b(bank|banking|ngan hang|acb|shb|ncb|scb|vib|ocb|bidv|msb)\\b").containsMatchIn(text)
    }
}

internal fun sourceAppMatchesSearch(app: InstalledSourceApp,query: String): Boolean {
    val text = sourceSearchText("${app.label} ${app.packageName}")
    return sourceSearchText(query).trim().split(Regex("\\s+")).all { text.contains(it) }
}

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
