package com.hipeteam.autoledger.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

private val Context.ledgerSettings by preferencesDataStore("source_settings")
class SettingsRepository(private val context: Context) {
    private val remindersKey = booleanPreferencesKey("planning_reminders")
    val remindersEnabled = context.ledgerSettings.data.map { it[remindersKey] ?: false }.distinctUntilChanged()
    suspend fun setRemindersEnabled(value: Boolean) { context.ledgerSettings.edit { it[remindersKey] = value } }
    internal val captureSources = context.ledgerSettings.data.map { prefs ->
        com.hipeteam.autoledger.notification.CaptureSources(
            TransactionSource.entries.filter { it != TransactionSource.UNKNOWN && it != TransactionSource.GENERIC }
                .associateWith { prefs[key(it)].orEmpty() },
            com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey]))
    }.distinctUntilChanged()
    private val separateCardsKey = booleanPreferencesKey("separate_cards")
    val separateCards = context.ledgerSettings.data.map { it[separateCardsKey] ?: false }.distinctUntilChanged()
    suspend fun setSeparateCards(value: Boolean) { context.ledgerSettings.edit { it[separateCardsKey] = value } }
    private val setupSeenKey = booleanPreferencesKey("source_setup_seen")
    val sourceSetupDismissed = context.ledgerSettings.data.map { it[setupSeenKey] ?: false }.distinctUntilChanged()
    val sourceSetupPrompt = context.ledgerSettings.data.map { prefs ->
        prefs[setupSeenKey] != true && TransactionSource.entries.none { !prefs[key(it)].isNullOrBlank() } &&
            com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey]).isEmpty()
    }.distinctUntilChanged()
    suspend fun dismissSourceSetup() { setSourceSetupDismissed(true) }
    suspend fun setSourceSetupDismissed(value: Boolean) { context.ledgerSettings.edit { it[setupSeenKey] = value } }
    suspend fun addSourceApps(apps: List<com.hipeteam.autoledger.source.InstalledSourceApp>) {
        require(apps.isNotEmpty() && apps.size <= 50 && apps.map { it.packageName }.distinct().size == apps.size)
        context.ledgerSettings.edit { prefs ->
            val extended = com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey]).toMutableList()
            for (app in apps) {
                val existing = extended.indexOfFirst { it.packageName == app.packageName }
                if (existing >= 0) { extended[existing] = extended[existing].copy(enabled = true); continue }
                if (TransactionSource.entries.any { prefs[key(it)] == app.packageName }) continue
                val suggested = listOf(TransactionSource.TPBANK,TransactionSource.VIB,TransactionSource.MOMO)
                    .firstOrNull { com.hipeteam.autoledger.source.matchesSourceApp(it,app) }
                val source = com.hipeteam.autoledger.source.ExtendedSource(app.packageName,app.label.ifBlank { app.packageName }.take(80),
                    com.hipeteam.autoledger.source.suggestedSourceKind(app) ?: com.hipeteam.autoledger.transaction.model.AccountType.BANK_ACCOUNT,
                    purpose = com.hipeteam.autoledger.source.suggestedSourcePurpose(app))
                source.validate()
                if (source.purpose == com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL && suggested != null && prefs[key(suggested)].isNullOrBlank()) prefs[key(suggested)] = app.packageName
                else extended.add(source)
            }
            prefs[extendedKey] = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(extended)
            prefs[setupSeenKey] = true
        }
    }
    private val extendedKey = stringPreferencesKey("extended_sources")
    val extendedSources = context.ledgerSettings.data.map {
        com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(it[extendedKey])
    }.distinctUntilChanged()
    suspend fun saveExtendedSource(source: com.hipeteam.autoledger.source.ExtendedSource) {
        source.validate()
        context.ledgerSettings.edit { prefs ->
            val previous = com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey])
            prefs[extendedKey] = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(previous.filterNot { it.packageName == source.packageName } + source)
        }
    }
    suspend fun removeExtendedSource(packageName: String) {
        context.ledgerSettings.edit { prefs ->
            prefs[extendedKey] = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(
                com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey]).filterNot { it.packageName == packageName })
        }
    }
    suspend fun restoreExtendedSources(value: String) {
        val sources = com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(value)
        context.ledgerSettings.edit { it[extendedKey] = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(sources) }
    }
    private val zoneKey = stringPreferencesKey("reporting_zone")
    private val retentionKey = intPreferencesKey("raw_retention_days")
    private val selectionKey = stringPreferencesKey("ledger_selection")
    private val hiddenKey = booleanPreferencesKey("amounts_hidden")
    val amountsHidden = context.ledgerSettings.data.map { it[hiddenKey] ?: true }.distinctUntilChanged()
    suspend fun setAmountsHidden(value: Boolean) { context.ledgerSettings.edit { it[hiddenKey] = value } }
    val ledgerSelection = context.ledgerSettings.data.map { LedgerSelection.decode(it[selectionKey]) }.distinctUntilChanged()
    suspend fun saveLedgerSelection(value: LedgerSelection) { context.ledgerSettings.edit { it[selectionKey] = value.encode() } }
    suspend fun disableSources() { context.ledgerSettings.edit { prefs ->
        TransactionSource.entries.forEach { prefs.remove(key(it)) }
        val extended = com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(prefs[extendedKey])
        prefs[extendedKey] = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(extended.map { it.copy(enabled = false) })
    } }
    suspend fun restoreSources(sources: Map<TransactionSource,String>) {
        context.ledgerSettings.edit { prefs ->
            TransactionSource.entries.forEach { prefs.remove(key(it)) }
            sources.forEach { (source,value) -> prefs[key(source)] = value }
        }
    }
    val reportingZone = context.ledgerSettings.data.map { it[zoneKey] ?: "Asia/Ho_Chi_Minh" }.distinctUntilChanged()
    val retentionDays = context.ledgerSettings.data.map { it[retentionKey] ?: 0 }.distinctUntilChanged()
    suspend fun setZone(value: String) {
        java.time.ZoneId.of(value)
        context.ledgerSettings.edit { it[zoneKey] = value }
    }
    suspend fun setRetention(days: Int) {
        require(days in listOf(0,30,90))
        context.ledgerSettings.edit { it[retentionKey] = days }
    }
    suspend fun reset() { context.ledgerSettings.edit { it.clear() } }
    private fun key(source: TransactionSource) = stringPreferencesKey("package_${source.name}")
    val sources = context.ledgerSettings.data.map { prefs -> TransactionSource.entries.filter { it != TransactionSource.UNKNOWN && it != TransactionSource.GENERIC }
        .associateWith { prefs[key(it)].orEmpty() } }.distinctUntilChanged()
    suspend fun setPackage(source: TransactionSource, value: String) {
        val name = value.trim()
        require(source != TransactionSource.UNKNOWN && source != TransactionSource.GENERIC && name.length <= 255)
        require(source != TransactionSource.MOMO || name.isEmpty() || com.hipeteam.autoledger.source.MoMoSource.accepts(name))
        require(name.isEmpty() || Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(name))
        context.ledgerSettings.edit { prefs ->
            require(TransactionSource.entries.none { it != source && name.isNotEmpty() && prefs[key(it)] == name })
            prefs[key(source)] = name
        }
    }
}
