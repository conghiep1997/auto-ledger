package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.ui.ledger.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceCard(label: String,status: String,busy: Boolean,orderSource: Boolean = false,
    enabled: Boolean = true,onToggle: ((Boolean) -> Unit)? = null,onEdit: (() -> Unit)? = null,onRemove: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(label,style = MaterialTheme.typography.titleMedium)
                    Text(status,style = MaterialTheme.typography.bodySmall)
                    if(orderSource) Text(tr(R.string.order_source_review_only),style = MaterialTheme.typography.bodySmall)
                }
                onToggle?.let { toggle -> Switch(checked = enabled,onCheckedChange = toggle,enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = "${tr(R.string.extended_enabled)}: $label" }) }
            }
            HorizontalDivider()
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.End) {
                onEdit?.let { edit -> TextButton(onClick = edit,enabled = !busy) {
                    LedgerIcon(LedgerSymbol.EDIT); Spacer(Modifier.width(6.dp)); Text(tr(R.string.extended_edit))
                } }
                TextButton(onClick = onRemove,enabled = !busy) {
                    LedgerIcon(LedgerSymbol.DELETE); Spacer(Modifier.width(6.dp)); Text(tr(R.string.ux_remove_source))
                }
            }
        }
    }
}
