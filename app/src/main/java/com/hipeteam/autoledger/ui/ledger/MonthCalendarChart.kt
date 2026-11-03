package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.data.repository.ChartPoint
import com.hipeteam.autoledger.data.repository.TimeBucket
import com.hipeteam.autoledger.i18n.AppText
import com.hipeteam.autoledger.i18n.tr
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun compactMoney(amount: Long): String = when {
    amount >= 1_000_000_000L -> "${amount / 1_000_000_000}B"
    amount >= 1_000_000L -> {
        val m = amount / 1_000_000.0
        if (m < 10) String.format(Locale.US, "%.1fM", m).replace(".0M", "M") else "${m.toInt()}M"
    }
    amount >= 1_000L -> "${amount / 1_000}k"
    amount > 0L -> "$amount"
    else -> ""
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthCalendarChart(
    points: List<ChartPoint>,
    date: LocalDate,
    zone: String,
    compact: Boolean = false,
    onHistory: (TimeBucket, String) -> Unit,
    onToggleView: (() -> Unit)? = null
) {
    val reportingZone = remember(zone) { ZoneId.of(zone) }
    val yearMonth = remember(date) { YearMonth.from(date) }
    val today = remember(reportingZone) { LocalDate.now(reportingZone) }
    val daysInMonth = yearMonth.lengthOfMonth()
    val firstDayOfMonth = yearMonth.atDay(1)
    val leadingBlanks = firstDayOfMonth.dayOfWeek.value - 1 // Monday = 1 -> 0 blanks

    val pointByDay = remember(points, reportingZone) {
        points.associateBy {
            Instant.ofEpochMilli(it.interval.start).atZone(reportingZone).dayOfMonth
        }
    }

    fun bucketForDay(day: Int): TimeBucket {
        val point = pointByDay[day]
        if (point != null) return point.interval
        val start = yearMonth.atDay(day).atStartOfDay(reportingZone).toInstant().toEpochMilli()
        val end = yearMonth.atDay(day).plusDays(1).atStartOfDay(reportingZone).toInstant().toEpochMilli()
        return TimeBucket(start, end)
    }

    val defaultDay = if (yearMonth == YearMonth.from(today)) today.dayOfMonth else 1
    var selectedDay by rememberSaveable(date) { mutableIntStateOf(defaultDay) }

    val incomeColor = MaterialTheme.colorScheme.secondary
    val expenseColor = MaterialTheme.colorScheme.tertiary

    Card(
        modifier = Modifier.fillMaxWidth().testTag("month-calendar-chart"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header Row
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr(R.string.trend_calendar_title),
                    style = MaterialTheme.typography.titleMedium
                )
                if (onToggleView != null) {
                    TextButton(onClick = onToggleView, modifier = Modifier.testTag("trend-toggle-view")) {
                        Text(tr(R.string.trend_view_bar))
                    }
                }
            }

            // Legend
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("● ${tr(R.string.ui_thu_nhap)}", color = incomeColor, style = MaterialTheme.typography.labelSmall)
                Text("● ${tr(R.string.ui_chi_tieu)}", color = expenseColor, style = MaterialTheme.typography.labelSmall)
            }

            // Day of Week Headers (Mon - Sun)
            val dayHeaders = listOf(
                R.string.cal_mon, R.string.cal_tue, R.string.cal_wed,
                R.string.cal_thu, R.string.cal_fri, R.string.cal_sat, R.string.cal_sun
            )
            Row(Modifier.fillMaxWidth()) {
                dayHeaders.forEachIndexed { index, headerRes ->
                    val isWeekend = index >= 5
                    Text(
                        text = tr(headerRes),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isWeekend) expenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Calendar Grid
            val totalCells = leadingBlanks + daysInMonth
            val rows = (0 until totalCells).chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { rowCells ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        rowCells.forEach { cellIndex ->
                            val day = cellIndex - leadingBlanks + 1
                            if (day in 1..daysInMonth) {
                                val point = pointByDay[day]
                                val isToday = yearMonth == YearMonth.from(today) && day == today.dayOfMonth
                                val isSelected = day == selectedDay
                                DayCell(
                                    day = day,
                                    point = point,
                                    isToday = isToday,
                                    isSelected = isSelected,
                                    incomeColor = incomeColor,
                                    expenseColor = expenseColor,
                                    modifier = Modifier.weight(1f),
                                    onClick = { selectedDay = day }
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        repeat(7 - rowCells.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // Selected Day Details
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            val selectedPoint = pointByDay[selectedDay]
            val selectedBucket = bucketForDay(selectedDay)
            val selectedLocalDate = yearMonth.atDay(selectedDay)
            val locale = AppText.locale()
            val selectedDateFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", locale) }
            val formattedDate = selectedLocalDate.format(selectedDateFormatter)

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formattedDate, style = MaterialTheme.typography.titleSmall)
                    if (yearMonth == YearMonth.from(today) && selectedDay == today.dayOfMonth) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                tr(R.string.period_today),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                val inc = selectedPoint?.income ?: 0L
                val exp = selectedPoint?.expense ?: 0L
                val ref = selectedPoint?.refund ?: 0L

                if (inc == 0L && exp == 0L && ref == 0L) {
                    Text(
                        tr(R.string.trend_no_tx_day),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { onHistory(selectedBucket, "") }) {
                        Text(tr(R.string.trend_open_history))
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (inc > 0L) {
                            Column {
                                Text(tr(R.string.ui_thu_nhap), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("+${money(inc)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = incomeColor)
                            }
                        }
                        if (exp > 0L) {
                            Column {
                                Text(tr(R.string.ui_chi_tieu), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("-${money(exp)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = expenseColor)
                            }
                        }
                        if (ref > 0L) {
                            Column {
                                Text(tr(R.string.ui_hoan_tien), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(money(ref), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (exp > 0L) {
                            TextButton(onClick = { onHistory(selectedBucket, "EXPENSE") }) {
                                Text(tr(R.string.trend_open_expense))
                            }
                        }
                        if (inc > 0L) {
                            TextButton(onClick = { onHistory(selectedBucket, "INCOME") }) {
                                Text(tr(R.string.trend_open_income))
                            }
                        }
                        if (ref > 0L) {
                            TextButton(onClick = { onHistory(selectedBucket, "REFUND") }) {
                                Text(tr(R.string.trend_open_refund))
                            }
                        }
                        TextButton(onClick = { onHistory(selectedBucket, "") }) {
                            Text(tr(R.string.trend_open_history))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: Int,
    point: ChartPoint?,
    isToday: Boolean,
    isSelected: Boolean,
    incomeColor: androidx.compose.ui.graphics.Color,
    expenseColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val inc = point?.income ?: 0L
    val exp = point?.expense ?: 0L
    val shape = RoundedCornerShape(8.dp)

    val backgroundModifier = when {
        isSelected -> Modifier.background(MaterialTheme.colorScheme.primaryContainer, shape)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
        isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
        (inc > 0L || exp > 0L) -> Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape)
        else -> Modifier
    }

    val parts = listOfNotNull(
        if (exp > 0L) "${tr(R.string.ui_chi_tieu)}: ${money(exp)}" else null,
        if (inc > 0L) "${tr(R.string.ui_thu_nhap)}: ${money(inc)}" else null
    )
    val detailsText = if (parts.isEmpty()) tr(R.string.trend_no_tx_day) else parts.joinToString("; ")
    val cellDesc = tr(R.string.cal_day_cell_desc, day, detailsText)

    Column(
        modifier = modifier
            .padding(1.dp)
            .heightIn(min = 46.dp)
            .then(backgroundModifier)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = cellDesc }
            .testTag("calendar-day-$day")
            .padding(vertical = 3.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$day",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else if (isToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (exp > 0L) {
                Text(
                    text = "-${compactMoney(exp)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = expenseColor,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
            if (inc > 0L) {
                Text(
                    text = "+${compactMoney(inc)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = incomeColor,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
            if (exp == 0L && inc == 0L) {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
