package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.rules.RuleChain
import java.io.File

@RunWith(AndroidJUnit4::class)
class LearnedFeaturesUiTest {
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(KeepDeviceAwakeRule()).around(compose)
    private val note = "Synthetic cash ${System.nanoTime()}"
    private var id: Long? = null
    private var previousSelection = com.hipeteam.autoledger.settings.LedgerSelection()
    private var previouslyHidden = false
    private fun text(id: Int) = compose.activity.getString(id)
    @Before fun rememberPreferences() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        previousSelection = app.settings.ledgerSelection.first().let {
            if(it.filter.account == "UNKNOWN|Synthetic cash wallet") it.copy(filter = com.hipeteam.autoledger.data.repository.HistoryFilter()) else it
        }
        previouslyHidden = app.settings.amountsHidden.first()
        app.settings.setAmountsHidden(false)
    }
    @After fun cleanup() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        compose.activityRule.scenario.close()
        id?.let { app.database.openHelper.writableDatabase.execSQL("DELETE FROM transactions WHERE id = ?",arrayOf(it)) }
        app.settings.setAmountsHidden(previouslyHidden)
        app.settings.saveLedgerSelection(previousSelection)
        Unit
    }
    @Test fun cashDraftPeriodsPrivacyAndAccountHistoryWorkOnDevice() {
        compose.onNodeWithText(text(R.string.ui_tong_quan),useUnmergedTree = true).performClick()
        compose.onNodeWithContentDescription(text(R.string.manual_add)).performClick()
        compose.onNodeWithText(text(R.string.manual_save)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.ui_so_tien_nhap_tay_vnd)).performTextInput("42000")
        compose.onNodeWithText(text(R.string.manual_optional_details)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.manual_note)).performScrollTo().performTextInput(note)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText(text(R.string.manual_account)).performScrollTo().performTextInput("Synthetic cash wallet")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(note).assertExists()
        screenshot("manual-draft")
        compose.onNodeWithText(text(R.string.manual_save)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(text(R.string.manual_save)).fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val row = app.ledger.history(com.hipeteam.autoledger.data.repository.HistoryFilter(search = note)).first().single()
            id = row.id
            assertEquals(42000L,row.amount)
            assertEquals("Synthetic cash wallet",row.accountIdentifier)
            assertTrue(app.database.ledgerDao().evidenceRecords(row.id).isEmpty())
        }
        compose.onNodeWithTag("dashboard").performScrollToNode(hasText(text(R.string.report_day)))
        compose.onNodeWithText(text(R.string.report_day)).performClick()
        compose.onNodeWithTag("dashboard").performScrollToNode(hasText(compose.activity.getString(R.string.history_selected_period)))
        compose.onNodeWithText(compose.activity.getString(R.string.history_selected_period)).performClick()
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
        compose.waitUntil(10000) { vm.historyReadState.value.values.any { it.description == note } }
        compose.onNodeWithTag("history-list").performScrollToNode(hasText(note))
        compose.onNodeWithText(note).assertIsDisplayed()
        screenshot("cash-history")
        compose.onNodeWithTag("history-list").performScrollToNode(hasText(text(R.string.ui_thu_nhap)))
        compose.onNodeWithText(text(R.string.ui_thu_nhap)).performClick()
        compose.waitUntil(10000) { vm.historyReadState.value.status == com.hipeteam.autoledger.ui.ledger.CatalogReadStatus.READY &&
            vm.historyReadState.value.values.none { it.description == note } }
        compose.onNodeWithTag("history-list").performScrollToNode(hasText(text(R.string.ui_chi_tieu)))
        compose.onNodeWithText(text(R.string.ui_chi_tieu)).performClick()
        compose.waitUntil(10000) { vm.historyReadState.value.values.any { it.description == note } }
        compose.onNodeWithText(text(R.string.ui_tong_quan),useUnmergedTree = true).performClick()
        compose.onNodeWithTag("dashboard").performScrollToNode(hasContentDescription(text(R.string.amounts_hide)))
        compose.onNodeWithContentDescription(text(R.string.amounts_hide)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription(text(R.string.amounts_show)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("••••••").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.ui_phan_bo_theo_danh_muc)).assertDoesNotExist()
        screenshot("hidden-dashboard")
        compose.onNodeWithText(text(R.string.ui_cai_at),useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(text(R.string.accounts_title)))
        compose.onNodeWithText(text(R.string.accounts_title)).performClick()
        val accountLabel = "${text(R.string.manual_source)} • Synthetic cash wallet"
        compose.waitUntil(10000) { vm.accountReadState.value.values.any { it.accountIdentifier == "Synthetic cash wallet" } }
        compose.onNodeWithTag("accounts-list").performScrollToNode(hasText(accountLabel))
        compose.onNodeWithText(accountLabel).performClick()
        compose.waitUntil(10000) { vm.historyReadState.value.values.any { it.description == note } }
        compose.onNodeWithTag("history-list").performScrollToNode(hasText("••••••"))
        compose.onNodeWithText(note).assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.amounts_show)).performClick()
        compose.waitUntil(10000) { !vm.amountsHidden.value }
        compose.onNodeWithTag("history-list").performScrollToNode(hasText(note))
        compose.onNodeWithText(note).assertIsDisplayed()
    }
    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null),"learned-features/$name.png")
        file.parentFile?.mkdirs()
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().useBitmap { bitmap ->
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        }
    }
    private inline fun android.graphics.Bitmap.useBitmap(block: (android.graphics.Bitmap) -> Unit) { try { block(this) } finally { recycle() } }
}
