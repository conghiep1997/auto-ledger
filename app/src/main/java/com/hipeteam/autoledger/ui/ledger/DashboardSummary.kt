package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.transaction.model.AccountingTotals

@Composable
internal fun DashboardSummary(totals: AccountingTotals?,hidden: Boolean = false,onToggle: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.large) {
            Column(Modifier.background(Brush.linearGradient(listOf(Color(0xFF506A9A),Color(0xFF354A73)))).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.ui_dong_tien_rong),Modifier.weight(1f),color = Color(0xFFE2EAF8),style = MaterialTheme.typography.labelLarge)
                    if(onToggle != null) IconButton(onClick = onToggle,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = tr(if(hidden) R.string.amounts_show else R.string.amounts_hide) }) {
                        LedgerIcon(LedgerSymbol.EYE,color = Color.White)
                    }
                }
                Text(if(hidden) "••••••" else totals?.let { money(it.net) } ?: "—",color = Color.White,style = MaterialTheme.typography.headlineLarge)
                Text(tr(R.string.ui_thu_chi_hoan_tien),color = Color(0xFFD4DEF0),style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val columnWidth = with(density) { ((maxWidth - 25.dp) / 2).toPx() }
            val longAmounts = !hidden && totals?.let { values ->
                listOf(values.income,values.expenses).any {
                    measurer.measure(AnnotatedString(money(it)),style = MaterialTheme.typography.titleLarge).size.width > columnWidth
                }
            } == true
            if(maxWidth < 280.dp || density.fontScale > 1.3f || longAmounts) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SummaryMetric(tr(R.string.ui_thu_nhap),totals?.income,hidden,true,Modifier.fillMaxWidth())
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SummaryMetric(tr(R.string.ui_chi_tieu),totals?.expenses,hidden,false,Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp),modifier = Modifier.height(IntrinsicSize.Min)) {
                SummaryMetric(tr(R.string.ui_thu_nhap),totals?.income,hidden,true,Modifier.weight(1f))
                VerticalDivider(Modifier.fillMaxHeight(),color = MaterialTheme.colorScheme.outlineVariant)
                SummaryMetric(tr(R.string.ui_chi_tieu),totals?.expenses,hidden,false,Modifier.weight(1f))
            }
          }
        }
        if(!hidden && totals != null && totals.refunds > 0L) Text(
            tr(R.string.summary_refunds,money(totals.refunds),money(Math.subtractExact(totals.expenses,totals.refunds))),
            color = MaterialTheme.colorScheme.onSurfaceVariant,style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SummaryMetric(label: String,value: Long?,hidden: Boolean,incoming: Boolean,modifier: Modifier) {
    val color = if(incoming) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
    Column(modifier,verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if(incoming) "↙" else "↗",color = color,style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.background(color.copy(alpha = .10f),MaterialTheme.shapes.small).padding(horizontal = 7.dp,vertical = 3.dp))
            Text(label,color = MaterialTheme.colorScheme.onSurfaceVariant,style = MaterialTheme.typography.labelMedium)
        }
        Text(if(hidden) "—" else value?.let(::money) ?: "—",color = color,style = MaterialTheme.typography.titleLarge)
    }
}
