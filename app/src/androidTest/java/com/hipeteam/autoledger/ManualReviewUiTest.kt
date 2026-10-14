package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.rules.RuleChain
import java.io.File
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ManualReviewUiTest {
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(KeepDeviceAwakeRule()).around(compose)
    private var rawId: Long? = null
    private val title = "Mẫu kiểm thử nhập tay ${System.nanoTime()}"
    private var originalHidden: Boolean? = null
    @Before fun showAmounts() = runBlocking {
        val settings = (compose.activity.application as AutoLedgerApplication).settings
        originalHidden = settings.amountsHidden.first()
        settings.setAmountsHidden(false)
    }
    @After fun cleanup() = runBlocking {
        val app = compose.activity.application as AutoLedgerApplication
        originalHidden?.let { app.settings.setAmountsHidden(it) }
        rawId?.let { id ->
            val transaction = app.database.ledgerDao().linkedTransaction(id)
            app.notifications.deleteRaw(id)
            transaction?.let {
                app.database.openHelper.writableDatabase.execSQL("DELETE FROM transactions WHERE id = ?",arrayOf(it.id))
            }
        }
        Unit
    }
    @Test fun emulatorCanConfirmAnUnclearNotificationUsingPresetOptions() {
        val app = compose.activity.application as AutoLedgerApplication
        val fixture = NotificationInput(MoMoSource.PACKAGE_NAME,"ui-review-${System.nanoTime()}",3L,
            Instant.now(),TransactionSource.MOMO,title = title,text = "Thanh toán 50.000 VND tại cafe thử nghiệm")
        val count = runBlocking {
            app.database.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
            app.notifications.ingest(fixture)
            rawId = app.database.ledgerDao().rawByIdentity(TransactionFingerprint.raw(fixture))!!.id
            app.notifications.reviewCount.first()
        }
        val category = runBlocking { app.database.ledgerDao().observeCategories().first().first { it.enabled && it.id == "FOOD" } }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Cần kiểm tra ($count)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cần kiểm tra ($count)").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        screenshot("notification-review")
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        screenshot("manual-entry")
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        runBlocking { assertNull(app.database.ledgerDao().linkedTransaction(requireNotNull(rawId))) }
        screenshot("quick-review-hint")
        compose.onNodeWithText("Sửa số tiền").performScrollTo().performClick()
        compose.onNodeWithText("Số tiền (VND)").performScrollTo().performTextClearance()
        compose.onNodeWithText("Số tiền (VND)").performTextInput("0")
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsNotEnabled()
        compose.onNodeWithText("Số tiền (VND)").performTextClearance()
        compose.onNodeWithText("Số tiền (VND)").performTextInput("50.000")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Di chuyển").performScrollTo().performClick()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
        compose.onNodeWithText("Di chuyển").assertIsSelected()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Ăn uống").assertIsSelected()
        compose.onNodeWithText("Xong").performScrollTo().performClick()
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        screenshot("manual-entry-options")
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        runBlocking {
            val t = app.database.ledgerDao().linkedTransaction(requireNotNull(rawId))!!
            assertEquals("MANUAL",t.entryOrigin); assertEquals("DEBIT",t.direction)
            assertEquals("EXPENSE",t.effectiveType()); assertEquals(50000L,t.amount)
            assertEquals(category.id,t.categoryOverride); assertEquals("Ăn uống",t.description)
            app.notifications.ingest(fixture)
            assertEquals(t.id,app.database.ledgerDao().linkedTransaction(requireNotNull(rawId))?.id)
        }
    }
    @Test fun emulatorCanBookBySelectingAmountAndPurposeWithoutTyping() {
        val app = compose.activity.application as AutoLedgerApplication
        val fixture = NotificationInput(MoMoSource.PACKAGE_NAME,"option-review-${System.nanoTime()}",3L,
            Instant.now(),TransactionSource.MOMO,title = title,text = "Thanh toán 50.000 VND tại cafe thử nghiệm")
        val count = runBlocking {
            app.database.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
            app.notifications.ingest(fixture)
            rawId = requireNotNull(app.database.ledgerDao().rawByIdentity(TransactionFingerprint.raw(fixture))).id
            app.notifications.reviewCount.first()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Cần kiểm tra ($count)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cần kiểm tra ($count)").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        screenshot("option-first-review")
        runBlocking { assertNull(app.database.ledgerDao().linkedTransaction(requireNotNull(rawId))) }
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        runBlocking {
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(requireNotNull(rawId)))
            assertEquals(50000L,saved.amount); assertEquals("FOOD",saved.categoryOverride)
            assertEquals("Ăn uống",saved.description)
        }
    }
    @Test fun emulatorCanBookOtherWithoutTyping() {
        val app = compose.activity.application as AutoLedgerApplication
        val fixture = NotificationInput(MoMoSource.PACKAGE_NAME,"other-review-${System.nanoTime()}",3L,
            Instant.now(),TransactionSource.MOMO,title = title,text = "Thanh toán 50.000 VND tại cafe thử nghiệm")
        val count = runBlocking {
            app.database.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
            app.notifications.ingest(fixture)
            rawId = requireNotNull(app.database.ledgerDao().rawByIdentity(TransactionFingerprint.raw(fixture))).id
            app.notifications.reviewCount.first()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Cần kiểm tra ($count)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cần kiểm tra ($count)").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Khác").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        screenshot("catalog-other-review")
        runBlocking { assertNull(app.database.ledgerDao().linkedTransaction(requireNotNull(rawId))) }
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        runBlocking {
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(requireNotNull(rawId)))
            assertEquals(50000L,saved.amount); assertEquals("OTHER",saved.categoryOverride)
            assertEquals("Khác",saved.description)
        }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        // Let Android's dialog-window/keyboard animations settle before the native capture.
        android.os.SystemClock.sleep(400)
        val app = compose.activity.application
        val file = File(app.getExternalFilesDir(null),"device-acceptance/$name.png")
        file.parentFile?.mkdirs()
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
