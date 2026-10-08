package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.categoryLabel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.data.db.CategoryEntity
import com.hipeteam.autoledger.data.db.CategoryTotal
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryChart(groups: List<CategoryTotal>, categories: List<CategoryEntity>, totals: AccountingTotals?) {
    var refunds by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val type = if (refunds) "REFUND" else "EXPENSE"
    val rows = groups.filter { it.type == type && it.total > 0L }.sortedByDescending { it.total }
    val denominator = if (refunds) totals?.refunds ?: 0L else totals?.expenses ?: 0L
    val colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
        Color(0xFF447ED1), Color(0xFFB47722), Color(0xFF986BC1), Color(0xFFD36B80), MaterialTheme.colorScheme.secondary)
    val chosen = rows.find { (it.category ?: "__UNCATEGORIZED__") == selected }
    val visibleSlices = rows.take(5) + listOfNotNull(chosen?.takeIf { it !in rows.take(5) })
    val otherTotal = rows.filter { it !in visibleSlices }.fold(0L) { sum,row -> Math.addExact(sum,row.total) }
    val otherColor = MaterialTheme.colorScheme.outline
    val name: (CategoryTotal) -> String = { row -> categories.find { it.id == row.category }?.let(::categoryLabel) ?: tr(R.string.ui_chua_phan_loai) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr(R.string.ui_phan_bo_theo_danh_muc), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !refunds, onClick = { refunds = false; selected = null }, label = { Text(tr(R.string.ui_chi_tieu)) })
                FilterChip(selected = refunds, onClick = { refunds = true; selected = null }, label = { Text(tr(R.string.ui_hoan_tien)) })
            }
            if(rows.isNotEmpty()) Box(Modifier.fillMaxWidth().height(208.dp), contentAlignment = Alignment.Center) {
                val track = MaterialTheme.colorScheme.surfaceContainerHighest
                Canvas(Modifier.size(196.dp).clearAndSetSemantics {}) {
                    val stroke = 18.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    var start = -90f
                    visibleSlices.forEachIndexed { index, row ->
                        val sweep = if (denominator > 0L) (row.total.toDouble() / denominator.toDouble() * 360).toFloat() else 0f
                        val active = chosen == null || chosen == row
                        drawArc(colors[index % colors.size].copy(alpha = if (active) 1f else .25f), start,
                            (sweep - if(rows.size > 1) minOf(2f,sweep / 2f) else 0f).coerceAtLeast(0f), false, Offset(inset, inset), arcSize, style = Stroke(if (chosen == row) stroke + 4.dp.toPx() else stroke))
                        start += sweep
                    }
                    if(otherTotal > 0 && denominator > 0) {
                        val sweep = (otherTotal.toDouble()/denominator.toDouble()*360).toFloat()
                        drawArc(otherColor.copy(alpha = if(chosen == null) 1f else .25f),start,(sweep-minOf(2f,sweep/2f)).coerceAtLeast(0f),false,Offset(inset,inset),arcSize,style = Stroke(stroke))
                    }
                }
                Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(chosen?.let(name) ?: if (refunds) tr(R.string.ui_tong_hoan_tien) else tr(R.string.ui_tong_chi_tieu),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(if (totals == null) "—" else money(chosen?.total ?: denominator),
                        style = MaterialTheme.typography.titleMedium,maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            if (rows.isEmpty()) {
                Text(if (totals == null) tr(R.string.ui_ang_tai_so_lieu) else if (refunds) tr(R.string.ui_chua_co_hoan_tien_trong_thang) else tr(R.string.ui_chua_co_chi_tieu_trong_thang),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(tr(R.string.ui_cham_vao_danh_muc_e_xem_chi), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                rows.forEachIndexed { index, row ->
                    if (!expanded && index >= 6 && chosen != row) return@forEachIndexed
                    val key = row.category ?: "__UNCATEGORIZED__"
                    val percentage = if (denominator > 0L) row.total.toDouble() / denominator.toDouble() * 100 else 0.0
                    Surface(onClick = { selected = if (selected == key) null else key },
                        color = if (chosen == row) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .semantics { this.selected = chosen == row }) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(10.dp).background(if(row in visibleSlices) colors[visibleSlices.indexOf(row) % colors.size] else otherColor, CircleShape))
                            Column(Modifier.weight(1f)) {
                                Text(name(row), style = MaterialTheme.typography.bodyMedium)
                                Text(String.format(com.hipeteam.autoledger.i18n.AppText.locale(), "%.1f%%", percentage), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(money(row.total), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if(otherTotal > 0) Text(tr(R.string.trend_grouped_categories),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rows.size > 6) TextButton(onClick = { expanded = !expanded }) {
                    Text(tr(if(expanded) R.string.chart_show_less else R.string.chart_show_all))
                }
            }
        }
    }
}

@Composable
internal fun NavigationGlyph(index: Int) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp).clearAndSetSemantics {}) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(2.dp.toPx())
        when (index) {
            0 -> {
                listOf(.3f, .65f, .9f).forEachIndexed { i, level ->
                    drawRoundRect(color, Offset(w * (.12f + i * .3f), h * (1f - level)), Size(w * .18f, h * level), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                }
            }
            1 -> {
                drawLine(color, Offset(w * .12f, h * .3f), Offset(w * .88f, h * .3f), stroke.width)
                drawLine(color, Offset(w * .65f, h * .08f), Offset(w * .88f, h * .3f), stroke.width)
                drawLine(color, Offset(w * .88f, h * .3f), Offset(w * .65f, h * .52f), stroke.width)
                drawLine(color, Offset(w * .88f, h * .72f), Offset(w * .12f, h * .72f), stroke.width)
                drawLine(color, Offset(w * .35f, h * .5f), Offset(w * .12f, h * .72f), stroke.width)
                drawLine(color, Offset(w * .12f, h * .72f), Offset(w * .35f, h * .94f), stroke.width)
            }
            2 -> repeat(4) { i -> drawRoundRect(color, Offset(w * (.08f + (i % 2) * .5f), h * (.08f + (i / 2) * .5f)), Size(w * .34f, h * .34f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = stroke) }
            else -> {
                drawCircle(color, w * .34f, style = stroke)
                drawCircle(color, w * .1f, style = stroke)
                repeat(8) { i ->
                    val angle = Math.PI * i / 4
                    drawLine(color, center + Offset((kotlin.math.cos(angle) * w * .34).toFloat(), (kotlin.math.sin(angle) * h * .34).toFloat()),
                        center + Offset((kotlin.math.cos(angle) * w * .46).toFloat(), (kotlin.math.sin(angle) * h * .46).toFloat()), stroke.width)
                }
            }
        }
    }
}
