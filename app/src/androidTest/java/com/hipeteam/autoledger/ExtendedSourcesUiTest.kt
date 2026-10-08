package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hipeteam.autoledger.source.ExtendedSourceCodec
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.data.repository.HistoryFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ExtendedSourcesUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var previous: String
    private val key = "extended-ui-${System.currentTimeMillis()}"
    private var createdId: Long? = null
    @Before fun save() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        previous = ExtendedSourceCodec.encode(app.settings.extendedSources.first())
    }
    @After fun cleanup() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        compose.activityRule.scenario.close()
        app.settings.restoreExtendedSources(previous)
        val database = app.database.openHelper.writableDatabase
        createdId?.let { database.execSQL("DELETE FROM transactions WHERE id=?",arrayOf(it)) }
        database.execSQL("DELETE FROM raw_notifications WHERE notificationKey=?",arrayOf(key))
    }
    @Test fun userCanAddLearnedSourceAndIngestAnotherAmount() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Thiết lập nguồn / xem mẫu"))
        compose.onNodeWithText("Thiết lập nguồn / xem mẫu").performScrollTo().performClick()
        compose.onNodeWithText("Thêm nguồn tự động").performScrollTo().performClick()
        compose.onAllNodesWithText("Thiết lập package nâng cao").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Package ứng dụng").performTextInput("test.learned.bank")
        compose.onNodeWithText("Tên hiển thị").performTextInput("Synthetic learned bank")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Học từ một thông báo").performScrollTo().performClick()
        compose.onNodeWithText("Thông báo mẫu").performScrollTo().performTextInput("Operation completed: 42000 VND ref 1234")
        compose.onNodeWithText("Số tiền đúng trong mẫu (VND)").performScrollTo().performTextInput("42000")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        screenshot("learn-template")
        compose.onNodeWithText("Xem thử trước khi lưu").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Lưu").filter(hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Thông báo mẫu").performScrollTo().performTextClearance()
        compose.onNodeWithText("Thông báo mẫu").performTextInput("Operation completed: 43000 VND ref 1234")
        compose.onNodeWithText("Số tiền đúng trong mẫu (VND)").performScrollTo().performTextClearance()
        compose.onNodeWithText("Số tiền đúng trong mẫu (VND)").performTextInput("43000")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Lưu").assertIsNotEnabled()
        compose.onNodeWithText("Xem thử trước khi lưu").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Lưu").filter(hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Lưu",substring = false).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Tên hiển thị").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Synthetic learned bank").assertExists()
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val source = app.settings.extendedSources.first().single { it.packageName == "test.learned.bank" }
            assertEquals(1,source.rules.size)
            app.notifications.ingest(NotificationInput(source.packageName,key,System.currentTimeMillis(),Instant.now(),TransactionSource.GENERIC,
                text = "Operation completed: 55000 VND ref 5678"))
            val row = app.ledger.history(HistoryFilter(source = "GENERIC",search = "Operation completed: 55000 VND ref 5678")).first().single()
            createdId = row.id
            assertEquals(55000L,row.amount)
            assertEquals("EXPENSE",row.type)
        }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("screen-title").assertTextEquals("Thiết lập nguồn / xem mẫu")
        compose.onNodeWithText("Synthetic learned bank").assertExists()
        screenshot("configured-source")
    }
    @Test fun reviewCanConfirmAndLearnWithReadOnlyPreview() {
        val app = compose.activity.application as AutoLedgerApplication
        val source = ExtendedSource("test.review.bank","Synthetic review bank")
        val sample = "Operation completed: 42000 VND; Merchant: Test Shop"
        val id = runBlocking {
            app.settings.saveExtendedSource(source)
            val input = NotificationInput(source.packageName,key,123,Instant.now(),TransactionSource.GENERIC,text = sample)
            app.notifications.ingest(input)
            requireNotNull(app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(input))).id
        }
        compose.runOnUiThread {
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.transactions.IngestionViewModel::class.java].openReview(id)
        }
        compose.waitUntil(10000) { compose.onAllNodesWithText("Chọn thu / chi",substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Chọn thu / chi",substring = true).performScrollTo().performClick()
        compose.onAllNodesWithText("Chi tiêu").onLast().performClick()
        compose.onNodeWithText("Xác nhận và học mẫu").performScrollTo().performClick()
        compose.onNodeWithText("Cho phép trường có nhãn thay đổi").performScrollTo().performClick()
        compose.onNodeWithText("Lưu").assertIsNotEnabled()
        compose.onNodeWithText("Xem thử trước khi lưu").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Lưu").filter(hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        runBlocking { assertNull(app.database.ledgerDao().linkedTransaction(id)) }
        compose.onNodeWithText("#$id:",substring = true).performScrollTo().assertIsDisplayed()
        compose.waitForIdle()
        screenshot("review-learning-preview")
        compose.onNodeWithText("Lưu").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        runBlocking {
            val transaction = requireNotNull(app.database.ledgerDao().linkedTransaction(id))
            createdId = transaction.id
            assertEquals(42000L,transaction.amount)
            assertEquals("MANUAL",transaction.entryOrigin)
            val saved = kotlinx.coroutines.withTimeout(10000) { app.settings.extendedSources.first { values -> values.any { it.packageName == source.packageName && it.rules.isNotEmpty() } } }.single { it.packageName == source.packageName }
            assertTrue(saved.rules.single().variableFields)
            val result = com.hipeteam.autoledger.parser.GenericNotificationParser.parse(
                NotificationInput(source.packageName,"future",456,Instant.now(),TransactionSource.GENERIC,
                    text = "Operation completed: 55000 VND; Merchant: Another Shop"),saved)
            assertEquals(55000L,(result as com.hipeteam.autoledger.parser.ParseResult.Success).transaction.amount)
        }
    }
    private fun screenshot(name: String) {
        val app = compose.activity.application as AutoLedgerApplication
        val folder = java.io.File(app.getExternalFilesDir(null),"extended-sources").apply { mkdirs() }
        val bitmap = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(folder,"$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
