package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

internal enum class LedgerSymbol { HOME, RECEIPT, GRID, PLANNING, SETTINGS, PLUS, EYE, EYE_OFF, SEARCH, FILTER, LEFT, RIGHT, CLOSE, CHECK, FOOD, BAG, TRANSPORT, HEALTH, WORK, WALLET, BELL, EDIT, DELETE, REFRESH }

/** Original vector strokes; decorative icons inherit the accessible label of their control. */
@Composable
internal fun LedgerIcon(symbol: LedgerSymbol,modifier: Modifier = Modifier,color: Color = LocalContentColor.current) {
    Canvas(modifier.size(24.dp).clearAndSetSemantics {}) {
        withTransform({ scale(size.width/24f,size.height/24f,pivot = Offset.Zero) }) {
            val stroke = Stroke(1.8f,cap = StrokeCap.Round,join = StrokeJoin.Round)
            fun line(a: Float,b: Float,c: Float,d: Float) = drawLine(color,Offset(a,b),Offset(c,d),1.8f,StrokeCap.Round)
            fun box(x: Float,y: Float,w: Float,h: Float) = drawRoundRect(color,Offset(x,y),Size(w,h),androidx.compose.ui.geometry.CornerRadius(2f),style = stroke)
            when(symbol) {
                LedgerSymbol.HOME -> {
                    drawPath(Path().apply { moveTo(3f,10f); lineTo(12f,3f); lineTo(21f,10f) },color,style = stroke)
                    line(5f,9f,5f,21f); line(5f,21f,19f,21f); line(19f,21f,19f,9f); box(9f,13f,6f,8f)
                }
                LedgerSymbol.RECEIPT -> { box(5f,3f,14f,18f); line(8f,8f,16f,8f); line(8f,12f,16f,12f); line(8f,16f,13f,16f) }
                LedgerSymbol.GRID -> { box(3f,3f,7f,7f); box(14f,3f,7f,7f); box(3f,14f,7f,7f); box(14f,14f,7f,7f) }
                LedgerSymbol.PLANNING -> { box(3f,5f,18f,16f); line(7f,3f,7f,7f); line(17f,3f,17f,7f); line(3f,10f,21f,10f); line(7f,15f,10f,18f); line(10f,18f,17f,13f) }
                LedgerSymbol.SETTINGS -> {
                    drawCircle(color,6f,Offset(12f,12f),style = stroke); drawCircle(color,2f,Offset(12f,12f),style = stroke)
                    repeat(8) { i -> val a = Math.PI*i/4; line(12f+(kotlin.math.cos(a)*7).toFloat(),12f+(kotlin.math.sin(a)*7).toFloat(),12f+(kotlin.math.cos(a)*9).toFloat(),12f+(kotlin.math.sin(a)*9).toFloat()) }
                }
                LedgerSymbol.PLUS -> { line(12f,5f,12f,19f); line(5f,12f,19f,12f) }
                LedgerSymbol.EYE, LedgerSymbol.EYE_OFF -> {
                    drawPath(Path().apply { moveTo(2f,12f); quadraticTo(12f,0f,22f,12f); quadraticTo(12f,24f,2f,12f) },color,style = stroke)
                    drawCircle(color,3f,Offset(12f,12f),style = stroke)
                    if(symbol == LedgerSymbol.EYE_OFF) line(3f,3f,21f,21f)
                }
                LedgerSymbol.SEARCH -> { drawCircle(color,6.5f,Offset(10f,10f),style = stroke); line(15f,15f,21f,21f) }
                LedgerSymbol.FILTER -> { line(3f,5f,21f,5f); line(6f,12f,18f,12f); line(10f,19f,14f,19f) }
                LedgerSymbol.LEFT -> { line(15f,5f,8f,12f); line(8f,12f,15f,19f) }
                LedgerSymbol.RIGHT -> { line(9f,5f,16f,12f); line(16f,12f,9f,19f) }
                LedgerSymbol.CLOSE -> { line(6f,6f,18f,18f); line(6f,18f,18f,6f) }
                LedgerSymbol.EDIT -> { drawPath(Path().apply { moveTo(4f,16f); lineTo(16f,4f); lineTo(20f,8f); lineTo(8f,20f); lineTo(4f,20f); close() },color,style = stroke); line(13f,7f,17f,11f) }
                LedgerSymbol.DELETE -> { line(4f,6f,20f,6f); box(9f,3f,6f,3f); box(6f,6f,12f,15f); line(10f,10f,10f,17f); line(14f,10f,14f,17f) }
                LedgerSymbol.REFRESH -> { drawArc(color,40f,285f,false,Offset(4f,4f),Size(16f,16f),style = stroke); line(20f,4f,20f,10f); line(14f,10f,20f,10f) }
                LedgerSymbol.CHECK -> { line(4f,12f,9f,17f); line(9f,17f,20f,6f) }
                LedgerSymbol.FOOD -> { line(6f,3f,6f,21f); line(3f,3f,3f,8f); line(9f,3f,9f,8f); line(3f,8f,9f,8f); line(18f,3f,18f,21f); drawPath(Path().apply { moveTo(18f,3f); quadraticTo(11f,9f,18f,12f) },color,style = stroke) }
                LedgerSymbol.BAG -> { box(4f,8f,16f,13f); drawArc(color,180f,180f,false,Offset(8f,2f),Size(8f,12f),style = stroke) }
                LedgerSymbol.TRANSPORT -> { box(3f,8f,18f,10f); line(5f,8f,7f,3f); line(7f,3f,17f,3f); line(17f,3f,19f,8f); drawCircle(color,2f,Offset(7f,19f),style = stroke); drawCircle(color,2f,Offset(17f,19f),style = stroke) }
                LedgerSymbol.HEALTH -> { box(3f,4f,18f,16f); line(12f,8f,12f,16f); line(8f,12f,16f,12f) }
                LedgerSymbol.WORK -> { box(3f,7f,18f,14f); box(8f,3f,8f,4f); line(3f,12f,21f,12f); line(12f,10f,12f,14f) }
                LedgerSymbol.WALLET -> { box(3f,5f,18f,16f); box(14f,10f,8f,7f); drawCircle(color,1f,Offset(17f,13.5f)) }
                LedgerSymbol.BELL -> { drawPath(Path().apply { moveTo(5f,17f); lineTo(7f,14f); lineTo(7f,9f); cubicTo(7f,2f,17f,2f,17f,9f); lineTo(17f,14f); lineTo(19f,17f); close() },color,style = stroke); line(10f,21f,14f,21f) }
            }
        }
    }
}

internal fun categorySymbol(id: String?) = when(id) {
    "FOOD","GROCERIES" -> LedgerSymbol.FOOD
    "SHOPPING" -> LedgerSymbol.BAG
    "TRANSPORT","TRAVEL" -> LedgerSymbol.TRANSPORT
    "HEALTH" -> LedgerSymbol.HEALTH
    "SALARY","BUSINESS" -> LedgerSymbol.WORK
    "BILLS","EDUCATION" -> LedgerSymbol.RECEIPT
    "HOUSING" -> LedgerSymbol.HOME
    else -> LedgerSymbol.WALLET
}

internal val CategoryPalette = listOf(
    Color(0xFFEF9950), Color(0xFFD974A2), Color(0xFF6496D8), Color(0xFF39A991),
    Color(0xFF9979CE), Color(0xFFD1AD52), Color(0xFF5BADC0), Color(0xFFC85B78),
    Color(0xFF83AD52), Color(0xFF7867CC), Color(0xFFDC7852), Color(0xFF3C859D),
    Color(0xFFB795D4), Color(0xFFE1B13E), Color(0xFF5477AC), Color(0xFFB65D55)
)

internal val CategoryColorKeys = listOf(
    "FOOD", "SHOPPING", "TRANSPORT", "BILLS", "ENTERTAINMENT", "FAMILY", "HEALTH",
    "PERSONAL", "HOUSING", "EDUCATION", "GIFTS", "TRAVEL", "OTHER", "GROCERIES", "__UNCATEGORIZED__", "WITHDRAWAL"
)

internal fun categoryColor(category: String?, incoming: Boolean = false): Color {
    if (incoming) return Color(0xFF0D6E52)
    val key = category?.ifBlank { null } ?: "__UNCATEGORIZED__"
    if (key == "__UNCATEGORIZED__" || key == "OTHER") return Color(0xFF717787)
    val index = CategoryColorKeys.indexOf(key)
    return if (index >= 0) CategoryPalette[index] else Color.hsv(Math.floorMod(key.hashCode(), 360).toFloat(), .58f, .78f)
}

@Composable
internal fun CategoryAvatar(category: String?,modifier: Modifier = Modifier,incoming: Boolean = false) {
    val color = categoryColor(category, incoming)
    Box(modifier.size(44.dp).background(color.copy(alpha = .12f),RoundedCornerShape(14.dp)),contentAlignment = Alignment.Center) {
        LedgerIcon(categorySymbol(category),color = color)
    }
}

@Composable
internal fun SegmentedOptions(value: String,options: List<Pair<String,String>>,enabled: Boolean = true,onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer,RoundedCornerShape(18.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (id,label) ->
            val selected = value == id
            Surface(Modifier.weight(1f),color = if(selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                shape = RoundedCornerShape(14.dp),shadowElevation = if(selected) 1.dp else 0.dp) {
                Box(Modifier.heightIn(min = 44.dp).selectable(selected,enabled = enabled,role = Role.RadioButton,onClick = { onSelect(id) })
                    .padding(horizontal = 4.dp,vertical = 10.dp),contentAlignment = Alignment.Center) {
                    Text(label,style = MaterialTheme.typography.labelMedium,color = if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun LedgerBottomBar(tab: Int,labels: List<String>,onSelect: (Int) -> Unit,onAdd: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface,shadowElevation = 8.dp) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 360.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
                val symbols = listOf(LedgerSymbol.HOME,LedgerSymbol.RECEIPT,LedgerSymbol.PLANNING,LedgerSymbol.SETTINGS)
                if(compact) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp,vertical = 4.dp),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        repeat(2) { row ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(2) { column ->
                                    val index = row*2+column
                                    val color = if(tab == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    Row(Modifier.weight(1f).heightIn(min = 48.dp).selectable(tab == index,role = Role.Tab,onClick = { onSelect(index) })
                                        .semantics { contentDescription = if(index == 1) tr(R.string.ui_giao_dich_more) else labels[index] }
                                        .padding(horizontal = 4.dp,vertical = 6.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LedgerIcon(symbols[index],Modifier.size(20.dp),color = color)
                                        Text(if(index == 1) tr(R.string.ux_navigation_history) else labels[index],Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelSmall,color = color)
                                    }
                                }
                            }
                        }
                    }
                    FilledIconButton(onClick = onAdd,modifier = Modifier.size(52.dp).semantics { contentDescription = tr(R.string.manual_add) },shape = CircleShape) {
                        LedgerIcon(LedgerSymbol.PLUS,Modifier.size(28.dp))
                    }
                } else Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    repeat(5) { slot ->
                        if(slot == 2) Box(Modifier.weight(1f),contentAlignment = Alignment.Center) {
                            FilledIconButton(onClick = onAdd,modifier = Modifier.size(56.dp).semantics { contentDescription = tr(R.string.manual_add) },shape = CircleShape) {
                                LedgerIcon(LedgerSymbol.PLUS,Modifier.size(30.dp))
                            }
                        } else {
                            val index = if(slot < 2) slot else slot-1
                            val color = if(tab == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(Modifier.weight(1f).heightIn(min = 60.dp).selectable(tab == index,role = Role.Tab,onClick = { onSelect(index) })
                                .semantics { contentDescription = if(index == 1) tr(R.string.ui_giao_dich_more) else labels[index] }
                                .padding(vertical = 8.dp),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LedgerIcon(symbols[index],color = color)
                                Text(labels[index],style = MaterialTheme.typography.labelMedium,color = color,textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
