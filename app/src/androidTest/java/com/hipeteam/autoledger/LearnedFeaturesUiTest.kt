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
        compose.onNodeWithText("Tổng quan",useUnmergedTree = true).performClick()
        compose.onNodeWithContentDescription("Thêm thu chi").performClick()
        compose.onNodeWithText("Lưu giao dịch").assertIsNotEnabled()
        compose.onNodeWithText("Số tiền nhập tay (VND)").performTextInput("42000")
        compose.onNodeWithText("Ghi chú (không bắt buộc)").performScrollTo().performTextInput(note)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Nguồn tiền / ngày giờ").performScrollTo().performClick()
        compose.onNodeWithText("Tên nguồn tiền (không bắt buộc)").performScrollTo().performTextInput("Synthetic cash wallet")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(note).assertExists()
        screenshot("manual-draft")
        compose.onNodeWithText("Lưu giao dịch").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Lưu giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val row = app.ledger.history(com.hipeteam.autoledger.data.repository.HistoryFilter(search = note)).first().single()
            id = row.id
            assertEquals(42000L,row.amount)
            assertEquals("Synthetic cash wallet",row.accountIdentifier)
            assertTrue(app.database.ledgerDao().evidenceRecords(row.id).isEmpty())
        }
        compose.onNodeWithText("Ngày").performScrollTo().performClick()
        compose.onNodeWithText("Xem giao dịch trong kỳ").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(note).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(note).performScrollTo().assertIsDisplayed()
        screenshot("cash-history")
        compose.onNodeWithText("Thu nhập").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(note).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Chi tiêu").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(note).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tổng quan",useUnmergedTree = true).performClick()
        compose.onNodeWithContentDescription("Ẩn số tiền").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Hiện số tiền").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("••••••").assertIsDisplayed()
        compose.onNodeWithText("Phân bổ theo danh mục").assertDoesNotExist()
        screenshot("hidden-dashboard")
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Nguồn tiền / tài khoản").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Nhập tay • Synthetic cash wallet").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nhập tay • Synthetic cash wallet").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(note).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(note).performScrollTo().assertIsDisplayed()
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
