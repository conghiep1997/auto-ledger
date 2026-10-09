package com.hipeteam.autoledger.ui.ledger

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Date values remain ISO internally; users choose a localized calendar date. */
@Composable
internal fun DateChoice(label: String, value: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val date = runCatching { LocalDate.parse(value) }.getOrNull()
    OutlinedButton(onClick = { open = true },enabled = enabled,modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(com.hipeteam.autoledger.i18n.AppText.locale())) ?: tr(R.string.select_date)}")
    }
    if(open) {
        val context = LocalContext.current
        val onSelected by rememberUpdatedState(onSelect)
        DisposableEffect(context) {
            val initial = date ?: LocalDate.now()
            val dialog = DatePickerDialog(context,{ _,y,m,d -> onSelected(LocalDate.of(y,m+1,d).toString()); open = false },initial.year,initial.monthValue-1,initial.dayOfMonth)
            dialog.setOnDismissListener { open = false }
            dialog.show()
            onDispose { dialog.setOnDismissListener(null); dialog.dismiss() }
        }
    }
}

@Composable
internal fun TimeChoice(value: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true },enabled = enabled,modifier = Modifier.fillMaxWidth()) { Text("${tr(R.string.select_time)}: $value") }
    if(open) {
        val context = LocalContext.current
        val onSelected by rememberUpdatedState(onSelect)
        DisposableEffect(context) {
            val initial = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.NOON)
            val dialog = TimePickerDialog(context,{ _,h,m -> onSelected(LocalTime.of(h,m).format(DateTimeFormatter.ofPattern("HH:mm"))); open = false },initial.hour,initial.minute,true)
            dialog.setOnDismissListener { open = false }
            dialog.show()
            onDispose { dialog.setOnDismissListener(null); dialog.dismiss() }
        }
    }
}

/** Long option lists are lazy; search is optional and never required to select a value. */
@Composable
internal fun SearchableChoice(label: String,value: String,options: List<Pair<String,String>>,enabled: Boolean = true,onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true },enabled = enabled,modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${options.find { it.first == value }?.second ?: value.ifBlank { tr(R.string.select_option) }}")
    }
    if(open) {
        var search by rememberSaveable { mutableStateOf("") }
        val visible = remember(search,options) {
            val words = com.hipeteam.autoledger.source.sourceSearchText(search).trim().split(Regex("\\s+"))
            options.filter { option -> words.all { com.hipeteam.autoledger.source.sourceSearchText("${option.second} ${option.first}").contains(it) } }
        }
        LedgerTaskDialog(scrollContent = false,onDismissRequest = { open = false },title = { Text(label) },text = {
            Column(Modifier.fillMaxSize(),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(search,{ search = it.take(100) },label = { Text(tr(R.string.search_options)) },singleLine = true,
                    leadingIcon = { LedgerIcon(LedgerSymbol.SEARCH) },modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.weight(1f)) {
                    items(visible,key = { it.first }) { (id,name) ->
                        TextButton(onClick = { onSelect(id); open = false },modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if(id == value) "✓ $name" else name) }
                    }
                    if(visible.isEmpty()) item { Text(tr(R.string.no_options)) }
                }
            }
        },confirmButton = {},dismissButton = {})
    }
}
