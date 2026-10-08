package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.AppText
import com.hipeteam.autoledger.data.repository.ChartPoint
import com.hipeteam.autoledger.data.repository.TimeBucket
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendChart(points: List<ChartPoint>,zone: String,period: ReportPeriod,line: Boolean,onHistory: (TimeBucket,String) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val incomeColor = MaterialTheme.colorScheme.secondary
    val expenseColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val current = points.getOrNull(selected)
    val maximum = points.maxOfOrNull { if(line) it.expense else maxOf(it.income,it.expense) } ?: 0L
    val locale = AppText.locale()
    val shortFormat = remember(period,locale) { DateTimeFormatter.ofPattern(when(period) { ReportPeriod.DAY -> "HH:mm"; ReportPeriod.YEAR -> "MMM"; else -> "dd/MM" },locale) }
    val detailFormat = remember(period,locale) { DateTimeFormatter.ofPattern(if(period == ReportPeriod.DAY) "dd MMM yyyy HH:mm" else "dd MMM yyyy",locale) }
    val reportingZone = remember(zone) { ZoneId.of(zone) }
    fun label(point: ChartPoint) = shortFormat.format(Instant.ofEpochMilli(point.interval.start).atZone(reportingZone))
    Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr(if(line) R.string.trend_line_title else R.string.trend_bar_title),style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.trend_gross_help),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            if(points.isEmpty()) Text(tr(R.string.trend_empty))
            else if(points.all { it.income == 0L && it.expense == 0L && it.refund == 0L }) Text(tr(R.string.trend_empty))
            else {
                Text("${tr(R.string.trend_scale)}: ${money(maximum)}",style = MaterialTheme.typography.labelMedium)
                if(maximum == 0L) Text(tr(if(line) R.string.trend_no_spending else R.string.trend_refunds_only),style = MaterialTheme.typography.bodySmall)
                if(maximum > 0L) BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val plotWidth = maxOf(maxWidth,64.dp * maxOf(1f,density.fontScale) * points.size)
                    val scroll = rememberScrollState()
                    LaunchedEffect(selected,plotWidth,maxWidth) {
                        if(selected >= 0) {
                            val offset = plotWidth/points.size * (selected+.5f) - maxWidth/2
                            scroll.animateScrollTo(with(density) { offset.roundToPx() }.coerceAtLeast(0))
                        }
                    }
                    Column(Modifier.horizontalScroll(scroll)) {
                        Canvas(Modifier.width(plotWidth).height(180.dp).clearAndSetSemantics {}
                            .pointerInput(points) { detectTapGestures { offset -> selected = (offset.x/size.width*points.size).toInt().coerceIn(0,points.lastIndex) } }) {
                            val top = 12.dp.toPx(); val bottom = size.height - 10.dp.toPx()
                            val height = bottom-top
                            val step = size.width/points.size
                            fun y(amount: Long) = bottom - (if(maximum > 0) amount.toDouble()/maximum else 0.0).toFloat()*height
                            repeat(5) { grid -> val at = top+height*grid/4; drawLine(gridColor,Offset(0f,at),Offset(size.width,at),1.dp.toPx()) }
                            if(line) {
                                val path = Path()
                                points.forEachIndexed { index,point ->
                                    val x = step*(index+.5f)
                                    if(index == 0) path.moveTo(x,y(point.expense)) else path.lineTo(x,y(point.expense))
                                }
                                drawPath(path,expenseColor,style = Stroke(2.dp.toPx()))
                                points.forEachIndexed { index,point -> drawCircle(expenseColor,if(selected == index) 6.dp.toPx() else 3.dp.toPx(),Offset(step*(index+.5f),y(point.expense))) }
                            } else points.forEachIndexed { index,point ->
                                val width = step*.28f
                                val alpha = if(selected < 0 || selected == index) 1f else .35f
                                drawRect(incomeColor.copy(alpha = alpha),Offset(step*(index+.18f),y(point.income)),androidx.compose.ui.geometry.Size(width,bottom-y(point.income)))
                                drawRect(expenseColor.copy(alpha = alpha),Offset(step*(index+.54f),y(point.expense)),androidx.compose.ui.geometry.Size(width,bottom-y(point.expense)))
                            }
                        }
                        Row(Modifier.width(plotWidth)) { points.forEach { point ->
                            Text(label(point),Modifier.weight(1f),style = MaterialTheme.typography.labelSmall,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        } }
                    }
                }
                if(!line) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("● ${tr(R.string.ui_thu_nhap)}",color = incomeColor,style = MaterialTheme.typography.labelMedium)
                    Text("● ${tr(R.string.ui_chi_tieu)}",color = expenseColor,style = MaterialTheme.typography.labelMedium)
                }
                Text(tr(R.string.trend_interaction_help),style = MaterialTheme.typography.bodySmall)
                // Buttons provide the same point selection without relying on canvas/color or precise taps.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { selected = if(selected < 0) 0 else (selected-1).coerceAtLeast(0) },enabled = selected != 0) { Text(tr(R.string.trend_previous_point)) }
                    OutlinedButton(onClick = { selected = (selected+1).coerceAtMost(points.lastIndex) },enabled = selected < points.lastIndex) { Text(tr(R.string.trend_next_point)) }
                }
                current?.let { point ->
                    val start = detailFormat.format(Instant.ofEpochMilli(point.interval.start).atZone(reportingZone))
                    val end = detailFormat.format(Instant.ofEpochMilli(point.interval.end-1).atZone(reportingZone))
                    Text(if(start == end) start else "$start – $end",style = MaterialTheme.typography.titleSmall)
                    if(!line) Text("${tr(R.string.ui_thu_nhap)}: ${money(point.income)}")
                    Text("${tr(R.string.ui_chi_tieu)}: ${money(point.expense)}")
                    Text("${tr(R.string.ui_hoan_tien)}: ${money(point.refund)}",style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if(!line) TextButton(onClick = { onHistory(point.interval,"INCOME") }) { Text(tr(R.string.trend_open_income)) }
                        TextButton(onClick = { onHistory(point.interval,"EXPENSE") }) { Text(tr(if(line) R.string.trend_open_history else R.string.trend_open_expense)) }
                        if(!line && point.refund > 0) TextButton(onClick = { onHistory(point.interval,"REFUND") }) { Text(tr(R.string.trend_open_refund)) }
                    }
                }
            }
        }
    }
}
