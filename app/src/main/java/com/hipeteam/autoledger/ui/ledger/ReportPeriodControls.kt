package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportPeriodControls(vm: LedgerViewModel,range: ReportRange,zone: String,hidden: Boolean = false,compact: Boolean = false,onToggleAmounts: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    val periods = listOf(ReportPeriod.DAY to R.string.report_day,ReportPeriod.WEEK to R.string.report_week,
        ReportPeriod.MONTH to R.string.report_month,ReportPeriod.YEAR to R.string.report_year,
        ReportPeriod.CUSTOM to R.string.report_custom).map { it.first.name to tr(it.second) }
    val selectPeriod: (String) -> Unit = {
        val period = ReportPeriod.valueOf(it)
        if(period == ReportPeriod.CUSTOM) custom = true else vm.choosePeriod(period)
    }
    if(!compact) BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth < 320.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                periods.forEach { (id,label) ->
                    FilterChip(selected = range.period.name == id,onClick = { selectPeriod(id) },label = { Text(label,maxLines = 1) })
                }
            }
        } else SegmentedOptions(range.period.name,periods,onSelect = selectPeriod)
    }
    val (start,end) = range.dates()
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(com.hipeteam.autoledger.i18n.AppText.locale())
    val label = when(range.period) {
        ReportPeriod.MONTH -> tr(R.string.ui_thang,range.date.monthValue,range.date.year)
        ReportPeriod.YEAR -> range.date.year.toString()
        ReportPeriod.DAY -> start.format(formatter)
        else -> "${start.format(formatter)} – ${end.minusDays(1).format(formatter)}"
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.titleMedium
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val labelWidth = with(density) { measurer.measure(label + " \u25be",style = labelStyle).size.width.toDp() } + 32.dp
        val controlWidth = if(onToggleAmounts != null) 144.dp else 96.dp
        val crowded = compact && labelWidth > maxWidth - controlWidth
        val dateSelector: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier,contentAlignment = Alignment.Center) {
                TextButton(onClick = { menu = true }) { Text(label + " \u25be",style = labelStyle,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
                    periods.forEach { (id,title) -> DropdownMenuItem(text = { Text(title) },onClick = { menu = false; selectPeriod(id) }) }
                }
            }
        }
        Column {
            if(crowded) dateSelector(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.shiftPeriod(-1) },modifier = Modifier.semantics { contentDescription = tr(R.string.report_previous) }) { LedgerIcon(LedgerSymbol.LEFT) }
                if(compact && !crowded) dateSelector(Modifier.weight(1f))
                else if(crowded) Spacer(Modifier.weight(1f))
                else Text(label,Modifier.weight(1f),style = labelStyle,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { vm.shiftPeriod(1) },modifier = Modifier.semantics { contentDescription = tr(R.string.report_next) }) { LedgerIcon(LedgerSymbol.RIGHT) }
                if(onToggleAmounts != null) IconButton(onClick = onToggleAmounts,modifier = Modifier.semantics {
                    contentDescription = tr(if(hidden) R.string.amounts_show else R.string.amounts_hide)
                }) { LedgerIcon(if(hidden) LedgerSymbol.EYE_OFF else LedgerSymbol.EYE) }
            }
        }
    }

    if(custom) {
        var from by rememberSaveable { mutableStateOf(start.toString()) }
        var to by rememberSaveable { mutableStateOf(end.minusDays(1).toString()) }
        val valid = from <= to && from.take(4).toIntOrNull() in 1970..9998 && to.take(4).toIntOrNull() in 1970..9998
        LedgerAlertDialog(onDismissRequest = { custom = false },title = { Text(tr(R.string.report_custom)) },text = {
            Column {
                DateChoice(tr(R.string.date_from),from) { from = it }
                DateChoice(tr(R.string.date_to),to) { to = it }
                if(!valid) Text(tr(R.string.date_range_error),color = MaterialTheme.colorScheme.error)
            }
        },confirmButton = { TextButton(onClick = { vm.customPeriod(from,to); custom = false },enabled = valid) { Text(tr(R.string.ui_ap_dung)) } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text(tr(R.string.ui_huy)) } })
    }
}
