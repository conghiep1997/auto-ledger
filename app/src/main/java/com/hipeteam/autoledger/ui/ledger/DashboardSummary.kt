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
import androidx.compose.ui.text.font.FontWeight
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.transaction.model.AccountingTotals

@Composable
internal fun DashboardSummary(totals: AccountingTotals?,hidden: Boolean = false,compact: Boolean = false,onToggle: (() -> Unit)? = null,previousTotals: AccountingTotals? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if(onToggle != null) Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onToggle,modifier = Modifier.semantics {
                contentDescription = tr(if(hidden) R.string.amounts_show else R.string.amounts_hide)
            }) { LedgerIcon(if(hidden) LedgerSymbol.EYE_OFF else LedgerSymbol.EYE) }
        }
        Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            val density = LocalDensity.current
            val boxMaxWidth = maxWidth
            val measurer = rememberTextMeasurer()
            val columnWidth = with(density) { ((boxMaxWidth - 25.dp) / 2).toPx() }
            val longAmounts = !hidden && totals?.let { values ->
                listOf(values.income,values.expenses).any {
                    measurer.measure(AnnotatedString(money(it)),style = MaterialTheme.typography.titleLarge).size.width > columnWidth
                }
            } == true
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (totals != null) {
                    val net = totals.net
                    val isPositive = net > 0
                    val isNegative = net < 0
                    val netColor = if (isPositive) MaterialTheme.colorScheme.secondary else if (isNegative) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                tr(R.string.summary_net_cash_flow),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val netText = if (hidden) "—" else (if (isPositive) "+" else if (isNegative) "−" else "") + money(Math.abs(net))
                            Text(
                                netText,
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else netColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!hidden && net != 0L) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isPositive) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = if (isPositive) "↗ " + tr(R.string.summary_surplus) else "↘ " + tr(R.string.summary_deficit),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPositive) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                if(boxMaxWidth < 280.dp || density.fontScale > 1.3f || longAmounts) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
        }
        if (!hidden && totals != null && previousTotals != null && (totals.expenses > 0 || previousTotals.expenses > 0)) {
            val diff = totals.expenses - previousTotals.expenses
            val (comparisonText, isIncrease) = if (previousTotals.expenses > 0) {
                val pct = Math.abs((diff.toDouble() / previousTotals.expenses * 100).toInt())
                if (diff > 0) {
                    tr(R.string.mom_expense_increase, pct, money(diff)) to true
                } else if (diff < 0) {
                    tr(R.string.mom_expense_decrease, pct, money(-diff)) to false
                } else {
                    tr(R.string.mom_expense_equal) to null
                }
            } else {
                tr(R.string.mom_no_previous_data) to null
            }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                containerColor = when (isIncrease) {
                    true -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    false -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    null -> MaterialTheme.colorScheme.surfaceVariant
                }
            )) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        when (isIncrease) {
                            true -> "↗"
                            false -> "↘"
                            null -> "↔"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = when (isIncrease) {
                            true -> MaterialTheme.colorScheme.tertiary
                            false -> MaterialTheme.colorScheme.secondary
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        comparisonText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        if(!compact && !hidden && totals != null && totals.refunds > 0L) Text(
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
