package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlanningUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var previous: com.hipeteam.autoledger.data.db.BudgetEntity? = null
    @Before fun snapshot() = runBlocking { previous = (compose.activity.application as AutoLedgerApplication).database.ledgerDao().budget("") }
    @Test fun budgetCanBeSavedAndRecurringDraftCanBeCancelled() {
        compose.onNodeWithText("Kế hoạch",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Đặt ngân sách").performClick()
        compose.onNodeWithText("Số tiền VND (chỉ chữ số)").performTextInput("123456")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xóa kế hoạch").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Thêm khoản định kỳ").performScrollTo().performClick()
        compose.onNodeWithText("Ngày đến hạn (YYYY-MM-DD)").assertExists()
        compose.onNodeWithText("Hủy").performClick()
        compose.onNodeWithText("Thêm khoản định kỳ").assertExists()
    }
    @After fun cleanup() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        app.database.ledgerDao().removeBudget("")
        previous?.let { app.database.ledgerDao().saveBudget(it) }
        Unit
    }
}
