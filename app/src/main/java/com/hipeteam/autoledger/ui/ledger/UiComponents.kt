package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale

private val moneyFormatters = ThreadLocal.withInitial { mutableMapOf<String,NumberFormat>() }

@Composable
internal fun LabeledCheckbox(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
    }
}

@Composable
internal fun LabeledRadio(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
    }
}
internal fun money(value: Long): String {
    val locale = com.hipeteam.autoledger.i18n.AppText.locale()
    val key = if(locale.language == "en") "en-US" else "vi-VN"
    val formatter = requireNotNull(moneyFormatters.get()).getOrPut(key) { NumberFormat.getIntegerInstance(Locale.forLanguageTag(key)) }
    return formatter.format(value) + tr(R.string.ui_currency_suffix)
}
internal fun typeLabel(value: String) = when(value) {
    "INCOME" -> tr(R.string.ui_thu_nhap); "EXPENSE" -> tr(R.string.ui_chi_tieu); "REFUND" -> tr(R.string.ui_hoan_tien)
    "TRANSFER" -> tr(R.string.type_internal_transfer); "UNKNOWN" -> tr(R.string.ui_chua_phan_loai); else -> value
}

@Composable
internal fun EmptyState(title: String,description: String,action: String? = null,onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 32.dp),horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.surfaceContainer,androidx.compose.foundation.shape.CircleShape),contentAlignment = Alignment.Center) {
            LedgerIcon(LedgerSymbol.RECEIPT,Modifier.size(32.dp),MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(title,style = MaterialTheme.typography.titleMedium,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(description,style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if(action != null && onAction != null) Button(onClick = onAction,modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),shape = MaterialTheme.shapes.medium) {
            LedgerIcon(LedgerSymbol.PLUS,Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(action)
        }
    }
}

@Composable
internal fun Choice(label: String,value: String,options: List<Pair<String,String>>,enabled: Boolean = true,onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true },enabled = enabled,contentPadding = PaddingValues(horizontal = 12.dp,vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Text("$label: ${options.find { it.first == value }?.second ?: value}",style = MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded,onDismissRequest = { expanded = false }) {
            options.forEach { (id,name) -> DropdownMenuItem(text = { Text(name) },onClick = { onSelect(id); expanded = false }) }
        }
    }
}


/** Stable width on phones/tablets; avoids relying on platform wrap-content dialog measurement. */
@Composable
internal fun LedgerAlertDialog(onDismissRequest: () -> Unit, title: @Composable () -> Unit,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit, dismissButton: @Composable () -> Unit) {
    AlertDialog(onDismissRequest = onDismissRequest,title = title,text = { Box(Modifier.verticalScroll(rememberScrollState())) { text() } },
        confirmButton = confirmButton,dismissButton = dismissButton,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp))
}
