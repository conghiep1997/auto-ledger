package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import java.io.File
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import com.hipeteam.autoledger.data.db.CategoryTotal
import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.transaction.model.AccountingTotals
import com.hipeteam.autoledger.ui.ledger.CategoryChart
import com.hipeteam.autoledger.ui.theme.AutoLedgerTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LedgerUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var originalSelection: com.hipeteam.autoledger.settings.LedgerSelection
    private var originalHidden = true
    @Before fun showAmountsForExistingContentTests() {
        val settings = (compose.activity.application as AutoLedgerApplication).settings
        runBlocking {
            originalSelection = settings.ledgerSelection.first()
            originalHidden = settings.amountsHidden.first()
            settings.setAmountsHidden(false)
        }
    }
    @Test fun savedMessageDisappearsWithoutManualDismissal() {
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
        val saved = compose.activity.getString(R.string.ui_a_luu)
        compose.runOnUiThread { vm.category(null,"Auto dismiss sample") }
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.onAllNodesWithText(saved).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            vm.message.value == null && compose.onAllNodesWithText(saved).fetchSemanticsNodes().isEmpty()
        }
    }
    @Test fun hiddenAmountsProtectHistoryAndReviewPreviewsAndCanBeRevealed() {
        val app = compose.activity.application as AutoLedgerApplication
        val title = "Balance 987654321"
        val preview = "Unsupported payment +543210 balance 987654321"
        runBlocking {
            app.database.ledgerDao().seedCategories(DefaultCategories.values)
            app.ledger.createManual(java.util.UUID.randomUUID().toString(),com.hipeteam.autoledger.data.repository.ManualEntry("EXPENSE","DEBIT",543210,"OTHER",preview))
            app.notifications.ingest(com.hipeteam.autoledger.notification.NotificationInput("test.vib","privacy-review",7,java.time.Instant.now(),
                com.hipeteam.autoledger.source.TransactionSource.VIB,title = title,text = preview))
            app.settings.setAmountsHidden(true)
        }
        compose.runOnUiThread {
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
                .setFilter(com.hipeteam.autoledger.data.repository.HistoryFilter())
        }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
                .historyReadState.value.values.any { it.amount == 543210L }
        }
        compose.onNodeWithTag("history-list").performScrollToNode(hasText("••••••"))
        compose.onAllNodesWithText(com.hipeteam.autoledger.ui.ledger.money(543210),substring = true).assertCountEquals(0)
        compose.onNodeWithText(preview).assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.amounts_show)).performClick()
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.onAllNodesWithText(preview).fetchSemanticsNodes().isNotEmpty()
        }
        runBlocking { app.settings.setAmountsHidden(true) }
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java].amountsHidden.value
        }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.visual_review_action)).performClick()
        val capture = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.transactions.IngestionViewModel::class.java]
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            capture.amountsHidden.value && capture.reviewReadState.value.values.any { it.title == title }
        }
        compose.onNodeWithTag("notification-review-list").performScrollToNode(hasText(compose.activity.getString(R.string.review_hidden_preview)))
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithText(preview).assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.onAllNodesWithTag("notification-review-list").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("notification-review-list").performScrollToNode(hasText(compose.activity.getString(R.string.review_hidden_preview)))
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithText(preview).assertDoesNotExist()
    }
    @Test fun uncategorizedTogglePreservesOtherHistoryFilters() {
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
        val original = com.hipeteam.autoledger.data.repository.HistoryFilter(source = "VIB",search = "keep search",account = "test account",start = 1,end = 100000,type = "EXPENSE",status = "IGNORED",page = 2)
        compose.runOnUiThread { vm.setFilter(original) }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.ui_chua_phan_loai)).performClick()
        Assert.assertEquals(original.copy(category = "__UNCATEGORIZED__",page = 0),vm.filter.value)
        compose.onNodeWithText(compose.activity.getString(R.string.ui_chua_phan_loai)).performClick()
        Assert.assertEquals(original.copy(page = 0),vm.filter.value)
    }
    @Test fun emptyReviewDoesNotClaimCaptureCompleteWithoutAccess() {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.visual_review_action)).performClick()
        compose.onNodeWithTag("capture-access-reminder").assertIsDisplayed()
        compose.onNodeWithTag("notification-review-list").performScrollToNode(hasText(compose.activity.getString(R.string.review_capture_incomplete)))
        compose.onNodeWithText(compose.activity.getString(R.string.ui_a_kiem_tra_het_trang_nay)).assertDoesNotExist()
    }
    @Test fun homeShowsNotificationAccessActionWithoutOpeningSettings() {
        compose.onNodeWithTag("dashboard").performScrollToNode(hasTestTag("capture-access-reminder"))
        compose.onNodeWithTag("capture-access-reminder").assertIsDisplayed()
        compose.onNodeWithTag("capture-access-action").assertIsDisplayed()
    }

    @Test fun accessReminderRefreshesAfterAndroidSettingsAndUsesCorrectAction() {
        var granted = false
        val connected = androidx.compose.runtime.mutableStateOf(false)
        var permissionClicks = 0
        var healthClicks = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                AutoLedgerTheme {
                    val access = com.hipeteam.autoledger.ui.transactions.rememberNotificationAccess { granted }
                    com.hipeteam.autoledger.ui.transactions.CaptureAccessReminder(access,connected.value,
                        { permissionClicks++ },{ healthClicks++ })
                }
            }
        }
        compose.onNodeWithTag("capture-access-action").performClick()
        Assert.assertEquals(1,permissionClicks)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        granted = true
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.onNodeWithTag("capture-access-action").performClick()
        Assert.assertEquals(1,healthClicks)
        compose.runOnUiThread { connected.value = true }
        compose.onNodeWithTag("capture-access-reminder").assertDoesNotExist()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        granted = false
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.onNodeWithTag("capture-access-reminder").assertIsDisplayed()
        compose.onNodeWithTag("capture-access-action").performClick()
        Assert.assertEquals(2,permissionClicks)
    }
    @Test fun monthAndFiltersRestoreAfterActivityRecreation() {
        val app = compose.activity.application as AutoLedgerApplication
        lateinit var expectedMonth: java.time.YearMonth
        val selected = com.hipeteam.autoledger.data.repository.HistoryFilter(source="TPBANK",search="synthetic persisted search",page=2)
        compose.runOnUiThread {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
            vm.shiftMonth(-2); vm.setFilter(selected); expectedMonth=vm.month.value
        }
        val saved = java.util.concurrent.atomic.AtomicReference<com.hipeteam.autoledger.settings.LedgerSelection>()
        val collector = app.appScope.launch { app.settings.ledgerSelection.collect { saved.set(it) } }
        try {
            compose.waitForIdle()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            compose.waitUntil(10000) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                saved.get()?.let { it.month==expectedMonth.toString() && it.filter==selected } == true
            }
        } finally { collector.cancel() }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
            vm.month.value==expectedMonth && vm.filter.value==selected
        }
    }
    @After fun close() {
        val app = compose.activity.application as AutoLedgerApplication
        compose.activityRule.scenario.close()
        app.appScope.cancel()
        runBlocking {
            app.settings.saveLedgerSelection(originalSelection)
            app.settings.setAmountsHidden(originalHidden)
        }
        app.database.close()
    }
    @Test fun checkboxLabelTogglesOnceAndRespectsDisabledState() {
        compose.runOnUiThread {
            compose.activity.setContent {
                var checked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                AutoLedgerTheme {
                    Column {
                        com.hipeteam.autoledger.ui.ledger.LabeledCheckbox("Enabled option",checked) { checked = it }
                        com.hipeteam.autoledger.ui.ledger.LabeledCheckbox("Disabled option",false,enabled = false) { error("Disabled option changed") }
                    }
                }
            }
        }
        compose.onNodeWithText("Enabled option").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("Enabled option").performClick().assertIsOff()
        compose.onNodeWithText("Disabled option").assertIsNotEnabled().assertIsOff()
    }

    @Test fun radioLabelExposesSelectionAndChangesChoice() {
        compose.runOnUiThread {
            compose.activity.setContent {
                var second by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                AutoLedgerTheme {
                    Column {
                        com.hipeteam.autoledger.ui.ledger.LabeledRadio("First option",!second) { second = false }
                        com.hipeteam.autoledger.ui.ledger.LabeledRadio("Second option",second) { second = true }
                    }
                }
            }
        }
        compose.onNodeWithText("First option").assertIsSelected()
        compose.onNodeWithText("Second option").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithText("First option").assertIsNotSelected()
    }

    @Test fun dashboardAndNavigationRender() {
        compose.onNodeWithText("Dòng tiền ròng").assertDoesNotExist()
        compose.onNodeWithText("Thu nhập").assertIsDisplayed()
        compose.onAllNodesWithText("Chi tiêu").onFirst().assertIsDisplayed()
        screenshot("dashboard")
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.onNodeWithText("Lịch sử giao dịch").assertIsDisplayed()
        screenshot("history")
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Danh mục",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Danh mục & quy tắc").assertIsDisplayed()
        screenshot("categories")
    }
    @Test fun dashboardHistoryShowsAllRecentTransactionsAndFiltersCanExpand() {
        compose.runOnUiThread {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
            vm.shiftMonth(-2)
            vm.setFilter(com.hipeteam.autoledger.data.repository.HistoryFilter(search = "old search",source = "VIB",page = 3))
        }
        compose.onNodeWithTag("dashboard").performScrollToNode(hasText(com.hipeteam.autoledger.i18n.tr(R.string.ui_xem_tat_ca)))
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.ui_xem_tat_ca)).performClick()
        compose.runOnUiThread {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
            Assert.assertEquals(com.hipeteam.autoledger.data.repository.HistoryFilter(status = "ACTIVE"),vm.filter.value)
        }
        compose.onNodeWithText("Bộ lọc (1) ▾").performClick()
        compose.onNodeWithText("Thu gọn bộ lọc (1) ▴").assertIsDisplayed().performClick()
        compose.onNodeWithText("Xóa bộ lọc").performClick()
        compose.onNodeWithText("Bộ lọc (0) ▾").assertIsDisplayed()
    }
    @Test fun standaloneDraftSurvivesRecreationAndSavesWithoutNotification() {
        compose.onNodeWithText("Tổng quan",useUnmergedTree = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Thêm thu chi").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Thêm thu chi").performClick()
        compose.onNodeWithText("Lưu giao dịch").assertIsNotEnabled()
        compose.onNodeWithText("Số tiền nhập tay (VND)").performTextInput("25000")
        compose.onNodeWithText(compose.activity.getString(com.hipeteam.autoledger.R.string.manual_optional_details)).performScrollTo().performClick()
        compose.onNodeWithText("Ghi chú (không bắt buộc)").performScrollTo().performTextInput("Cash test")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Cash test").assertExists()
        compose.onNodeWithText("Lưu giao dịch").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Lưu giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val rows = app.database.ledgerDao().exportBatch(0,Long.MAX_VALUE,Long.MIN_VALUE,Long.MAX_VALUE)
            Assert.assertEquals(1,rows.size)
            Assert.assertEquals(25000L,rows.single().amount)
            Assert.assertEquals("Cash test",rows.single().description)
            Assert.assertTrue(app.database.ledgerDao().evidenceRecords(rows.single().id).isEmpty())
        }
    }
    @Test fun staleSavedMonthDefaultsToCurrentMonthOnColdStart() {
        val app = compose.activity.application as AutoLedgerApplication
        val currentZone = java.time.ZoneId.of("Asia/Ho_Chi_Minh")
        val currentMonth = java.time.YearMonth.now(currentZone)
        kotlinx.coroutines.runBlocking {
            val pastSelection = com.hipeteam.autoledger.settings.LedgerSelection(
                month = "2026-10",
                period = "MONTH",
                anchor = "2026-10-01",
                savedAt = System.currentTimeMillis() - 86400_000L
            )
            app.settings.saveLedgerSelection(pastSelection)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
            vm.month.value == currentMonth && vm.range.value.date == java.time.LocalDate.now(currentZone)
        }
    }

    @Test fun salaryIncomeWithChuyenLuongIsIgnoredAndExcludedFromReportIncome() {
        val app = compose.activity.application as AutoLedgerApplication
                val salaryRaw = """(TPBank): 03/11/26;07:30
TK: 00012345678
PS: +25,000,000VND
SD: 30,000,000VND
SD KHA DUNG: 30,000,000VND
ND: CTY ABC CHUYEN LUONG THANG 10
SO GD: FT263080001"""
        val input = com.hipeteam.autoledger.notification.NotificationInput("test.tpbank","salary-key",1,java.time.Instant.now(),
            com.hipeteam.autoledger.source.TransactionSource.TPBANK,title = "TPBank",text = salaryRaw)
        kotlinx.coroutines.runBlocking {
            app.notifications.clearAll()
            app.notifications.ingest(input)
        }
        compose.waitUntil(10000) {
            val transactions = runBlocking { app.database.ledgerDao().observeTransactions(10).first() }
            transactions.isNotEmpty()
        }
        val transactions = runBlocking { app.database.ledgerDao().observeTransactions(10).first() }
        val salaryTx = transactions.first { it.description?.contains("CHUYEN LUONG") == true }
        Assert.assertEquals("IGNORED", salaryTx.status)
        Assert.assertEquals("SALARY", salaryTx.category)
        val bounds = com.hipeteam.autoledger.ui.ledger.LedgerViewModel.bounds(java.time.YearMonth.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")),java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
        val totals = runBlocking { app.database.ledgerDao().monthTotals(bounds.first, bounds.second).first() }
        val incomeTotal = totals.firstOrNull { it.type == "INCOME" }?.total ?: 0L
        Assert.assertEquals(0L, incomeTotal)
    }

    @Test fun monthCalendarChartRendersDaysAndSelectsDayToViewTransactions() {
        val date = java.time.LocalDate.of(2026, 11, 3)
        val zone = "Asia/Ho_Chi_Minh"
        val startMilli = date.atStartOfDay(java.time.ZoneId.of(zone)).toInstant().toEpochMilli()
        val endMilli = date.plusDays(1).atStartOfDay(java.time.ZoneId.of(zone)).toInstant().toEpochMilli()
        val points = listOf(
            com.hipeteam.autoledger.data.repository.ChartPoint(
                interval = com.hipeteam.autoledger.data.repository.TimeBucket(startMilli, endMilli),
                income = 150_000L,
                expense = 75_000L
            )
        )
        var openedBucket: com.hipeteam.autoledger.data.repository.TimeBucket? = null
        var openedType: String? = null
        var toggled = false

        compose.activity.runOnUiThread {
            compose.activity.setContent {
                AutoLedgerTheme {
                    androidx.compose.foundation.layout.Column {
                        com.hipeteam.autoledger.ui.ledger.MonthCalendarChart(
                            points = points,
                            date = date,
                            zone = zone,
                            compact = true,
                            onHistory = { bucket, type ->
                                openedBucket = bucket
                                openedType = type
                            },
                            onToggleView = { toggled = true }
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("month-calendar-chart").assertIsDisplayed()
        compose.onNodeWithTag("calendar-day-3").assertIsDisplayed().performClick()
        compose.onNodeWithText("-75k").assertIsDisplayed()
        compose.onNodeWithText("+150k").assertIsDisplayed()
        compose.onNodeWithText("Xem khoản chi").performClick()
        Assert.assertEquals(startMilli, openedBucket?.start)
        Assert.assertEquals("EXPENSE", openedType)

        compose.onNodeWithTag("trend-toggle-view").performClick()
        Assert.assertTrue(toggled)
    }

    @Test fun dashboardMonthShowsCalendarAndAllowsTogglingToBarChart() {
        compose.onNodeWithText("Tổng quan", useUnmergedTree = true).performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithTag("month-calendar-chart").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("month-calendar-chart").assertIsDisplayed()
        compose.onNodeWithTag("trend-toggle-view").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithTag("trend-empty-plot").fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodesWithTag("trend-data-plot").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("trend-toggle-view").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithTag("month-calendar-chart").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("month-calendar-chart").assertIsDisplayed()
    }

    @Test fun hiddenDashboardHasNoAmountsOrChartAndPreferencePersists() {
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking { app.settings.setAmountsHidden(false) }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Ẩn số tiền").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Ẩn số tiền").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Hiện số tiền").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Hiện số tiền").assertIsDisplayed()
        compose.onAllNodesWithText("0 đ").assertCountEquals(0)
        compose.onNodeWithText("Phân bổ theo danh mục").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithContentDescription("Hiện số tiền").assertExists()
        compose.onNodeWithContentDescription("Hiện số tiền").performClick()
    }
    @Test fun categoryDialogCanBeCancelled() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Danh mục",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Thêm danh mục").assertIsDisplayed()
        compose.onNodeWithText("Thêm danh mục").performClick()
        compose.onNodeWithText("Danh mục mới").assertIsDisplayed()
        compose.onNodeWithText("Tên danh mục").performTextInput("Test custom")
        compose.onNodeWithContentDescription(com.hipeteam.autoledger.i18n.tr(R.string.ui_huy)).performClick()
        compose.onNodeWithText("Danh mục mới").assertDoesNotExist()
    }
    @Test fun categoryChartShowsSharesAndKeepsRefundsSeparate() {
        compose.runOnUiThread {
            compose.activity.setContent {
                AutoLedgerTheme {
                    Column {
                        CategoryChart(listOf(CategoryTotal("FOOD","EXPENSE",750000L),
                            CategoryTotal("SHOPPING","EXPENSE",250000L),CategoryTotal("FOOD","REFUND",50000L)),
                            DefaultCategories.values,AccountingTotals.fromTotals(listOf(
                                com.hipeteam.autoledger.transaction.model.TypeTotal("EXPENSE",1000000L),
                                com.hipeteam.autoledger.transaction.model.TypeTotal("REFUND",50000L))))
                    }
                }
            }
        }
        compose.onNodeWithText("75,0%").assertIsDisplayed()
        compose.onNodeWithText("25,0%").assertIsDisplayed()
        compose.onNodeWithText("1.000.000 đ").assertIsDisplayed()
        screenshot("category-chart")
        compose.onNodeWithText(DefaultCategories.values.single { it.id == "FOOD" }.name).performClick()
        compose.onAllNodesWithText("750.000 đ").assertCountEquals(2)
        compose.onNodeWithText("Hoàn tiền").performClick()
        compose.onNodeWithText("Tổng hoàn tiền").assertIsDisplayed()
        compose.onNodeWithText("100,0%").assertIsDisplayed()
        compose.onNodeWithText("250.000 đ").assertDoesNotExist()
        screenshot("refund-chart")
    }
    @Test fun settingsAndSourceSetupAreReachable() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Thiết lập nguồn / xem mẫu"))
        compose.onNodeWithText("Thiết lập nguồn / xem mẫu").assertIsDisplayed()
        screenshot("settings")
        compose.onNodeWithText("Thiết lập nguồn / xem mẫu").performClick()
        compose.onNodeWithTag("screen-title").assertIsDisplayed().assertTextEquals(com.hipeteam.autoledger.i18n.tr(R.string.source_manager_title))
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        screenshot("sources")
    }
    @Test fun importedMoMoCanBeEditedAndIgnoredWithoutChangingAmount() {
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            app.notifications.clearAll()
            app.settings.setPackage(com.hipeteam.autoledger.source.TransactionSource.MOMO,com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME)
            val legacy = com.hipeteam.autoledger.notification.NotificationInput(
                com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,"ui-sample",1,java.time.Instant.parse("2026-10-02T07:00:00Z"),
                com.hipeteam.autoledger.source.TransactionSource.MOMO,
                title = "Nhận tiền chuyển khoản vào Túi Thần Tài",
                text = "Bạn đã nhận 10.000đ vào Túi Thần Tài bằng phương thức chuyển khoản từ ngân hàng.")
            app.database.ledgerDao().insertRaw(com.hipeteam.autoledger.data.db.RawNotificationEntity(
                deliveryIdentity = com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(legacy),
                packageName = legacy.packageName,notificationKey = legacy.notificationKey,postTime = legacy.postTime,
                receivedAt = legacy.receivedAt.toEpochMilli(),source = legacy.source.name,title = legacy.title,text = legacy.text,
                bigText = null,subText = null,textLines = "",groupKey = null,groupSummary = false,rawText = legacy.rawText))
            app.notifications.resumePending()

        }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText("+10.000 đ").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("+10.000 đ").assertIsDisplayed()
        screenshot("history-with-sample")
        compose.onNodeWithText("+10.000 đ").performClick()
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_edit_note)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_edit_note)).performScrollTo().performClick()
        compose.onNodeWithText("Mô tả").performScrollTo().performTextClearance()
        compose.onNodeWithText("Mô tả").performTextInput("Edited sample")
        compose.onNodeWithText("Bỏ qua trong báo cáo").assertIsOff().performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Lưu thay đổi").performClick()
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText("Đã bỏ qua").fetchSemanticsNodes().isNotEmpty() }
        runBlocking {
            val rows = app.database.ledgerDao().exportBatch(0,Long.MAX_VALUE,Long.MIN_VALUE,Long.MAX_VALUE)
            Assert.assertEquals(1,rows.size)
            Assert.assertEquals(10000L,rows.single().amount)
            Assert.assertEquals("IGNORED",rows.single().status)
            Assert.assertEquals("Edited sample",rows.single().description)
        }
    }
    private fun unclearNotification(text: String = "Thanh toán 50,00 VND cho CỬA HÀNG MẪU"): com.hipeteam.autoledger.notification.NotificationInput {
        val app = compose.activity.application as AutoLedgerApplication
        val sample = com.hipeteam.autoledger.notification.NotificationInput(
            com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,"review-ui-sample",2L,java.time.Instant.now(),
            com.hipeteam.autoledger.source.TransactionSource.MOMO,title = "Mẫu thử nghiệm cần xác nhận",
            text = text)
        runBlocking { app.notifications.clearAll(); app.notifications.ingest(sample) }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Cần kiểm tra (1)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cần kiểm tra (1)").performClick()
        screenshot("notification-review")
        compose.onNodeWithText("Mẫu thử nghiệm cần xác nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isNotEmpty() }
        return sample
    }
    @Test fun unclearNotificationRequiresExplicitTypeAndAmountThenUsesChosenCategory() {
        val sample = unclearNotification()
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsNotEnabled()
        compose.onNodeWithText("Loại giao dịch:",substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Chi tiêu").performClick()
        compose.onNodeWithText("Số tiền (VND)").performScrollTo().performTextInput("0")
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsNotEnabled()
        compose.onNodeWithText("Số tiền (VND)").performTextClearance()
        compose.onNodeWithText("Số tiền (VND)").performTextInput("50.000")
        compose.onNodeWithText("Khác",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_extra_details)).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_add_note)).performScrollTo().performClick()
        compose.onNodeWithText("Danh mục:",substring = true).performScrollTo().performClick()
        compose.onAllNodesWithText("Ăn uống").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performScrollTo().performTextInput("Bữa trưa")
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val raw = app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample))!!
            val transaction = app.database.ledgerDao().linkedTransaction(raw.id)!!
            Assert.assertEquals(50000L,transaction.amount)
            Assert.assertEquals("EXPENSE",transaction.effectiveType())
            Assert.assertEquals("FOOD",transaction.categoryOverride)
            Assert.assertEquals("Bữa trưa",transaction.description)
            Assert.assertEquals("MANUAL",transaction.entryOrigin)
            app.notifications.reprocess()
            Assert.assertEquals(transaction.id,app.database.ledgerDao().linkedTransaction(raw.id)?.id)
        }
    }
    @Test fun unclearNotificationCanBeDeferredDismissedAndRestoredWithoutBooking() {
        unclearNotification()
        compose.onNodeWithText("Để sau").performClick()
        compose.onNodeWithText("Mẫu thử nghiệm cần xác nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Không phải giao dịch / bỏ qua",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận bỏ qua").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Đã bỏ qua").performClick()
        compose.onNodeWithText("Mẫu thử nghiệm cần xác nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Khôi phục để kiểm tra").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Khôi phục để kiểm tra").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Thông báo đã bỏ qua").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            Assert.assertEquals(1,app.notifications.reviewCount.first())
            Assert.assertTrue(app.notifications.transactions.first().isEmpty())
        }
    }
    @Test fun suggestionAndPurposePresetRequireConfirmationAndKeepEnteredAmount() {
        val sample = unclearNotification("Thanh toán 50.000 VND tại cafe thử nghiệm")
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking { Assert.assertTrue(app.notifications.transactions.first().isEmpty()) }
        compose.onNodeWithText("Sửa số tiền").performScrollTo().performClick()
        compose.onNodeWithText("Số tiền (VND)").performTextClearance()
        compose.onNodeWithText("Số tiền (VND)").performTextInput("60000")
        compose.onNodeWithText("Di chuyển").performScrollTo().performClick()
        compose.onNodeWithText("Số tiền (VND)").assertTextContains("60000")
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
        compose.onNodeWithText("Khác",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_extra_details)).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_add_note)).performScrollTo().performClick()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performTextClearance()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performTextInput("Ghi chú tự nhập")
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Ghi chú đã giữ: Ghi chú tự nhập").assertExists()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Ghi chú đã giữ: Ghi chú tự nhập").performScrollTo().assertExists()
        compose.onNodeWithText("Số tiền (VND)").performScrollTo().assertTextContains("60000")
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        runBlocking {
            val raw = app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample))!!
            val t = app.database.ledgerDao().linkedTransaction(raw.id)!!
            Assert.assertEquals(60000L,t.amount); Assert.assertEquals("EXPENSE",t.effectiveType())
            Assert.assertEquals("FOOD",t.categoryOverride); Assert.assertEquals("Ghi chú tự nhập",t.description)
        }
    }
    @Test fun amountAndPurposeOptionsBookWithoutOpeningAnyTextField() {
        val sample = unclearNotification("Thanh toán 50.000 VND tại cafe thử nghiệm")
        compose.onNodeWithText("Số tiền (VND)").assertExists()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Ăn uống").assertIsSelected()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        screenshot("option-first-review")
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val raw = requireNotNull(app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample)))
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(raw.id))
            Assert.assertEquals(50000L,saved.amount); Assert.assertEquals("FOOD",saved.categoryOverride)
            Assert.assertEquals("Ăn uống",saved.description)
        }
    }
    @Test fun incomeAndRefundUseTheirOwnOptionsAndKeepTheChosenAmount() {
        val sample = unclearNotification("Thanh toán 50.000 VND tại cafe thử nghiệm")
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Loại giao dịch:",substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Thu nhập").performClick()
        compose.onNodeWithText("Ăn uống").assertDoesNotExist()
        compose.onNodeWithText("Lương").performScrollTo().performClick()
        compose.onNodeWithText("Lương").assertIsSelected()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Loại giao dịch:",substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Hoàn tiền").performClick()
        compose.onNodeWithText("Lương").assertDoesNotExist()
        compose.onNodeWithText("Hóa đơn").performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val raw = requireNotNull(app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample)))
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(raw.id))
            Assert.assertEquals(50000L,saved.amount); Assert.assertEquals("REFUND",saved.effectiveType())
            Assert.assertEquals("BILLS",saved.categoryOverride)
        }
    }
    @Test fun savedReviewDraftRestoresWithANewViewModelAndComposition() {
        val sample = unclearNotification()
        val app = compose.activity.application as AutoLedgerApplication
        val id = runBlocking { app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample))!!.id }
        compose.onNodeWithText("Ăn uống").performScrollTo().performClick()
        compose.onNodeWithText("Số tiền (VND)").performScrollTo().performTextInput("12345")
        compose.onNodeWithText("Khác",useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_extra_details)).performScrollTo().performClick()
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.tr(R.string.option_add_note)).performScrollTo().performClick()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performScrollTo().performTextClearance()
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performTextInput("Bản nháp cần giữ")
        compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertTextContains("Bản nháp cần giữ")
        compose.waitForIdle()
        lateinit var restored: com.hipeteam.autoledger.ui.transactions.IngestionViewModel
        val store = androidx.lifecycle.ViewModelStore()
        compose.runOnIdle {
            val existing = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.transactions.IngestionViewModel::class.java]
            Assert.assertEquals("Bản nháp cần giữ",existing.reviewDraft?.getString("description"))
            val state = androidx.lifecycle.SavedStateHandle(mapOf("reviewId" to id,"reviewDraft" to android.os.Bundle(requireNotNull(existing.reviewDraft))))
            restored = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,state)
            store.put("restored",restored)
        }
        try {
            compose.waitUntil(10000) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                restored.review.value != null
            }
            val review = requireNotNull(restored.review.value)
            val draft = restored.reviewDraft
            Assert.assertEquals("Bản nháp cần giữ",draft?.getString("description"))
            compose.runOnUiThread { compose.activity.setContent { androidx.compose.material3.Text("Fresh composition") } }
            compose.waitForIdle()
            compose.runOnUiThread {
                compose.activity.setContent { AutoLedgerTheme {
                    com.hipeteam.autoledger.ui.ledger.ManualNotificationDialog(review,DefaultCategories.values,"Asia/Ho_Chi_Minh",
                        false,null,{}, {}, {}, {}, {},initialDraft = draft,onDraftChange = restored::saveReviewDraft)
                } }
            }
            compose.onNodeWithText("Số tiền (VND)").performScrollTo().assertTextContains("12345")
            compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").performScrollTo().assertTextContains("Bản nháp cần giữ")
            compose.onNodeWithText("Di chuyển").performScrollTo().performClick()
            compose.onNodeWithText("Ghi chú đã giữ: Bản nháp cần giữ").assertExists()
            compose.onNodeWithText("Mô tả / mục đích (không bắt buộc)").assertDoesNotExist()
            restored.closeReview()
            Assert.assertNull(restored.reviewDraft)
            runBlocking { Assert.assertNull(app.database.ledgerDao().linkedTransaction(id)) }
        } finally { compose.runOnIdle { store.clear() } }
    }
    @Test fun catalogGroupsSeparateIncomeAndExpenseChoices() {
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Danh mục",useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Đi chợ / siêu thị").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Đi chợ / siêu thị").assertExists()
        compose.onNodeWithText("Thu nhập").performClick()
        compose.onNodeWithText("Lương").assertExists()
        compose.onNodeWithText("Thưởng").assertExists()
        compose.onNodeWithText("Đi chợ / siêu thị").assertDoesNotExist()
        compose.onNodeWithText("Khác / tùy chỉnh").performClick()
        compose.onNodeWithText("Khác").assertExists()
        compose.onNodeWithText("Lương").assertDoesNotExist()
    }

    @Test fun otherBooksWithoutTypingAndPreservesSelectionAfterRecreation() {
        val sample = unclearNotification("Thanh toán 50.000 VND tại cửa hàng thử nghiệm")
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Khác",useUnmergedTree = true).performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Xác nhận & ghi nhận").assertIsEnabled()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Khác").assertIsSelected()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val raw = requireNotNull(app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample)))
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(raw.id))
            Assert.assertEquals("OTHER",saved.categoryOverride)
            Assert.assertEquals("Khác",saved.description)
            Assert.assertEquals(50000L,saved.amount)
        }
    }

    @Test fun expandedCatalogChoiceRemainsSelectedWhenCollapsedAndBooksWithoutTyping() {
        val sample = unclearNotification("Thanh toán 50.000 VND tại cửa hàng thử nghiệm")
        compose.onNodeWithText("50.000 đ").performScrollTo().performClick()
        compose.onNodeWithText("Thêm lựa chọn").performScrollTo().performClick()
        compose.onNodeWithText("Học tập").performScrollTo().performClick()
        compose.onNodeWithText("Thu gọn lựa chọn").performScrollTo().performClick()
        compose.onNodeWithText("Học tập").performScrollTo().assertIsSelected()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText("Xác nhận & ghi nhận").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Xác nhận giao dịch").fetchSemanticsNodes().isEmpty() }
        val app = compose.activity.application as AutoLedgerApplication
        runBlocking {
            val raw = requireNotNull(app.database.ledgerDao().rawByIdentity(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(sample)))
            val saved = requireNotNull(app.database.ledgerDao().linkedTransaction(raw.id))
            Assert.assertEquals("EDUCATION",saved.categoryOverride)
            Assert.assertEquals("Học tập",saved.description)
        }
    }

    @Test fun transactionEditorMasksAmountAndDescriptionWhenAmountsHidden() {
        val app = compose.activity.application as AutoLedgerApplication
        val id = runBlocking {
            app.database.ledgerDao().seedCategories(DefaultCategories.values)
            app.settings.setAmountsHidden(true)
            app.ledger.createManual(
                java.util.UUID.randomUUID().toString(),
                com.hipeteam.autoledger.data.repository.ManualEntry("EXPENSE", "DEBIT", 7654321L, "FOOD", "Secret Bonus Note")
            )
        }
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            vm.amountsHidden.value
        }
        compose.runOnUiThread { vm.open(id) }
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            vm.detail.value?.transaction?.id == id
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("7.654.321", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("7,654,321", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Secret Bonus Note", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("••••••", substring = true).onFirst().assertExists()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val file = File("build/reports/ui-screenshots/$name.png")
        file.parentFile?.mkdirs()
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
    }
}
