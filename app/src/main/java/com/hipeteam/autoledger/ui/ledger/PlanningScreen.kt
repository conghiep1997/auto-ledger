@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.categoryLabel
import com.hipeteam.autoledger.data.db.*
import java.time.*
import java.util.UUID

@Composable
internal fun PlanningScreen(vm: LedgerViewModel) {
    val budgets by vm.budgetReadState.collectAsStateWithLifecycle()
    val recurring by vm.recurringReadState.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var removingBudget by rememberSaveable { mutableStateOf<String?>(null) }
    var removingRecurring by rememberSaveable { mutableStateOf<String?>(null) }
    var budgetDialog by rememberSaveable { mutableStateOf(false) }
    var recurringDialog by rememberSaveable { mutableStateOf(false) }
    var settling by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(tr(R.string.planning_help),style = MaterialTheme.typography.bodySmall) }
        item {
            Row(Modifier.fillMaxWidth(),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = { vm.shiftPeriod(-1) },enabled = !busy,modifier = Modifier.semantics { contentDescription = tr(R.string.report_previous) }) { LedgerIcon(LedgerSymbol.LEFT) }
                Text("${tr(R.string.planning_budget)} \u00b7 ${range.date.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy",com.hipeteam.autoledger.i18n.AppText.locale()))}",Modifier.weight(1f),style = MaterialTheme.typography.titleMedium,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { vm.shiftPeriod(1) },enabled = !busy,modifier = Modifier.semantics { contentDescription = tr(R.string.report_next) }) { LedgerIcon(LedgerSymbol.RIGHT) }
            }
            Button(onClick = { budgetDialog = true },enabled = !busy) { Text(tr(R.string.planning_add_budget)) }
        }
        if(budgets.status == CatalogReadStatus.ERROR || recurring.status == CatalogReadStatus.ERROR) item { CatalogReadError(vm::retryCatalog) }
        items(budgets.values,key = { "budget:${it.categoryId}" }) { value ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(if(value.categoryId.isEmpty()) tr(R.string.planning_overall) else categories.firstOrNull { it.id == value.categoryId }?.let(::categoryLabel) ?: value.categoryId)
                Text(if(hidden) "••••" else "${money(value.spent)} / ${money(value.limit)}")
                if(!hidden) { LinearProgressIndicator(progress = { value.fraction },modifier = Modifier.fillMaxWidth()); Text("${tr(R.string.planning_remaining)}: ${money(value.remaining)}") }
                TextButton(onClick = { removingBudget = value.categoryId },enabled = !busy) { Text(tr(R.string.planning_delete)) }
            } }
        }
        item {
            Text(tr(R.string.planning_recurring),style = MaterialTheme.typography.titleLarge)
            Button(onClick = { recurringDialog = true },enabled = !busy) { Text(tr(R.string.planning_add_recurring)) }
            Text(tr(R.string.planning_confirm_help),style = MaterialTheme.typography.bodySmall)
        }
        items(recurring.values,key = { it.id }) { value ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(value.name,style = MaterialTheme.typography.titleMedium)
                Text("${LocalDate.parse(value.nextDate).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(com.hipeteam.autoledger.i18n.AppText.locale()))} · ${tr(when(value.period) { "WEEK" -> R.string.planning_week; "YEAR" -> R.string.planning_year; else -> R.string.planning_month })}")
                Text(if(hidden) "••••" else money(value.amount))
                if(value.enabled && LocalDate.parse(value.nextDate) <= LocalDate.now(ZoneId.of(zone))) Button(onClick = { settling = value.id },enabled = !busy) { Text(tr(R.string.planning_confirm)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { TextButton(onClick = { vm.skipRecurring(value.id,value.nextDate) },enabled = !busy) { Text(tr(R.string.planning_skip)) }; TextButton(onClick = { removingRecurring = value.id },enabled = !busy) { Text(tr(R.string.planning_delete)) } }
            } }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    removingBudget?.let { category ->
        LedgerAlertDialog(onDismissRequest = { removingBudget = null },title = { Text(tr(R.string.planning_delete)) },
            text = { Text(tr(R.string.ux_delete_budget_help)) },
            confirmButton = { TextButton(onClick = { vm.removeBudget(category); removingBudget = null },enabled = !busy) { Text(tr(R.string.ui_xoa)) } },
            dismissButton = { TextButton(onClick = { removingBudget = null }) { Text(tr(R.string.ui_huy)) } })
    }
    removingRecurring?.let { id ->
        LedgerAlertDialog(onDismissRequest = { removingRecurring = null },title = { Text(tr(R.string.planning_delete)) },
            text = { Text(tr(R.string.ux_delete_recurring_help)) },
            confirmButton = { TextButton(onClick = { vm.removeRecurring(id); removingRecurring = null },enabled = !busy) { Text(tr(R.string.ui_xoa)) } },
            dismissButton = { TextButton(onClick = { removingRecurring = null }) { Text(tr(R.string.ui_huy)) } })
    }
    if(budgetDialog) BudgetDialog(vm) { budgetDialog = false }
    if(recurringDialog) RecurringDialog(vm) { recurringDialog = false }
    settling?.let { id -> recurring.values.firstOrNull { it.id == id }?.let { plan ->
        key(id) { RecurringPaymentDialog(plan,vm) { settling = null; vm.dismissDialog(LedgerDialog.RECURRING_PAYMENT) } }
    } }
}

@Composable
private fun BudgetDialog(vm: LedgerViewModel,close: () -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val categories by vm.categories.collectAsStateWithLifecycle()
    val parsedAmount = com.hipeteam.autoledger.data.repository.ManualEntryValues.amount(amount)
    LedgerEditDialog(vm,LedgerDialog.BUDGET,close,{ vm.saveBudget(BudgetEntity(category,requireNotNull(parsedAmount))) },tr(R.string.planning_save),parsedAmount != null,
        title = { Text(tr(R.string.planning_add_budget)) },text = { enabled ->
            OutlinedTextField(amount,{ amount = it.take(40) },enabled = enabled,label = { Text(tr(R.string.planning_amount)) },singleLine = true,
                modifier = Modifier.fillMaxWidth(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = amount.isNotBlank() && parsedAmount == null,
                supportingText = { Text(parsedAmount?.let(::money) ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
            CategoryChoice(category,categories,enabled,overall = true) { category = it }
            Text(tr(R.string.planning_budget_help))
        })
}

@Composable
private fun RecurringDialog(vm: LedgerViewModel,close: () -> Unit) {
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var id by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of(zone)).toString()) }
    var period by rememberSaveable { mutableStateOf("MONTH") }
    var type by rememberSaveable { mutableStateOf("EXPENSE") }
    var category by rememberSaveable { mutableStateOf("") }
    val parsedAmount = com.hipeteam.autoledger.data.repository.ManualEntryValues.amount(amount)
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    LedgerEditDialog(vm,LedgerDialog.RECURRING,close,{
        val due = requireNotNull(parsed)
        vm.saveRecurring(RecurringEntryEntity(id,name.trim(),type,requireNotNull(parsedAmount),category,"",date,period,due.dayOfMonth,due.monthValue))
    },tr(R.string.planning_save),name.isNotBlank() && parsedAmount != null && parsed?.year in 1970..9998,
        title = { Text(tr(R.string.planning_add_recurring)) },text = { enabled ->
            OutlinedTextField(name,{ name = it.take(120) },enabled = enabled,label = { Text(tr(R.string.planning_name)) },modifier = Modifier.fillMaxWidth(),singleLine = true)
            OutlinedTextField(amount,{ amount = it.take(40) },enabled = enabled,label = { Text(tr(R.string.planning_amount)) },singleLine = true,
                modifier = Modifier.fillMaxWidth(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = amount.isNotBlank() && parsedAmount == null,
                supportingText = { Text(parsedAmount?.let(::money) ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
            DateChoice(tr(R.string.planning_date),date,enabled) { date = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("EXPENSE" to R.string.planning_expense,"INCOME" to R.string.planning_income).forEach { (key,label) -> FilterChip(type == key,{ type = key; category = "" },enabled = enabled,label = { Text(tr(label)) }) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("WEEK" to R.string.planning_week,"MONTH" to R.string.planning_month,"YEAR" to R.string.planning_year).forEach { (key,label) -> FilterChip(period == key,{ period = key },enabled = enabled,label = { Text(tr(label)) }) } }
            CategoryChoice(category,categories,enabled) { category = it }
        })
}

@Composable
private fun CategoryChoice(selected: String,values: List<CategoryEntity>,enabled: Boolean,overall: Boolean = false,onSelect: (String) -> Unit) {
    SearchableChoice(tr(R.string.ui_danh_muc),selected,
        listOf("" to tr(if(overall) R.string.planning_overall else R.string.ui_chua_phan_loai)) + values.filter { it.enabled }.map { it.id to categoryLabel(it) },enabled,onSelect)
}
