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
    var editingBudget by rememberSaveable { mutableStateOf<BudgetEntity?>(null) }
    var editingRecurring by rememberSaveable { mutableStateOf<RecurringEntryEntity?>(null) }
    var budgetDialog by rememberSaveable { mutableStateOf(false) }
    var recurringDialog by rememberSaveable { mutableStateOf(false) }
    var settling by rememberSaveable { mutableStateOf<String?>(null) }
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SegmentedOptions(
                value = subTab.toString(),
                options = listOf("0" to tr(R.string.planning_budget), "1" to tr(R.string.planning_recurring))
            ) { subTab = it.toInt() }
        }
        item { Text(tr(if(subTab == 0) R.string.planning_help else R.string.planning_confirm_help),style = MaterialTheme.typography.bodySmall) }
        if(budgets.status == CatalogReadStatus.ERROR || recurring.status == CatalogReadStatus.ERROR) item { CatalogReadError(vm::retryCatalog) }

        if(subTab == 0) {
            item {
                Row(Modifier.fillMaxWidth(),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = { vm.shiftPeriod(-1) },enabled = !busy,modifier = Modifier.semantics { contentDescription = tr(R.string.report_previous) }) { LedgerIcon(LedgerSymbol.LEFT) }
                    Text("${tr(R.string.planning_budget)} \u00b7 ${range.date.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy",com.hipeteam.autoledger.i18n.AppText.locale()))}",Modifier.weight(1f),style = MaterialTheme.typography.titleMedium,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { vm.shiftPeriod(1) },enabled = !busy,modifier = Modifier.semantics { contentDescription = tr(R.string.report_next) }) { LedgerIcon(LedgerSymbol.RIGHT) }
                }
                Button(onClick = { budgetDialog = true },enabled = !busy,modifier = Modifier.fillMaxWidth()) {
                    LedgerIcon(LedgerSymbol.PLUS)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.planning_add_budget))
                }
            }
            if(budgets.status == CatalogReadStatus.READY && budgets.values.isEmpty()) item {
                EmptyState(tr(R.string.planning_budget), tr(R.string.planning_help), tr(R.string.planning_add_budget)) { budgetDialog = true }
            }
            items(budgets.values,key = { "budget:${it.categoryId}" }) { value ->
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                    Text(if(value.categoryId.isEmpty()) tr(R.string.planning_overall) else categories.firstOrNull { it.id == value.categoryId }?.let(::categoryLabel) ?: value.categoryId)
                    Text(if(hidden) "••••" else "${money(value.spent)} / ${money(value.limit)}")
                    if(!hidden) {
                        LinearProgressIndicator(progress = { value.fraction },modifier = Modifier.fillMaxWidth())
                        Text("${tr(R.string.planning_remaining)}: ${money(value.remaining)}")
                        if(value.categoryId.isEmpty()) {
                            val currentMonth = YearMonth.now(ZoneId.of(zone))
                            val selectedMonth = YearMonth.from(range.date)
                            val isCurrentMonth = selectedMonth == currentMonth
                            val today = LocalDate.now(ZoneId.of(zone))
                            val daysRemaining = if (isCurrentMonth) maxOf(1, today.lengthOfMonth() - today.dayOfMonth + 1) else 0
                            if(value.remaining > 0) {
                                if (isCurrentMonth && daysRemaining > 0) {
                                    val daily = value.remaining / daysRemaining
                                    Text(tr(R.string.planning_daily_allowance, money(daily), daysRemaining),
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                Text(tr(R.string.planning_over_budget_warning, money(-value.remaining)),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { editingBudget = BudgetEntity(value.categoryId, value.limit) },enabled = !busy) { Text(tr(R.string.extended_edit)) }
                        TextButton(onClick = { removingBudget = value.categoryId },enabled = !busy) { Text(tr(R.string.planning_delete)) }
                    }
                } }
            }
        } else {
            item {
                Button(onClick = { recurringDialog = true },enabled = !busy,modifier = Modifier.fillMaxWidth()) {
                    LedgerIcon(LedgerSymbol.PLUS)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.planning_add_recurring))
                }
            }
            if(recurring.status == CatalogReadStatus.READY && recurring.values.isEmpty()) item {
                EmptyState(tr(R.string.planning_recurring), tr(R.string.planning_confirm_help), tr(R.string.planning_add_recurring)) { recurringDialog = true }
            }
            items(recurring.values,key = { it.id }) { value ->
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                    Text(value.name,style = MaterialTheme.typography.titleMedium)
                    Text("${LocalDate.parse(value.nextDate).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(com.hipeteam.autoledger.i18n.AppText.locale()))} · ${tr(when(value.period) { "WEEK" -> R.string.planning_week; "YEAR" -> R.string.planning_year; else -> R.string.planning_month })}")
                    Text(if(hidden) "••••" else money(value.amount))
                    if(value.enabled && LocalDate.parse(value.nextDate) <= LocalDate.now(ZoneId.of(zone))) Button(onClick = { settling = value.id },enabled = !busy) { Text(tr(R.string.planning_confirm)) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { editingRecurring = value },enabled = !busy) { Text(tr(R.string.extended_edit)) }
                        TextButton(onClick = { vm.skipRecurring(value.id,value.nextDate) },enabled = !busy) { Text(tr(R.string.planning_skip)) }
                        TextButton(onClick = { removingRecurring = value.id },enabled = !busy) { Text(tr(R.string.planning_delete)) }
                    }
                } }
            }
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
    if(budgetDialog) BudgetDialog(vm, null) { budgetDialog = false }
    editingBudget?.let { b -> BudgetDialog(vm, b) { editingBudget = null } }
    if(recurringDialog) RecurringDialog(vm, null) { recurringDialog = false }
    editingRecurring?.let { r -> RecurringDialog(vm, r) { editingRecurring = null } }
    settling?.let { id -> recurring.values.firstOrNull { it.id == id }?.let { plan ->
        key(id) { RecurringPaymentDialog(plan,vm) { settling = null; vm.dismissDialog(LedgerDialog.RECURRING_PAYMENT) } }
    } }
}

@Composable
private fun BudgetDialog(vm: LedgerViewModel,initial: BudgetEntity? = null,close: () -> Unit) {
    var amount by rememberSaveable(initial?.categoryId) { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var category by rememberSaveable(initial?.categoryId) { mutableStateOf(initial?.categoryId.orEmpty()) }
    val categories by vm.categories.collectAsStateWithLifecycle()
    val parsedAmount = com.hipeteam.autoledger.data.repository.ManualEntryValues.amount(amount)
    LedgerEditDialog(vm,LedgerDialog.BUDGET,close,{ vm.saveBudget(BudgetEntity(category,requireNotNull(parsedAmount))) },tr(R.string.planning_save),parsedAmount != null,
        title = { Text(if(initial == null) tr(R.string.planning_add_budget) else "${tr(R.string.extended_edit)} ${tr(R.string.planning_budget).lowercase()}") },text = { enabled ->
            OutlinedTextField(amount,{ amount = it.take(40) },enabled = enabled,label = { Text(tr(R.string.planning_amount)) },singleLine = true,
                modifier = Modifier.fillMaxWidth(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = amount.isNotBlank() && parsedAmount == null,
                supportingText = { Text(parsedAmount?.let(::money) ?: tr(R.string.ui_nhap_so_nguyen_duong_hop_le)) })
            CategoryChoice(category,categories,enabled,overall = true) { category = it }
            Text(tr(R.string.planning_budget_help))
        })
}

@Composable
private fun RecurringDialog(vm: LedgerViewModel,initial: RecurringEntryEntity? = null,close: () -> Unit) {
    val zone by vm.zone.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var id by rememberSaveable(initial?.id) { mutableStateOf(initial?.id ?: UUID.randomUUID().toString()) }
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var amount by rememberSaveable(initial?.id) { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var date by rememberSaveable(initial?.id) { mutableStateOf(initial?.nextDate ?: LocalDate.now(ZoneId.of(zone)).toString()) }
    var period by rememberSaveable(initial?.id) { mutableStateOf(initial?.period ?: "MONTH") }
    var type by rememberSaveable(initial?.id) { mutableStateOf(initial?.type ?: "EXPENSE") }
    var category by rememberSaveable(initial?.id) { mutableStateOf(initial?.categoryId.orEmpty()) }
    val parsedAmount = com.hipeteam.autoledger.data.repository.ManualEntryValues.amount(amount)
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    LedgerEditDialog(vm,LedgerDialog.RECURRING,close,{
        val due = requireNotNull(parsed)
        vm.saveRecurring(RecurringEntryEntity(id,name.trim(),type,requireNotNull(parsedAmount),category,"",date,period,due.dayOfMonth,due.monthValue))
    },tr(R.string.planning_save),name.isNotBlank() && parsedAmount != null && parsed?.year in 1970..9998,
        title = { Text(if(initial == null) tr(R.string.planning_add_recurring) else "${tr(R.string.extended_edit)} ${tr(R.string.planning_recurring).lowercase()}") },text = { enabled ->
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
