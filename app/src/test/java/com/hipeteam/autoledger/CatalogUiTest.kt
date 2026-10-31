package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.ui.ledger.LedgerViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CatalogUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as AutoLedgerApplication
    private var originalZone: String? = null

    @Before fun saveOriginalZone() {
        originalZone = kotlinx.coroutines.runBlocking { app.settings.reportingZone.first() }
    }

    @After fun close() {
        val application = app
        compose.activityRule.scenario.close()
        originalZone?.let { zone ->
            kotlinx.coroutines.runBlocking {
                if (application.settings.reportingZone.first() != zone) application.settings.setZone(zone)
            }
        }
        application.appScope.cancel(); application.database.close()
    }

    private fun rejectWrites(table: String) {
        val database = app.database
        runBlocking(Dispatchers.IO) {
            database.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_test_write BEFORE INSERT ON $table BEGIN SELECT RAISE(ABORT, 'Controlled write failure'); END")
        }
    }
    private fun allowWrites() {
        val database = app.database
        runBlocking(Dispatchers.IO) { database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_test_write") }
    }
    private fun awaitError() {
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.dialog_save_error)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.dialog_save_error)).assertIsDisplayed()
    }
    private fun awaitClosed(title: String) {
        compose.waitUntil(10000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty() }
    }
    private fun openCatalog() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Danh mục",useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Thêm danh mục") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun historyReadFailureDoesNotMasqueradeAsEmptyAndCanRetry() {
        compose.onNodeWithText(tr(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        val connection = app.database.openHelper.writableDatabase
        val schema = runBlocking(Dispatchers.IO) {
            val ddl = connection.query("SELECT sql FROM sqlite_master WHERE name = 'transfer_links'").use {
                assertTrue(it.moveToFirst()); it.getString(0)
            }
            connection.execSQL("DROP TABLE transfer_links")
            ddl
        }
        compose.runOnUiThread { ViewModelProvider(compose.activity)[LedgerViewModel::class.java].retryData() }
        val error = tr(R.string.ui_khong_oc_uoc_lich_su_giao_dich)
        compose.waitUntil(10000) { compose.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.ui_khong_co_giao_dich)).assertDoesNotExist()
        runBlocking(Dispatchers.IO) { connection.execSQL(schema) }
        compose.onNodeWithText(tr(R.string.retry_action)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.ui_khong_co_giao_dich)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(error).assertDoesNotExist()
    }

    @Test fun dashboardReadFailureCanRetryWithoutChangingMonth() {
        val vm = ViewModelProvider(compose.activity)[LedgerViewModel::class.java]
        val month = vm.month.value
        val connection = app.database.openHelper.writableDatabase
        val schema = runBlocking(Dispatchers.IO) {
            val ddl = connection.query("SELECT sql FROM sqlite_master WHERE name = 'transfer_links'").use {
                assertTrue(it.moveToFirst()); it.getString(0)
            }
            connection.execSQL("DROP TABLE transfer_links")
            ddl
        }
        compose.runOnUiThread { vm.retryData() }
        val error = tr(R.string.ui_khong_tinh_uoc_tong_kiem_tra_du)
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            vm.report.value.error
        }
        compose.onNodeWithTag("dashboard").performScrollToNode(hasText(error))
        compose.onNodeWithText(error).assertIsDisplayed()
        runBlocking(Dispatchers.IO) { connection.execSQL(schema) }
        compose.onNodeWithText(tr(R.string.retry_action)).performClick()
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.onAllNodesWithText(error).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(month,vm.month.value)
    }

    @Test fun catalogReadFailureShowsRetryAndRecoversWhenStorageIsAvailable() {
        openCatalog()
        val database = app.database
        val categorySchema = runBlocking(Dispatchers.IO) {
            val connection = database.openHelper.writableDatabase
            val schema = connection.query("SELECT sql FROM sqlite_master WHERE name = 'categories'").use {
                assertTrue(it.moveToFirst()); it.getString(0)
            }
            connection.execSQL("DROP TABLE categories")
            schema
        }
        compose.runOnUiThread { ViewModelProvider(compose.activity)[LedgerViewModel::class.java].retryCatalog() }
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.catalog_read_error)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.catalog_read_error)).assertIsDisplayed()
        compose.onNodeWithText("Thêm danh mục").assertIsNotEnabled()
        runBlocking(Dispatchers.IO) {
            database.openHelper.writableDatabase.execSQL(categorySchema)
            database.ledgerDao().seedCategories(DefaultCategories.values)
        }
        compose.onNodeWithText(tr(R.string.retry_action)).performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Thêm danh mục") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.catalog_read_error)).assertDoesNotExist()
        compose.onNodeWithText("Ăn uống").assertIsDisplayed()
    }

    @Test fun categoryWriteFailureRetainsDraftAcrossRecreationAndRetrySavesOnce() {
        openCatalog()
        rejectWrites("categories")
        compose.onNodeWithText("Thêm danh mục").performClick()
        compose.onNodeWithText("Tên danh mục").performTextInput("Danh mục thử nghiệm")
        compose.onNodeWithText("Lưu").performClick()
        awaitError()
        compose.onNodeWithText("Danh mục mới").assertIsDisplayed()
        compose.onNodeWithText("Tên danh mục").assertTextContains("Danh mục thử nghiệm")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Tên danh mục").assertTextContains("Danh mục thử nghiệm")
        compose.onNodeWithText(tr(R.string.dialog_save_error)).assertExists()
        allowWrites()
        compose.onNodeWithText("Lưu").performClick()
        awaitClosed("Danh mục mới")
        runBlocking { assertEquals(1,app.ledger.categories.first().count { it.name == "Danh mục thử nghiệm" }) }
    }

    @Test fun ruleWriteFailureRetainsAllFieldsAndRetrySavesOnce() {
        openCatalog()
        rejectWrites("category_rules")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Thêm quy tắc"))
        compose.onNodeWithText("Thêm quy tắc").performClick()
        compose.onNodeWithText("Nội dung mô tả").performTextInput("coffee test")
        compose.onNodeWithText("Danh mục:",substring = true).performClick()
        compose.onAllNodesWithText("Ăn uống").onLast().performClick()
        compose.onNodeWithText(tr(R.string.priority_label)+":",substring = true).performScrollTo().performClick()
        compose.onNodeWithText(tr(R.string.priority_high)).performClick()
        compose.onNodeWithText("Lưu quy tắc").performClick()
        awaitError()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Nội dung mô tả").assertTextContains("coffee test")
        compose.onNodeWithText("Danh mục: Ăn uống").assertExists()
        compose.onNodeWithText(tr(R.string.priority_label)+": "+tr(R.string.priority_high)).assertExists()
        allowWrites()
        compose.onNodeWithText("Lưu quy tắc").performClick()
        awaitClosed("Quy tắc mới")
        runBlocking {
            val rule = app.ledger.rules.first().single()
            assertEquals("coffee test",rule.pattern); assertEquals("FOOD",rule.categoryId); assertEquals(10,rule.priority)
        }
    }

    @Test fun timeZoneSelectionSurvivesRecreationWithoutTyping() {
        compose.onNodeWithText(tr(R.string.ui_cai_at),useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(tr(R.string.ui_mui_gio, ""),substring = true))
        compose.onNodeWithText(tr(R.string.ui_mui_gio, ""),substring = true).performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(0)
        compose.onNodeWithText(tr(R.string.ui_mui_gio_bao_cao)+":",substring = true).performClick()
        compose.onNode(hasText("UTC (UTCZ)")).performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(tr(R.string.ui_mui_gio_bao_cao)+": UTC (UTCZ)").assertExists()
        compose.onNodeWithText(tr(R.string.ui_luu)).performClick()
        awaitClosed(tr(R.string.ui_mui_gio_bao_cao))
        val application = app
        runBlocking { assertEquals("UTC",application.settings.reportingZone.first()) }
    }

    @Test fun transferSelectionWithNoTransactionsPreventsSavingWithoutTyping() {
        compose.onNodeWithText(tr(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.onNodeWithText(tr(R.string.ui_lien_ket_chuyen_noi_bo)).performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(0)
        compose.onNodeWithText(tr(R.string.ui_xac_nhan_so_huu_ca_hai)).assertIsNotEnabled()
        compose.onNodeWithText(tr(R.string.transfer_select_in)).assertIsNotEnabled()
        compose.onNodeWithText(tr(R.string.transfer_select_out)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.transfer_no_matches)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.transfer_no_matches)).assertIsDisplayed()
        runBlocking { assertTrue(app.notifications.transactions.first().isEmpty()) }
    }
}
