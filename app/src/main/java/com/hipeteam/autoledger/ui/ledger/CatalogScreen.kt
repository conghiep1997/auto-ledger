package com.hipeteam.autoledger.ui.ledger

import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.i18n.categoryLabel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.data.db.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogScreen(vm: LedgerViewModel) {
    val categoryState by vm.categoryReadState.collectAsStateWithLifecycle()
    val ruleState by vm.ruleReadState.collectAsStateWithLifecycle()
    val categories = categoryState.values
    val rules = ruleState.values
    val categoriesReady = categoryState.status == CatalogReadStatus.READY
    val rulesReady = ruleState.status == CatalogReadStatus.READY
    val busy by vm.busy.collectAsStateWithLifecycle()
    var newCategory by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var newRule by rememberSaveable { mutableStateOf(false) }
    var editingRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingDisableId by rememberSaveable { mutableStateOf<String?>(null) }
    var apply by rememberSaveable { mutableStateOf(false) }
    var group by rememberSaveable { mutableStateOf("EXPENSE") }
    val visibleCategories = remember(categories,group) {
        val ids = when(group) {
            "EXPENSE" -> DefaultCategories.expenseIds
            "INCOME" -> DefaultCategories.incomeIds
            else -> listOf("TRANSFER","OTHER")
        }
        categories.filter { it.id in ids || group == "OTHER" && !it.isDefault }
            .sortedBy { ids.indexOf(it.id).let { rank -> if(rank < 0) Int.MAX_VALUE else rank } }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {

            Text(tr(R.string.catalog_help),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr(R.string.automatic_categories_help),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("EXPENSE" to tr(R.string.ui_chi_tieu),"INCOME" to tr(R.string.ui_thu_nhap),"OTHER" to tr(R.string.catalog_other_custom)).forEach { (id,label) ->
                    FilterChip(selected = group == id,onClick = { group = id },label = { Text(label) })
                }
            }
            if(categoriesReady) Text(com.hipeteam.autoledger.i18n.AppText.quantity(R.plurals.catalog_active_count,visibleCategories.count { it.enabled }),style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { newCategory = true },enabled = !busy && categoriesReady) { Text(tr(R.string.ui_them_danh_muc)) }
        }
        if(categoryState.status == CatalogReadStatus.ERROR || ruleState.status == CatalogReadStatus.ERROR) {
            item { CatalogReadError(vm::retryCatalog) }
        }
        if(categoryState.status == CatalogReadStatus.LOADING || ruleState.status == CatalogReadStatus.LOADING) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
        items(visibleCategories,key = { it.id }) { c ->
            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(12.dp),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.small,color = if(c.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                        Box(Modifier.size(40.dp),contentAlignment = androidx.compose.ui.Alignment.Center) {
                            LedgerIcon(categorySymbol(c.id),color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(categoryLabel(c),style = MaterialTheme.typography.titleMedium); Text(if(c.isDefault) tr(R.string.ui_mac_inh) else tr(R.string.ui_tuy_chinh),style = MaterialTheme.typography.bodySmall) }
                    if(!c.isDefault) TextButton(onClick = { editingId = c.id },enabled = !busy) { Text(tr(R.string.ui_oi_ten)) }
                    TextButton(onClick = { if(c.enabled) pendingDisableId = c.id else vm.enableCategory(c) },enabled = !busy) { Text(if(c.enabled) tr(R.string.ui_an) else tr(R.string.ui_bat)) }
                }
            }
        }
        item {
            HorizontalDivider()
            Text(tr(R.string.ui_quy_tac_tu_ong),style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { newRule = true },enabled = !busy && categoriesReady && rulesReady && categories.any { it.enabled }) { Text(tr(R.string.ui_them_quy_tac)) }
                OutlinedButton(onClick = { apply = true },enabled = !busy && categoriesReady && rulesReady) { Text(tr(R.string.ui_ap_dung_lich_su)) }
            }
        }
        if(rulesReady && rules.isEmpty()) item { EmptyState(tr(R.string.ui_chua_co_quy_tac), tr(R.string.ui_vi_du_mo_ta_chua_cafe_an)) }
        items(rules,key = { it.id }) { rule ->
            Card(Modifier.fillMaxWidth(),colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("${if(rule.operator == "EQUALS") tr(R.string.ui_bang) else tr(R.string.ui_chua)} “${rule.pattern}”",style = MaterialTheme.typography.titleMedium)
                    Text(tr(R.string.ui_uu_tien, categories.find { it.id == rule.categoryId }?.let(::categoryLabel).orEmpty(), rule.source ?: tr(R.string.ui_moi_nguon), rule.priority))
                    val categoryEnabled = categories.any { it.id == rule.categoryId && it.enabled }
                    if(categoriesReady && !categoryEnabled) Text(tr(R.string.rule_hidden_category),style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(onClick = { editingRuleId = rule.id },enabled = !busy && categoryEnabled) { Text(tr(R.string.edit_rule)) }
                        TextButton(onClick = { vm.rule(rule.copy(enabled = !rule.enabled)) },enabled = !busy && categoryEnabled) { Text(if(rule.enabled) tr(R.string.ui_tat) else tr(R.string.ui_bat)) }
                        TextButton(onClick = { vm.deleteRule(rule.id) },enabled = !busy) { Text(tr(R.string.ui_xoa_quy_tac)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
    if(newCategory || editingId != null) {
        val editing = categories.find { it.id == editingId }
        var name by rememberSaveable(editingId) { mutableStateOf(editing?.let(::categoryLabel).orEmpty()) }
        LedgerEditDialog(vm,LedgerDialog.CATEGORY,onClose = { newCategory = false; editingId = null },
            onSave = { vm.category(editingId,name) },saveLabel = tr(R.string.ui_luu),canSave = name.isNotBlank() && categoriesReady,
            title = { Text(if(editingId == null) tr(R.string.ui_danh_muc_moi) else tr(R.string.ui_oi_ten_danh_muc)) },
            text = { enabled ->
                OutlinedTextField(name,{ name = it.take(80) },label = { Text(tr(R.string.ui_ten_danh_muc)) },singleLine = true,enabled = enabled)
                if(categoryState.status == CatalogReadStatus.ERROR) CatalogReadError(vm::retryCatalog)
            })
    }
    pendingDisableId?.let { id ->
        LedgerEditDialog(vm,LedgerDialog.HIDE_CATEGORY,onClose = { pendingDisableId = null },onSave = { vm.hideCategory(id) },
            saveLabel = tr(R.string.ui_an_danh_muc),canSave = categoriesReady,
            title = { Text(tr(R.string.ui_an_more,categories.find { it.id == id }?.let(::categoryLabel).orEmpty())) },
            text = { Text(tr(R.string.ui_cac_giao_dich_dung_danh_muc_nay)) })
    }
    if(apply) LedgerEditDialog(vm,LedgerDialog.APPLY_RULES,onClose = { apply = false },onSave = vm::applyRules,
        saveLabel = tr(R.string.ui_ap_dung),canSave = categoriesReady && rulesReady,
        title = { Text(tr(R.string.ui_ap_dung_quy_tac_cho_lich_su)) },text = { Text(tr(R.string.ui_phan_loai_lai_cac_giao_dich_khop)) })
    if(newRule || editingRuleId != null) RuleDialog(categories.filter { it.enabled },categoriesReady && rulesReady,
        categoryState.status == CatalogReadStatus.ERROR || ruleState.status == CatalogReadStatus.ERROR,vm,rules.find { it.id == editingRuleId }) { newRule = false; editingRuleId = null }
}

@Composable
private fun RuleDialog(categories: List<CategoryEntity>,catalogReady: Boolean,readError: Boolean,vm: LedgerViewModel,editing: CategoryRuleEntity? = null,onClose: () -> Unit) {
    var pattern by rememberSaveable { mutableStateOf(editing?.pattern.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(editing?.categoryId ?: categories.firstOrNull()?.id.orEmpty()) }
    var operator by rememberSaveable { mutableStateOf(editing?.operator ?: "CONTAINS") }
    var source by rememberSaveable { mutableStateOf(editing?.source.orEmpty()) }
    var priority by rememberSaveable { mutableIntStateOf(editing?.priority ?: 0) }
    LedgerEditDialog(vm,LedgerDialog.RULE,onClose = onClose,
        onSave = { vm.saveRule(CategoryRuleEntity(id = editing?.id ?: 0,enabled = editing?.enabled ?: true,categoryId = category,pattern = pattern,operator = operator,source = source.ifEmpty { null },priority = priority)) },
        saveLabel = tr(R.string.ui_luu_quy_tac),canSave = catalogReady && pattern.isNotBlank() && categories.any { it.id == category },
        title = { Text(tr(if(editing == null) R.string.ui_quy_tac_moi else R.string.edit_rule)) },text = { enabled ->
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.rule_template_help),style = MaterialTheme.typography.bodySmall)
            Choice(tr(R.string.rule_template),"",listOf("" to tr(R.string.select_option),"coffee" to tr(R.string.template_coffee),"grab" to tr(R.string.template_transport),"salary" to tr(R.string.template_salary)),enabled = enabled) { template ->
                if(template.isNotEmpty()) {
                    pattern = when(template) { "coffee" -> "cafe"; "grab" -> "grab"; else -> "salary" }
                    val suggested = when(template) { "coffee" -> "FOOD"; "grab" -> "TRANSPORT"; else -> "SALARY" }
                    if(categories.any { it.id == suggested }) category = suggested
                }
            }
            OutlinedTextField(pattern,{ pattern = it.take(200) },label = { Text(tr(R.string.ui_noi_dung_mo_ta)) },enabled = enabled)
            Choice(tr(R.string.ui_so_khop),operator,listOf("CONTAINS" to tr(R.string.ui_chua),"EQUALS" to tr(R.string.ui_bang)),enabled = enabled) { operator = it }
            Choice(tr(R.string.ui_danh_muc),category,categories.map { it.id to categoryLabel(it) },enabled = enabled && catalogReady) { category = it }
            Choice(tr(R.string.ui_nguon),source,listOf("" to tr(R.string.ui_tat_ca),"TPBANK" to "TPBank","VIB" to "VIB","MOMO" to "MoMo","GENERIC" to tr(R.string.extended_source_label)),enabled = enabled) { source = it }
            val priorities = (listOf(0 to tr(R.string.priority_normal),10 to tr(R.string.priority_high),100 to tr(R.string.priority_first)) +
                if(priority !in listOf(0,10,100)) listOf(priority to priority.toString()) else emptyList()).map { it.first.toString() to it.second }
            Choice(tr(R.string.priority_label),priority.toString(),priorities,enabled = enabled) { priority = it.toInt() }
            if(readError) CatalogReadError(vm::retryCatalog)
        }
    })
}
