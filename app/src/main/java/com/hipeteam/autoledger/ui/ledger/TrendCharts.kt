package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.rememberTextMeasurer
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.AppText
import com.hipeteam.autoledger.data.repository.ChartPoint
import com.hipeteam.autoledger.data.repository.TimeBucket
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrendChart(points: List<ChartPoint>,zone: String,period: ReportPeriod,line: Boolean,compact: Boolean = false,onToggleView: (() -> Unit)? = null,onHistory: (TimeBucket,String) -> Unit) {
    var selected by rememberSaveable(points.map { it.interval },line) { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    val incomeColor = MaterialTheme.colorScheme.secondary
    val expenseColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val current = points.getOrNull(selected)
    val maximum = points.maxOfOrNull { if(line) it.expense else maxOf(it.income,it.expense) } ?: 0L
    val locale = AppText.locale()
    val shortFormat = remember(period,locale) { DateTimeFormatter.ofPattern(when(period) { ReportPeriod.DAY -> "HH:mm"; ReportPeriod.YEAR -> "MMM"; else -> "dd/MM" },locale) }
    val detailFormat = remember(period,locale) { DateTimeFormatter.ofPattern(if(period == ReportPeriod.DAY) "dd MMM yyyy HH:mm" else "dd MMM yyyy",locale) }
    val textMeasurer = rememberTextMeasurer()
    val axisTextStyle = MaterialTheme.typography.labelSmall
    val reportingZone = remember(zone) { ZoneId.of(zone) }
    fun label(point: ChartPoint) = shortFormat.format(Instant.ofEpochMilli(point.interval.start).atZone(reportingZone))
    Card(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.medium,colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tr(if(line) R.string.trend_line_title else R.string.trend_bar_title),style = MaterialTheme.typography.titleMedium)
                if(onToggleView != null) {
                    TextButton(onClick = onToggleView, modifier = Modifier.testTag("trend-toggle-view")) {
                        Text(tr(R.string.trend_view_calendar))
                    }
                }
            }
            if(!compact) Text(tr(R.string.trend_gross_help),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            if(points.isEmpty() || points.all { it.income == 0L && it.expense == 0L && it.refund == 0L }) {
                EmptyTrendPlot(gridColor)
                Text(tr(if(points.any { it.refund > 0L }) R.string.trend_refunds_only else if(line && points.any { it.income > 0L }) R.string.trend_no_spending else R.string.trend_empty),style = MaterialTheme.typography.bodySmall)
            }
            else {
                if(maximum > 0L) Text("${tr(R.string.trend_scale)}: ${money(maximum)}",style = MaterialTheme.typography.labelMedium)
                else {
                    EmptyTrendPlot(gridColor)
                    Text(tr(if(points.any { it.refund > 0L }) R.string.trend_refunds_only else R.string.trend_no_spending),style = MaterialTheme.typography.bodySmall)
                }
                if(maximum > 0L) BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val labelWidth = points.maxOf { point ->
                        textMeasurer.measure(label(point),style = axisTextStyle,softWrap = false).size.width
                    }
                    val labelDp = with(density) { labelWidth.toDp() }
                    val stepWidth = if(compact) 16.dp * maxOf(1f,density.fontScale)
                        else maxOf(64.dp * maxOf(1f,density.fontScale),labelDp + 8.dp)
                    val plotWidth = maxOf(maxWidth,stepWidth * points.size)
                    val viewportPx = with(density) { maxWidth.roundToPx() }
                    val scroll = rememberScrollState()
                    LaunchedEffect(selected,plotWidth,maxWidth,dragging) {
                        if(selected >= 0 && !dragging) {
                            val offset = plotWidth/points.size * (selected+.5f) - maxWidth/2
                            scroll.animateScrollTo(with(density) { offset.roundToPx() }.coerceAtLeast(0))
                        }
                    }
                    Column(Modifier.horizontalScroll(scroll)) {
                        Canvas(Modifier.width(plotWidth).height(180.dp).testTag("trend-data-plot").semantics { contentDescription = tr(if(line) R.string.trend_line_title else R.string.trend_bar_title) }
                            .pointerInput(points) { detectTapGestures { offset -> selected = (offset.x/size.width*points.size).toInt().coerceIn(0,points.lastIndex) } }
                            .pointerInput(points) { detectDragGesturesAfterLongPress(onDragStart = { dragging = true },
                                onDragEnd = { dragging = false },onDragCancel = { dragging = false }) { change,_ ->
                                change.consume()
                                selected = (change.position.x/size.width*points.size).toInt().coerceIn(0,points.lastIndex)
                            } }) {
                            val top = 12.dp.toPx(); val bottom = size.height - 10.dp.toPx()
                            val height = bottom-top
                            val step = size.width/points.size
                            fun y(amount: Long) = bottom - (if(maximum > 0) amount.toDouble()/maximum else 0.0).toFloat()*height
                            if(selected >= 0) drawRoundRect(gridColor.copy(alpha = .18f),
                                Offset(step*selected,top),androidx.compose.ui.geometry.Size(step,height),CornerRadius(6.dp.toPx()))
                            repeat(4) { grid -> val at = top+height*grid/3; drawLine(gridColor.copy(alpha = .45f),Offset(0f,at),Offset(size.width,at),1.dp.toPx()) }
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
                                fun bar(color: androidx.compose.ui.graphics.Color,x: Float,amount: Long) {
                                    val barHeight = bottom-y(amount)
                                    if(barHeight > 0f) drawRoundRect(color.copy(alpha = alpha),Offset(x,y(amount)),
                                        androidx.compose.ui.geometry.Size(width,barHeight),CornerRadius(minOf(5.dp.toPx(),width/2,barHeight/2)))
                                }
                                bar(incomeColor,step*(index+.18f),point.income)
                                bar(expenseColor,step*(index+.54f),point.expense)

                            }
                        }
                        if(compact) {
                            fun tickX(index: Int) = (plotWidth/points.size*(index+.5f)-labelDp/2)
                                .coerceIn(0.dp,(plotWidth-labelDp).coerceAtLeast(0.dp))
                            val tickIndices = mutableListOf(0)
                            var rightEdge = tickX(0)+labelDp
                            val lastLeft = tickX(points.lastIndex)
                            for(index in 1 until points.lastIndex) {
                                val left = tickX(index)
                                if(left >= rightEdge+8.dp && left+labelDp+8.dp <= lastLeft) {
                                    tickIndices.add(index)
                                    rightEdge = left+labelDp
                                }
                            }
                            if(points.size > 1 && lastLeft >= rightEdge+8.dp) tickIndices.add(points.lastIndex)
                            Box(Modifier.width(plotWidth)) {
                                tickIndices.forEach { index ->
                                    val x = tickX(index)
                                    val leftPx = with(density) { x.roundToPx() }
                                    val fullyVisible by remember(scroll,leftPx,labelWidth,viewportPx) {
                                        derivedStateOf { leftPx >= scroll.value && leftPx+labelWidth <= scroll.value+viewportPx }
                                    }
                                    if(fullyVisible) {
                                        Text(label(points[index]),Modifier.offset(x = x).width(labelDp).testTag("trend-axis-$index"),style = axisTextStyle,
                                            maxLines = 1,softWrap = false,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    }
                                }
                            }
                        } else Row(Modifier.width(plotWidth)) { points.forEach { point ->
                            Text(label(point),Modifier.weight(1f),style = axisTextStyle,maxLines = 1,softWrap = false,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        } }
                    }
                }
                if(!line) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("● ${tr(R.string.ui_thu_nhap)}",color = incomeColor,style = MaterialTheme.typography.labelMedium)
                    Text("● ${tr(R.string.ui_chi_tieu)}",color = expenseColor,style = MaterialTheme.typography.labelMedium)
                }
                if(!compact) Text(tr(R.string.trend_interaction_help),style = MaterialTheme.typography.bodySmall)
                // Buttons provide the same point selection without relying on canvas/color or precise taps.
                if(compact) Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selected = if(selected < 0) 0 else (selected-1).coerceAtLeast(0) },enabled = selected != 0,
                        modifier = Modifier.semantics { contentDescription = tr(R.string.trend_previous_point) }) { LedgerIcon(LedgerSymbol.LEFT) }
                    Text(current?.let(::label) ?: tr(R.string.chart_select_column),Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { selected = (selected+1).coerceAtMost(points.lastIndex) },enabled = selected < points.lastIndex,
                        modifier = Modifier.semantics { contentDescription = tr(R.string.trend_next_point) }) { LedgerIcon(LedgerSymbol.RIGHT) }
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { selected = if(selected < 0) 0 else (selected-1).coerceAtLeast(0) },enabled = selected != 0) { Text(tr(R.string.trend_previous_point)) }
                    OutlinedButton(onClick = { selected = (selected+1).coerceAtMost(points.lastIndex) },enabled = selected < points.lastIndex) { Text(tr(R.string.trend_next_point)) }
                }
                current?.let { point ->
                    val start = detailFormat.format(Instant.ofEpochMilli(point.interval.start).atZone(reportingZone))
                    val end = detailFormat.format(Instant.ofEpochMilli(point.interval.end-1).atZone(reportingZone))
                    Text(if(start == end) start else "$start – $end",style = MaterialTheme.typography.titleSmall)
                    if(!line) Text("${tr(R.string.ui_thu_nhap)}: ${money(point.income)}")
                    Text("${tr(R.string.ui_chi_tieu)}: ${money(point.expense)}")
                    if(!compact || point.refund > 0L) Text("${tr(R.string.ui_hoan_tien)}: ${money(point.refund)}",style = MaterialTheme.typography.bodySmall)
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

@Composable
private fun EmptyTrendPlot(gridColor: androidx.compose.ui.graphics.Color) {
                Canvas(Modifier.fillMaxWidth().height(150.dp).testTag("trend-empty-plot").clearAndSetSemantics {}) {
                    val left = 12.dp.toPx()
                    val bottom = size.height - 12.dp.toPx()
                    val top = 12.dp.toPx()
                    repeat(4) { index ->
                        val y = top + (bottom - top) * index / 3
                        drawLine(gridColor.copy(alpha = .45f),Offset(left,y),Offset(size.width,y),1.dp.toPx())
                    }
                    drawLine(gridColor,Offset(left,top),Offset(left,bottom),1.dp.toPx())
                }
}
