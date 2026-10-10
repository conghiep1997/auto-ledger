package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.db.*
import kotlinx.coroutines.flow.*
import java.time.*

@Composable
internal fun AccountReconcileDialog(key: String,label: String,vm: LedgerViewModel,onClose: () -> Unit) {
    val zone by vm.zone.collectAsStateWithLifecycle()
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    val state by remember(key,retry) { vm.checkpoint(key).map { listOfNotNull(it) }.readCatalog(flowOf(retry)) }
        .collectAsStateWithLifecycle(initialValue = CatalogReadState())
    val checkpoint = state.values.singleOrNull()
    val cutoff = remember(key) { System.currentTimeMillis() }
    val balanceState by remember(checkpoint,cutoff,retry) {
        checkpoint?.let { vm.accountBalance(it,cutoff).map { balance -> listOf(balance) }.readCatalog(flowOf(retry)) }
            ?: flowOf(CatalogReadState<Long>())
    }.collectAsStateWithLifecycle(initialValue = CatalogReadState())
    var actual by rememberSaveable(key) { mutableStateOf("") }
    var date by rememberSaveable(key) { mutableStateOf(LocalDate.now(ZoneId.of(zone)).toString()) }
    val value = com.hipeteam.autoledger.data.repository.BalanceInput.parse(actual)
    val asOf = if(checkpoint == null) runCatching { LocalDate.parse(date).atStartOfDay(ZoneId.of(zone)).toInstant().toEpochMilli() }.getOrNull() else cutoff
    val difference = if(value != null && balanceState.status == CatalogReadStatus.READY) runCatching { Math.subtractExact(value,balanceState.values.single()) }.getOrNull() else null
    val save by vm.dialogSave.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    LaunchedEffect(key) { vm.prepareDialog(LedgerDialog.RECONCILE) }
    LaunchedEffect(save) { if(save.dialog == LedgerDialog.RECONCILE && save.status == DialogSaveStatus.SAVED) onClose() }
    LedgerTaskDialog(onDismissRequest = onClose,closeEnabled = !busy,title = { Text(tr(R.string.trust_reconcile)) },text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label,style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.trust_balance_scope))
            if(state.status == CatalogReadStatus.ERROR || (checkpoint != null && balanceState.status == CatalogReadStatus.ERROR)) CatalogReadError { retry++ }
            if(state.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(checkpoint == null) {
                Text(tr(R.string.trust_opening_help))
                DateChoice(tr(R.string.select_date),date,!busy) { date = it }
            } else {
                Text(tr(R.string.trust_checked_on,Instant.ofEpochMilli(checkpoint.asOf).atZone(ZoneId.of(zone)).toLocalDate().toString()))
                Text(tr(R.string.trust_expected,if(hidden) "••••" else balanceState.values.singleOrNull()?.let(::money) ?: "—"))
                Text(tr(R.string.trust_balance_cutoff,Instant.ofEpochMilli(cutoff).atZone(ZoneId.of(zone)).toLocalTime().withNano(0).toString()))
            }
            OutlinedTextField(actual,{ actual = it.take(30) },modifier = Modifier.fillMaxWidth(),singleLine = true,
                label = { Text(tr(if(checkpoint == null) R.string.trust_opening_balance else R.string.trust_actual_balance)) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            difference?.let { Text(tr(R.string.trust_difference,if(hidden) "••••" else money(it)),color = if(it == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            Text(tr(R.string.trust_reconcile_no_entry),style = MaterialTheme.typography.bodySmall)
            val message by vm.message.collectAsStateWithLifecycle()
            if(save.dialog == LedgerDialog.RECONCILE && save.status == DialogSaveStatus.ERROR) Text(message.orEmpty(),color = MaterialTheme.colorScheme.error)
        }
    },confirmButton = {
        Button(onClick = { vm.saveCheckpoint(key,requireNotNull(value),requireNotNull(asOf)) },
            enabled = !busy && state.status == CatalogReadStatus.READY && value != null && asOf != null && asOf in 0..cutoff && (checkpoint == null || balanceState.status == CatalogReadStatus.READY)) { Text(tr(R.string.ui_luu_thay_oi)) }
    },dismissButton = { TextButton(onClick = onClose,enabled = !busy) { Text(tr(R.string.ui_huy)) } })
}

@Composable
internal fun RecurringPaymentDialog(plan: RecurringEntryEntity,vm: LedgerViewModel,onClose: () -> Unit) {
    val hidden by vm.amountsHidden.collectAsStateWithLifecycle()
    val zone by vm.zone.collectAsStateWithLifecycle()
    val paymentTime = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",com.hipeteam.autoledger.i18n.AppText.locale()).withZone(ZoneId.of(zone))
    val busy by vm.busy.collectAsStateWithLifecycle()
    val save by vm.dialogSave.collectAsStateWithLifecycle()
    val candidates by remember(plan.id,plan.nextDate) { vm.recurringCandidates(plan).readCatalog(flowOf(0)) }
        .collectAsStateWithLifecycle(initialValue = CatalogReadState())
    var chosen by rememberSaveable(plan.id,plan.nextDate) { mutableStateOf<Long?>(null) }
    var newPayment by rememberSaveable(plan.id,plan.nextDate) { mutableStateOf(false) }
    var separatePayment by rememberSaveable(plan.id,plan.nextDate) { mutableStateOf(false) }
    LaunchedEffect(candidates.status,candidates.values.map { it.id }) {
        if(candidates.status == CatalogReadStatus.READY && !separatePayment) newPayment = candidates.values.isEmpty() && chosen == null
    }
    LaunchedEffect(plan.id) { vm.prepareDialog(LedgerDialog.RECURRING_PAYMENT) }
    LaunchedEffect(save) { if(save.dialog == LedgerDialog.RECURRING_PAYMENT && save.status == DialogSaveStatus.SAVED) onClose() }
    LedgerTaskDialog(onDismissRequest = onClose,closeEnabled = !busy,title = { Text(tr(R.string.trust_settle_recurring)) },text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(plan.name)
            Text(tr(R.string.trust_payment_match_help))
            if(candidates.status == CatalogReadStatus.ERROR) Text(tr(R.string.ui_khong_oc_uoc_lich_su_giao_dich),color = MaterialTheme.colorScheme.error)
            if(candidates.status == CatalogReadStatus.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
            candidates.values.forEach { payment ->
                Row(Modifier.fillMaxWidth().testTag("recurring-payment-${payment.id}").selectable(
                    selected = chosen == payment.id,enabled = !busy,role = Role.RadioButton,
                    onClick = { chosen = payment.id; newPayment = false; separatePayment = false }),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = chosen == payment.id,onClick = null,enabled = !busy)
                    Text("${payment.source} · ${payment.accountIdentifier.orEmpty()}\n${paymentTime.format(Instant.ofEpochMilli(payment.transactionTime))}" + if(hidden) "" else "\n${money(payment.amount)}\n${payment.descriptionOverride ?: payment.description.orEmpty()}",Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth().selectable(selected = newPayment,enabled = !busy,role = Role.RadioButton,
                onClick = { chosen = null; newPayment = true; separatePayment = true }),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(selected = newPayment,onClick = null,enabled = !busy)
                Text(tr(R.string.trust_new_payment),Modifier.weight(1f))
            }
            val message by vm.message.collectAsStateWithLifecycle()
            if(save.dialog == LedgerDialog.RECURRING_PAYMENT && save.status == DialogSaveStatus.ERROR) Text(message.orEmpty(),color = MaterialTheme.colorScheme.error)
        }
    },confirmButton = { Button(onClick = {
        chosen?.let { vm.matchRecurring(plan.id,plan.nextDate,it) } ?: vm.postRecurring(plan.id,plan.nextDate,separatePayment)
    },enabled = !busy && candidates.status == CatalogReadStatus.READY && (newPayment || candidates.values.any { it.id == chosen })) { Text(tr(R.string.planning_confirm)) } },
        dismissButton = { TextButton(onClick = onClose,enabled = !busy) { Text(tr(R.string.ui_huy)) } })
}
