@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.data.repository.HistoryFilter
import com.hipeteam.autoledger.data.repository.LedgerRepository
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import com.hipeteam.autoledger.transaction.model.TypeTotal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal data class RestoredLedgerSelection(
    val month: YearMonth,
    val range: ReportRange,
    val filter: HistoryFilter,
)

internal fun buildMonthlyReportFlow(
    ledger: LedgerRepository,
    range: Flow<ReportRange>,
    zone: Flow<String>,
    retry: Flow<Int>,
): Flow<MonthlyReport> = combine(range, zone, retry) { r, z, _ ->
    val zoneId = ZoneId.of(z)
    val currentBounds = r.bounds(zoneId)
    val prevBounds = r.shift(-1).bounds(zoneId)
    Triple(currentBounds, prevBounds, r)
}.flatMapLatest { (currentBounds, prevBounds, _) ->
    val (start, end) = currentBounds
    val (prevStart, prevEnd) = prevBounds
    combine(
        ledger.monthlyBreakdown(start, end),
        ledger.monthlyBreakdown(prevStart, prevEnd),
    ) { groups, prevGroups ->
        val types = groups.groupBy { it.type }.map { (type, rows) ->
            TypeTotal(type, rows.fold(0L) { sum, row -> Math.addExact(sum, row.total) })
        }
        val prevTypes = prevGroups.groupBy { it.type }.map { (type, rows) ->
            TypeTotal(type, rows.fold(0L) { sum, row -> Math.addExact(sum, row.total) })
        }
        val computed = AccountingTotals.fromTotals(types)
        val prevComputed = AccountingTotals.fromTotals(prevTypes)
        computed.net
        MonthlyReport(
            totals = computed,
            categories = groups.filter { it.type in listOf("EXPENSE", "REFUND") }.sortedByDescending { it.total },
            previousTotals = prevComputed,
        )
    }.onStart { emit(MonthlyReport(null)) }.catch { emit(MonthlyReport(null, error = true)) }
}

internal suspend fun restoreSavedLedgerSelection(
    settings: SettingsRepository,
    ledger: LedgerRepository,
    nowMillis: Long = System.currentTimeMillis(),
): RestoredLedgerSelection {
    val saved = settings.ledgerSelection.first()
    val currentZone = try { ZoneId.of(settings.reportingZone.first()) } catch (_: Exception) { ZoneId.of("Asia/Ho_Chi_Minh") }
    val currentMonth = YearMonth.now(currentZone)
    val today = LocalDate.now(currentZone)
    val isRecentRecreation = saved.savedAt > 0L && (nowMillis - saved.savedAt in 0..120_000L)
    val targetMonth = if (isRecentRecreation) {
        saved.month?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: currentMonth
    } else currentMonth
    val targetRange = if (saved.period == "CUSTOM" && saved.anchor != null && saved.customEnd != null) {
        ReportRange(ReportPeriod.CUSTOM, LocalDate.parse(saved.anchor), LocalDate.parse(saved.customEnd))
    } else {
        val period = runCatching { ReportPeriod.valueOf(saved.period) }.getOrDefault(ReportPeriod.MONTH)
        val anchorDate = if (isRecentRecreation && saved.anchor != null) {
            runCatching { LocalDate.parse(saved.anchor) }.getOrDefault(today)
        } else today
        ReportRange(period, date = anchorDate, endDate = anchorDate)
    }
    val selectedAccount = saved.filter.account
    val appAccount = if (!settings.separateCards.first()) ledger.appAccountKey(selectedAccount) else selectedAccount
    return RestoredLedgerSelection(targetMonth, targetRange, saved.filter.copy(account = appAccount))
}
