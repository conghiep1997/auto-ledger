package com.hipeteam.autoledger

import android.app.LocaleManager
import android.os.LocaleList
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.ui.ledger.CatalogScreen
import com.hipeteam.autoledger.ui.ledger.LedgerViewModel
import com.hipeteam.autoledger.ui.theme.AutoLedgerTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.rules.RuleChain
import java.io.File
import java.time.Instant

/** Only uniquely named synthetic fixtures are modified in the installed app's database. */
@RunWith(AndroidJUnit4::class)
class ProgressReviewUiTest {
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(KeepDeviceAwakeRule()).around(compose)
    private val app get() = compose.activity.application as AutoLedgerApplication
    private val fixtureId = "native-review-${System.nanoTime()}"
    private val fixtureName = "Danh mục thử $fixtureId"
    private val triggerName = "test_review_${System.nanoTime()}"
    private var originalZone: String? = null
    private var originalLocales: LocaleList? = null
    private var isolatedDatabase: AutoLedgerDatabase? = null
    private val isolatedStore = ViewModelStore()

    @Before fun prepare() {
        val application = app
        originalZone = runBlocking { application.settings.reportingZone.first() }
        val manager = application.getSystemService(LocaleManager::class.java)
        originalLocales = manager.applicationLocales
        if(manager.applicationLocales.toLanguageTags() != "vi") {
            compose.runOnUiThread { manager.applicationLocales = LocaleList.forLanguageTags("vi") }
        }
        compose.waitUntil(10000) { composeHierarchyReady {
            compose.onAllNodesWithText("Cài đặt",useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        } }
    }

    @After fun cleanup() {
        val application = app
        runBlocking(Dispatchers.IO) {
            val connection = application.database.openHelper.writableDatabase
            connection.execSQL("DROP TRIGGER IF EXISTS $triggerName")
            connection.execSQL("DELETE FROM category_rules WHERE pattern = ?",arrayOf(fixtureId))
            connection.execSQL("DELETE FROM categories WHERE id = ? OR name = ?",arrayOf(fixtureId,fixtureName))
            connection.execSQL("DELETE FROM transactions WHERE identity = ? OR identity = ?",arrayOf("$fixtureId-debit","$fixtureId-credit"))
            originalZone?.let { zone ->
                if(application.settings.reportingZone.first() != zone) application.settings.setZone(zone)
            }
        }
        compose.runOnUiThread {
            if(isolatedDatabase != null) compose.activity.setContent { }
            isolatedStore.clear()
            originalLocales?.let { locales ->
                val manager = application.getSystemService(LocaleManager::class.java)
                if(manager.applicationLocales.toLanguageTags() != locales.toLanguageTags()) manager.applicationLocales = locales
            }
        }
        isolatedDatabase?.close()
    }

    private fun rejectFixtureWrites(table: String,field: String,value: String) {
        val database = app.database
        val literal = value.replace("'","''")
        runBlocking(Dispatchers.IO) {
            database.openHelper.writableDatabase.execSQL("CREATE TRIGGER $triggerName BEFORE INSERT ON $table WHEN NEW.$field = '$literal' BEGIN SELECT RAISE(ABORT, 'Controlled native test write failure'); END")
        }
    }
    private fun allowFixtureWrites() {
        val database = app.database
        runBlocking(Dispatchers.IO) { database.openHelper.writableDatabase.execSQL("DROP TRIGGER $triggerName") }
    }
    private fun openCatalog() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Danh mục",useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Thêm danh mục") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun awaitError() {
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.dialog_save_error)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.dialog_save_error)).assertIsDisplayed()
    }
    private fun awaitClosed(title: String) {
        compose.waitUntil(10000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun categoryWriteFailureRetainsDraftAcrossRecreationAndRetrySavesOnce() {
        openCatalog()
        rejectFixtureWrites("categories","name",fixtureName)
        compose.onNodeWithText("Thêm danh mục").performClick()
        compose.onNodeWithText("Tên danh mục").performTextInput(fixtureName)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Lưu").performClick()
        awaitError()
        screenshot("progress-category-save-error")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Tên danh mục").assertTextContains(fixtureName)
        compose.onNodeWithText(tr(R.string.dialog_save_error)).assertIsDisplayed()
        allowFixtureWrites()
        compose.onNodeWithText("Lưu").performClick()
        awaitClosed("Danh mục mới")
        val application = app
        runBlocking { assertEquals(1,application.ledger.categories.first().count { it.name == fixtureName }) }
    }

    @Test fun ruleWriteFailureRetainsFieldsAcrossRecreationAndRetrySavesOnce() {
        val application = app
        runBlocking { application.database.ledgerDao().saveCategory(CategoryEntity(fixtureId,fixtureName)) }
        openCatalog()
        rejectFixtureWrites("category_rules","pattern",fixtureId)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Thêm quy tắc"))
        compose.onNodeWithText("Thêm quy tắc").performClick()
        compose.onNodeWithText("Nội dung mô tả").performTextInput(fixtureId)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Danh mục:",substring = true).performClick()
        compose.onNodeWithText(fixtureName).performScrollTo().performClick()
        compose.onNodeWithText(tr(R.string.priority_label)+":",substring = true).performScrollTo().performClick()
        compose.onNodeWithText(tr(R.string.priority_high)).performClick()
        compose.onNodeWithText("Lưu quy tắc").performClick()
        awaitError()
        screenshot("progress-rule-save-error")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Nội dung mô tả").assertTextContains(fixtureId)
        compose.onNodeWithText("Danh mục: $fixtureName").assertExists()
        compose.onNodeWithText(tr(R.string.priority_label)+": "+tr(R.string.priority_high)).assertExists()
        allowFixtureWrites()
        compose.onNodeWithText("Lưu quy tắc").performClick()
        awaitClosed("Quy tắc mới")
        runBlocking {
            val rule = application.ledger.rules.first().single { it.pattern == fixtureId }
            assertEquals(fixtureId,rule.categoryId); assertEquals(10,rule.priority)
        }
    }

    @Test fun timeZoneSelectionSurvivesRecreationWithoutTyping() {
        compose.onNodeWithText(tr(R.string.ui_cai_at),useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(tr(R.string.ui_mui_gio, ""),substring = true))
        compose.onNodeWithText(tr(R.string.ui_mui_gio, ""),substring = true).performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(0)
        compose.onNodeWithText(tr(R.string.ui_mui_gio_bao_cao)+":",substring = true).performClick()
        compose.onNodeWithText("UTC (UTCZ)",substring = true).performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(tr(R.string.ui_mui_gio_bao_cao)+": UTC (UTCZ)").assertExists()
        compose.onNodeWithText(tr(R.string.ui_luu)).performClick()
        awaitClosed(tr(R.string.ui_mui_gio_bao_cao))
        val application = app
        runBlocking { assertEquals("UTC",application.settings.reportingZone.first()) }
    }

    @Test fun transferSelectionRetainsDraftAfterWriteFailureAndLinksOnRetry() {
        val application = app
        val ids = runBlocking {
            val now = Instant.now()
            fun row(direction: Direction,identity: String) = TransactionEntity.from(Transaction(
                source = TransactionSource.TPBANK,accountType = AccountType.BANK_ACCOUNT,accountIdentifier = "synthetic-test-account",
                transactionTime = now,direction = direction,amount = 10000L,description = fixtureId,
                rawText = "Synthetic native test",parserVersion = 1,createdAt = now),identity)
            val dao = application.database.ledgerDao()
            dao.insertTransaction(row(Direction.DEBIT,"$fixtureId-debit")) to
                dao.insertTransaction(row(Direction.CREDIT,"$fixtureId-credit"))
        }
        rejectFixtureWrites("transfer_links","transactionId",ids.first.toString())
        compose.onNodeWithText(tr(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(tr(R.string.ui_lien_ket_chuyen_noi_bo)))
        compose.onNodeWithText(tr(R.string.ui_lien_ket_chuyen_noi_bo)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.transfer_select_out)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(0)
        compose.onNodeWithText(tr(R.string.transfer_select_out)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("#${ids.first}",substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("#${ids.first}",substring = true).performClick()
        compose.onNodeWithText(tr(R.string.transfer_select_in)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("#${ids.second}",substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("#${ids.second}",substring = true).performClick()
        compose.onNodeWithText(tr(R.string.ui_xac_nhan_so_huu_ca_hai)).performClick()
        awaitError()
        screenshot("selection-transfer-retry")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("#${ids.first}",substring = true).assertExists()
        compose.onNodeWithText("#${ids.second}",substring = true).assertExists()
        allowFixtureWrites()
        compose.onNodeWithText(tr(R.string.ui_xac_nhan_so_huu_ca_hai)).performClick()
        awaitClosed("Chuyển giữa tài khoản của bạn")
        runBlocking {
            val first = requireNotNull(application.database.ledgerDao().membership(ids.first))
            val second = requireNotNull(application.database.ledgerDao().membership(ids.second))
            assertEquals(first.pairId,second.pairId); assertEquals("INTERNAL_TRANSFER",first.kind)
        }
    }

    @Test fun historyDatePresetsAndCalendarNeedNoDateTyping() {
        compose.onNodeWithText(tr(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        // The installed app can have persisted account/date filters from earlier flows.
        compose.onNode(hasText(tr(R.string.history_show_filters,0).substringBefore("0"),substring = true) and hasClickAction()).performClick()
        compose.onNodeWithText(tr(R.string.ui_khoang_ngay)).performScrollTo().performClick()
        compose.onNodeWithText(tr(R.string.period_today)).performScrollTo().performClick()
        val vm = ViewModelProvider(compose.activity)[LedgerViewModel::class.java]
        val date = java.time.LocalDate.now(java.time.ZoneId.of(vm.zone.value))
        val start = date.atStartOfDay(java.time.ZoneId.of(vm.zone.value)).toInstant().toEpochMilli()
        assertEquals(start,vm.filter.value.start)
        compose.onNodeWithText(tr(R.string.date_from)+":",substring = true).performScrollTo().performClick()
        Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withClassName(org.hamcrest.Matchers.equalTo(android.widget.DatePicker::class.java.name)))
            .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()))
        Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1)).perform(androidx.test.espresso.action.ViewActions.click())
        screenshot("selection-history-dates")
        Espresso.pressBack()
        compose.onNodeWithText(tr(R.string.clear_filters)).performScrollTo().performClick()
        assertEquals(HistoryFilter(),vm.filter.value)
    }

    @Test fun ruleTemplateCanBeSavedAndEditedWithoutTyping() {
        val application = app
        val database = Room.inMemoryDatabaseBuilder(application,AutoLedgerDatabase::class.java).build()
        isolatedDatabase = database
        runBlocking { database.ledgerDao().seedCategories(DefaultCategories.values) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LedgerViewModel(LedgerRepository(database,application.cacheDir),NotificationRepository(database),application.settings) as T
        }
        val vm = ViewModelProvider(isolatedStore,factory)[LedgerViewModel::class.java]
        compose.runOnUiThread { compose.activity.setContent { AutoLedgerTheme { Surface(Modifier.fillMaxSize().systemBarsPadding()) { CatalogScreen(vm) } } } }
        compose.waitUntil(10000) { compose.onAllNodes(hasText(tr(R.string.ui_them_danh_muc)) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(tr(R.string.ui_them_quy_tac)))
        compose.onNodeWithText(tr(R.string.ui_them_quy_tac)).performClick()
        compose.onNodeWithText(tr(R.string.rule_template)+":",substring = true).performClick()
        compose.onNodeWithText(tr(R.string.template_coffee)).performClick()
        compose.onNodeWithText(tr(R.string.ui_luu_quy_tac)).performClick()
        awaitClosed(tr(R.string.ui_quy_tac_moi))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(tr(R.string.edit_rule)))
        compose.onNodeWithText(tr(R.string.edit_rule)).performClick()
        compose.onNodeWithText(tr(R.string.priority_label)+":",substring = true).performScrollTo().performClick()
        compose.onNodeWithText(tr(R.string.priority_high)).performClick()
        screenshot("selection-rule-template")
        compose.onNodeWithText(tr(R.string.ui_luu_quy_tac)).performClick()
        compose.waitUntil(10000) { !vm.busy.value && vm.dialogSave.value.status != com.hipeteam.autoledger.ui.ledger.DialogSaveStatus.SAVING }
        runBlocking {
            val saved = database.ledgerDao().observeRules().first().single()
            assertEquals("cafe",saved.pattern); assertEquals("FOOD",saved.categoryId); assertEquals(10,saved.priority)
        }
    }

    @Test fun isolatedCatalogReadFailureRecoversThroughTheRetryButton() {
        val application = app
        val database = Room.inMemoryDatabaseBuilder(application,AutoLedgerDatabase::class.java).build()
        isolatedDatabase = database
        runBlocking { database.ledgerDao().seedCategories(DefaultCategories.values) }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LedgerViewModel(LedgerRepository(database,application.cacheDir),NotificationRepository(database),application.settings) as T
        }
        val vm = ViewModelProvider(isolatedStore,factory)[LedgerViewModel::class.java]
        compose.runOnUiThread {
            compose.activity.setContent {
                AutoLedgerTheme { Surface(Modifier.fillMaxSize().systemBarsPadding()) { CatalogScreen(vm) } }
            }
        }
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Thêm danh mục") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val schema = runBlocking(Dispatchers.IO) {
            val connection = database.openHelper.writableDatabase
            val sql = connection.query("SELECT sql FROM sqlite_master WHERE name = 'categories'").use {
                assertTrue(it.moveToFirst()); it.getString(0)
            }
            connection.execSQL("DROP TABLE categories")
            sql
        }
        compose.runOnUiThread { vm.retryCatalog() }
        compose.waitUntil(10000) { compose.onAllNodesWithText(tr(R.string.catalog_read_error)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.catalog_read_error)).assertIsDisplayed()
        compose.onNodeWithText("Thêm danh mục").assertIsNotEnabled()
        screenshot("progress-catalog-read-error")
        runBlocking(Dispatchers.IO) {
            database.openHelper.writableDatabase.execSQL(schema)
            database.ledgerDao().seedCategories(DefaultCategories.values)
        }
        compose.onNodeWithText(tr(R.string.retry_action)).performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Thêm danh mục") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(tr(R.string.catalog_read_error)).assertDoesNotExist()
        compose.onNodeWithText("Ăn uống").assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val file = File(app.getExternalFilesDir(null),"device-acceptance/$name.png")
        file.parentFile?.mkdirs()
        var bitmap: android.graphics.Bitmap? = null
        repeat(5) {
            if(bitmap == null) {
                android.os.SystemClock.sleep(400)
                bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            }
        }
        val captured = requireNotNull(bitmap)
        try { file.outputStream().use { captured.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) } }
        finally { captured.recycle() }
    }
}
