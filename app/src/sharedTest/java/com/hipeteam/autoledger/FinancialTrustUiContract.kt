package com.hipeteam.autoledger

import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.ui.ledger.*
import com.hipeteam.autoledger.ui.theme.AutoLedgerTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import java.time.*
import java.util.UUID

abstract class FinancialTrustUiContract {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    protected open fun pumpMain() {}
    protected open fun closeKeyboard() {}
    protected open fun screenshot(name: String) {}
    protected open fun afterClose(app: AutoLedgerApplication) {}
    private val marker = "Trust UI ${UUID.randomUUID()}"
    private val key = "UNKNOWN|$marker"
    private val rows = mutableListOf<Long>()
    private val plans = mutableListOf<String>()
    private var originalHidden = true
    private val app get() = compose.activity.application as AutoLedgerApplication
    private val vm get() = ViewModelProvider(compose.activity)[LedgerViewModel::class.java]
    private fun text(id: Int) = compose.activity.getString(id)
    @Before fun setup() = runBlocking {
        originalHidden = app.settings.amountsHidden.first()
        app.settings.setAmountsHidden(false)
        app.database.ledgerDao().seedCategories(DefaultCategories.values)
    }
    @After fun cleanup() = runBlocking {
        val savedApp = app
        compose.activityRule.scenario.close()
        savedApp.settings.setAmountsHidden(originalHidden)
        savedApp.database.ledgerDao().removeCheckpoint(key)
        plans.forEach { savedApp.database.ledgerDao().removeRecurring(it) }
        rows.forEach { id -> savedApp.database.ledgerDao().transaction(id)?.let { savedApp.database.ledgerDao().deleteTransaction(it) } }
        afterClose(savedApp)
    }
    private fun waitFor(test: () -> Boolean) { compose.waitUntil(10_000) { pumpMain(); test() } }
    private suspend fun payment(booking: String = "CONFIRMED"): Long {
        val id = app.ledger.createManual(UUID.randomUUID().toString(),ManualEntry("EXPENSE","DEBIT",543219,"FOOD",marker,System.currentTimeMillis(),accountName = marker))
        rows.add(id)
        val old = requireNotNull(app.database.ledgerDao().transaction(id))
        app.database.ledgerDao().updateTransaction(old.copy(entryOrigin = "PARSER",source = "GENERIC",bookingState = booking))
        return id
    }
    @Test fun balanceCheckpointCanBeSavedAndDifferenceIsShownWithoutBookingMoney() {
        val model = vm
        val visible = mutableStateOf(true)
        compose.activity.setContent { AutoLedgerTheme { if(visible.value) AccountReconcileDialog(key,marker,model) { visible.value = false } } }
        compose.onNodeWithText(text(R.string.trust_opening_balance)).performScrollTo().performTextInput("100000")
        closeKeyboard()
        screenshot("opening-balance")
        waitFor { compose.onAllNodesWithText(text(R.string.ui_luu_thay_oi)).fetchSemanticsNodes().any { androidx.compose.ui.semantics.SemanticsProperties.Disabled !in it.config } }
        compose.onNodeWithText(text(R.string.ui_luu_thay_oi)).performClick()
        waitFor { !visible.value }
        runBlocking { assertEquals(100000L,app.ledger.checkpoint(key).first()?.balance) }
        compose.runOnUiThread { visible.value = true }
        compose.onNodeWithText(text(R.string.trust_actual_balance)).performScrollTo().performTextReplacement("90000")
        closeKeyboard()
        compose.onNodeWithText(compose.activity.getString(R.string.trust_difference,money(-10000L))).performScrollTo().assertExists()
        screenshot("balance-difference")
        compose.onNodeWithText(text(R.string.ui_huy)).performClick()
        runBlocking { assertEquals(100000L,app.ledger.checkpoint(key).first()?.balance) }
    }
    @Test fun recurringPaymentRequiresExplicitChoiceAndLinksExistingPayment() {
        val model = vm
        val (id,plan) = runBlocking {
            val id = payment()
            val today = LocalDate.now(ZoneId.of(app.settings.reportingZone.first()))
            val plan = RecurringEntryEntity(UUID.randomUUID().toString(),marker,"EXPENSE",543219,"FOOD","",today.toString(),"MONTH",today.dayOfMonth,today.monthValue)
            plans.add(plan.id)
            app.ledger.planning.saveRecurring(plan)
            id to plan
        }
        val visible = mutableStateOf(true)
        compose.activity.setContent { AutoLedgerTheme { if(visible.value) RecurringPaymentDialog(plan,model) { visible.value = false } } }
        waitFor { compose.onAllNodesWithTag("recurring-payment-$id").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text(R.string.planning_confirm)).assertIsNotEnabled()
        compose.onNodeWithTag("recurring-payment-$id").performScrollTo().performClick()
        screenshot("recurring-match")
        compose.onNodeWithText(text(R.string.planning_confirm)).performClick()
        waitFor { !visible.value }
        runBlocking {
            assertEquals(id,app.database.ledgerDao().recurringPayment(plan.id,plan.nextDate)?.transactionId)
            assertEquals(1,app.ledger.history(HistoryFilter(search = marker)).first().size)
        }
    }
    @Test fun provisionalTransactionCanBeConfirmedExplicitly() {
        val model = vm
        val id = runBlocking { payment("PROVISIONAL") }
        compose.runOnUiThread { model.open(id) }
        compose.activity.setContent { AutoLedgerTheme {
            val detail by model.detail.collectAsState()
            detail?.let { TransactionEditor(it,model) }
        } }
        waitFor { compose.onAllNodesWithText(text(R.string.trust_confirm_payment)).fetchSemanticsNodes().isNotEmpty() }
        screenshot("provisional-order")
        compose.onNodeWithText(text(R.string.trust_confirm_payment)).performScrollTo().performClick()
        waitFor { model.detail.value?.transaction?.bookingState == "CONFIRMED" }
        compose.onNodeWithText(text(R.string.trust_confirm_payment)).assertDoesNotExist()
        runBlocking { assertEquals("CONFIRMED",app.database.ledgerDao().transaction(id)?.bookingState) }
    }
}
