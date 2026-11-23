package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.data.db.CategoryEntity
import com.hipeteam.autoledger.i18n.categoryLabel
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.transaction.model.TransactionSummary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun TransactionRow(
    t: TransactionSummary,
    categories: List<CategoryEntity>,
    zone: String,
    extended: List<com.hipeteam.autoledger.source.ExtendedSource>,
    onClick: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val separateCards by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.separateCards.collectAsStateWithLifecycle(initialValue = false)
    val hidden by (context.applicationContext as com.hipeteam.autoledger.AutoLedgerApplication).settings.amountsHidden.collectAsStateWithLifecycle(initialValue = true)
    val datePattern = tr(R.string.history_date_pattern)
    val formatter = remember(zone, datePattern) {
        DateTimeFormatter.ofPattern(datePattern, com.hipeteam.autoledger.i18n.AppText.locale()).withZone(ZoneId.of(zone))
    }
    val category = categories.find { it.id == t.category }?.let(::categoryLabel) ?: tr(R.string.ui_chua_phan_loai)
    val incoming = t.type in listOf("INCOME", "REFUND")
    val amount = if (hidden) "••••••" else (if (incoming) "+" else if (t.type == "EXPENSE") "−" else "") + money(t.amount)
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val headingStyle = MaterialTheme.typography.titleMedium
    val amountColor = if (incoming) MaterialTheme.colorScheme.secondary else if (t.type == "EXPENSE") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
    val displaySource = extended.firstOrNull {
        t.source == "GENERIC" && it.packageName == com.hipeteam.autoledger.source.ExtendedAccountIdentity.packageName(t.accountIdentifier)
    }?.let { source ->
        if (separateCards) com.hipeteam.autoledger.source.ExtendedAccountIdentity.cardSuffix(t.accountIdentifier)?.let { "${source.label} • **** $it" } ?: source.label else source.label
    } ?: if (t.source == "UNKNOWN") tr(R.string.manual_source) else sourceLabel(t.source)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            CategoryAvatar(t.category, incoming = incoming)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val requiredWidth = textMeasurer.measure(category, headingStyle, softWrap = false).size.width +
                        textMeasurer.measure(amount, headingStyle, softWrap = false).size.width + with(density) { 12.dp.roundToPx() }
                    if (requiredWidth <= with(density) { maxWidth.roundToPx() }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(category, Modifier.weight(1f), style = headingStyle)
                            Text(amount, style = headingStyle, color = amountColor, softWrap = false)
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(category, style = headingStyle)
                        Text(amount, style = headingStyle, color = amountColor)
                    }
                }
                if (!hidden && !t.description.isNullOrBlank()) Text(
                    t.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    "$displaySource · ${formatter.format(Instant.ofEpochMilli(t.transactionTime))} · ${typeLabel(t.type)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (t.status == "IGNORED") Text(tr(R.string.ui_a_bo_qua), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                if (t.bookingState == "PROVISIONAL") Text(tr(R.string.trust_provisional), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}
