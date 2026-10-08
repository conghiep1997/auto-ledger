package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
internal fun PlanningScreen(vm: LedgerViewModel,onClose: () -> Unit) {
    val budgets by vm.budgetReadState.collectAsStateWithLifecycle()
    val recurring by vm.recurringReadState.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var budgetDialog by rememberSaveable { mutableStateOf(false) }
    var recurringDialog by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onClose) { Text(tr(R.string.planning_back)) }; Text(tr(R.string.planning_help)) }
        item { Text("${tr(R.string.planning_budget)} · ${YearMonth.from(range.date)}",style = MaterialTheme.typography.titleLarge)
            Row { TextButton(onClick = { vm.shiftPeriod(-1) },enabled = !busy) { Text("‹") }; TextButton(onClick = { vm.shiftPeriod(1) },enabled = !busy) { Text("›") } }
            Button(onClick = { budgetDialog = true },enabled = !busy) { Text(tr(R.string.planning_add_budget)) } }
        if(budgets.status == CatalogReadStatus.ERROR || recurring.status == CatalogReadStatus.ERROR) item { CatalogReadError(vm::retryCatalog) }
        items(budgets.values,key = { "budget:${it.categoryId}" }) { value ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(if(value.categoryId.isEmpty()) tr(R.string.planning_overall) else categories.firstOrNull { it.id == value.categoryId }?.let(::categoryLabel) ?: value.categoryId)
                Text(if(hidden) "••••" else "${money(value.spent)} / ${money(value.limit)}")
                if(!hidden) { LinearProgressIndicator(progress = { value.fraction },modifier = Modifier.fillMaxWidth()); Text("${tr(R.string.planning_remaining)}: ${money(value.remaining)}") }
                TextButton(onClick = { vm.removeBudget(value.categoryId) },enabled = !busy) { Text(tr(R.string.planning_delete)) }
            } }
        }
        item { Text(tr(R.string.planning_recurring),style = MaterialTheme.typography.titleLarge); Text(tr(R.string.planning_confirm_help)); Button(onClick = { recurringDialog = true },enabled = !busy) { Text(tr(R.string.planning_add_recurring)) } }
        items(recurring.values,key = { it.id }) { value ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(value.name,style = MaterialTheme.typography.titleMedium)
                Text("${value.nextDate} · ${tr(when(value.period) { "WEEK" -> R.string.planning_week; "YEAR" -> R.string.planning_year; else -> R.string.planning_month })}")
                Text(if(hidden) "••••" else money(value.amount))
                if(value.enabled && LocalDate.parse(value.nextDate) <= LocalDate.now(ZoneId.of(zone))) Button(onClick = { vm.postRecurring(value.id,value.nextDate) },enabled = !busy) { Text(tr(R.string.planning_confirm)) }
                Row { TextButton(onClick = { vm.skipRecurring(value.id,value.nextDate) },enabled = !busy) { Text(tr(R.string.planning_skip)) }; TextButton(onClick = { vm.removeRecurring(value.id) },enabled = !busy) { Text(tr(R.string.planning_delete)) } }
            } }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if(budgetDialog) BudgetDialog(vm) { budgetDialog = false }
    if(recurringDialog) RecurringDialog(vm) { recurringDialog = false }
}

@Composable
private fun BudgetDialog(vm: LedgerViewModel,close: () -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val categories by vm.categories.collectAsStateWithLifecycle()
    LedgerEditDialog(vm,LedgerDialog.BUDGET,close,{ vm.saveBudget(BudgetEntity(category,amount.toLong())) },tr(R.string.planning_save),amount.toLongOrNull()?.let { it > 0 } == true,
        title = { Text(tr(R.string.planning_add_budget)) },text = { enabled ->
            OutlinedTextField(amount,{ amount = it.take(19) },enabled = enabled,label = { Text(tr(R.string.planning_amount)) })
            CategoryChoice(category,categories,enabled) { category = it }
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
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    LedgerEditDialog(vm,LedgerDialog.RECURRING,close,{
        val due = requireNotNull(parsed)
        vm.saveRecurring(RecurringEntryEntity(id,name.trim(),type,amount.toLong(),category,"",date,period,due.dayOfMonth,due.monthValue))
    },tr(R.string.planning_save),name.isNotBlank() && amount.toLongOrNull()?.let { it > 0 } == true && parsed?.year in 1970..9998,
        title = { Text(tr(R.string.planning_add_recurring)) },text = { enabled ->
            OutlinedTextField(name,{ name = it.take(120) },enabled = enabled,label = { Text(tr(R.string.planning_name)) })
            OutlinedTextField(amount,{ amount = it.take(19) },enabled = enabled,label = { Text(tr(R.string.planning_amount)) })
            OutlinedTextField(date,{ date = it.take(10) },enabled = enabled,label = { Text(tr(R.string.planning_date)) })
            Row { listOf("EXPENSE" to R.string.planning_expense,"INCOME" to R.string.planning_income).forEach { (key,label) -> FilterChip(type == key,{ type = key },enabled = enabled,label = { Text(tr(label)) }) } }
            Row { listOf("WEEK" to R.string.planning_week,"MONTH" to R.string.planning_month,"YEAR" to R.string.planning_year).forEach { (key,label) -> FilterChip(period == key,{ period = key },enabled = enabled,label = { Text(tr(label)) }) } }
            CategoryChoice(category,categories,enabled) { category = it }
        })
}

@Composable
private fun CategoryChoice(selected: String,values: List<CategoryEntity>,enabled: Boolean,onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { expanded = true },enabled = enabled) { Text(values.firstOrNull { it.id == selected }?.name ?: tr(R.string.planning_overall)) }
        DropdownMenu(expanded,{ expanded = false }) {
            DropdownMenuItem(text = { Text(tr(R.string.planning_overall)) },onClick = { onSelect(""); expanded = false })
            values.filter { it.enabled }.forEach { value -> DropdownMenuItem(text = { Text(value.name) },onClick = { onSelect(value.id); expanded = false }) }
        }
    }
}
