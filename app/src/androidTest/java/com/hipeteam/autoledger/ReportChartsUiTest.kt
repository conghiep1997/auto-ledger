package com.hipeteam.autoledger

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.ui.ledger.*
import com.hipeteam.autoledger.ui.theme.AutoLedgerTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.*
import kotlinx.coroutines.flow.first

@RunWith(AndroidJUnit4::class)
class ReportChartsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun populatedOverviewChartsSelectCategoriesAndOpenExactBucket() {
        val buckets = ReportRange(ReportPeriod.WEEK,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh"))
        val points = buckets.mapIndexed { index,bucket -> ChartPoint(bucket,100000L*(index+1),42000L*(index+1)) }
        var large by mutableStateOf(false)
        var opened: Pair<TimeBucket,String>? = null
        compose.runOnUiThread {
            compose.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,if(large) 1.8f else 1f)) {
                    AutoLedgerTheme {
                        Column(Modifier.widthIn(max = 360.dp).fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
                            CategoryChart(listOf(com.hipeteam.autoledger.data.db.CategoryTotal("FOOD","EXPENSE",750000),
                                com.hipeteam.autoledger.data.db.CategoryTotal("SHOPPING","EXPENSE",250000)),
                                com.hipeteam.autoledger.data.db.DefaultCategories.values,
                                com.hipeteam.autoledger.transaction.model.AccountingTotals(0,1000000,0),compact = true)
                            TrendChart(points,"Asia/Ho_Chi_Minh",ReportPeriod.WEEK,false,compact = true) { bucket,type -> opened = bucket to type }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(money(1000000)).performScrollTo().assertIsDisplayed()
        screenshot("overview-donut-populated")
        compose.onNodeWithText(com.hipeteam.autoledger.i18n.categoryLabel(com.hipeteam.autoledger.data.db.DefaultCategories.values.first { it.id == "FOOD" })).performScrollTo().performClick()
        compose.onAllNodesWithText(money(750000)).assertCountEquals(2)
        compose.onNodeWithContentDescription(text(R.string.trend_next_point)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.trend_open_expense)).performScrollTo().performClick()
        assertEquals(buckets.first() to "EXPENSE",opened)
        compose.onNodeWithTag("trend-data-plot").performScrollTo()
        screenshot("overview-bars-populated")
        compose.runOnUiThread { large = true }
        compose.onNodeWithText(money(250000)).performScrollTo().assertIsDisplayed()
        screenshot("overview-donut-large-text")
    }
    @Test fun compactOctoberWithLargeTextKeepsLabelsOnOneLineAndOpensLastDay() {
        val buckets = ReportRange(ReportPeriod.MONTH,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh"))
        assertEquals(31,buckets.size)
        var opened: TimeBucket? = null
        compose.runOnUiThread { compose.activity.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.8f)) {
                AutoLedgerTheme { Column(Modifier.widthIn(max = 320.dp).fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                    TrendChart(buckets.map { ChartPoint(it,expense = 42000) },"Asia/Ho_Chi_Minh",ReportPeriod.MONTH,false,compact = true) { bucket,_ -> opened = bucket }
                } }
            }
        } }
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("trend-axis-0").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1,layouts.single().lineCount)
        assertFalse(layouts.single().hasVisualOverflow)
        val axisNodes = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("axis date") {
            val tag = androidx.compose.ui.semantics.SemanticsProperties.TestTag
            it.config.contains(tag) && it.config[tag].startsWith("trend-axis-")
        }).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }.sortedBy { it.left }
        axisNodes.zipWithNext().forEach { (left,right) -> assertTrue("Date labels overlap",left.right <= right.left) }
        repeat(31) { compose.onNodeWithContentDescription(text(R.string.trend_next_point)).performScrollTo().performClick() }
        compose.onNodeWithText(text(R.string.trend_open_expense)).performScrollTo().performClick()
        assertEquals(buckets.last(),opened)
        screenshot("october-compact-large-text")
    }
    @Test fun donutShowsEveryCategoryWithItsOwnColoredSlice() {
        val categories = com.hipeteam.autoledger.data.db.DefaultCategories.values.filter { it.id in
            setOf("FOOD","SHOPPING","TRANSPORT","BILLS","ENTERTAINMENT","FAMILY","HEALTH") }
        assertEquals(7,categories.size)
        compose.runOnUiThread { compose.activity.setContent {
            AutoLedgerTheme { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                CategoryChart(categories.map { com.hipeteam.autoledger.data.db.CategoryTotal(it.id,"EXPENSE",100000) },
                    categories,com.hipeteam.autoledger.transaction.model.AccountingTotals(0,700000,0),compact = true)
            } }
        } }
        compose.onNodeWithTag("category-donut").assertIsDisplayed()
        screenshot("donut-seven-categories")
        compose.onNodeWithText(text(R.string.chart_show_all)).performScrollTo().performClick()
        categories.forEach { category ->
            compose.onNodeWithText(com.hipeteam.autoledger.i18n.categoryLabel(category)).performScrollTo().assertIsDisplayed()
        }
    }
    @Test fun donutKeepsLongTotalsReadableOutsideRing() {
        val value = 9000000000000000L
        compose.runOnUiThread { compose.activity.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.8f)) {
                AutoLedgerTheme { Column(Modifier.widthIn(max = 320.dp).fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                    CategoryChart(listOf(com.hipeteam.autoledger.data.db.CategoryTotal("FOOD","EXPENSE",value)),
                        com.hipeteam.autoledger.data.db.DefaultCategories.values,
                        com.hipeteam.autoledger.transaction.model.AccountingTotals(0,value,0),compact = true)
                } }
            }
        } }
        compose.onAllNodesWithText(money(value)).assertCountEquals(2)
        compose.onAllNodesWithText(money(value))[0].performScrollTo().assertIsDisplayed()
        screenshot("donut-long-total")
    }
    @Test fun refundOnlyReportKeepsItsPlotFrameAndExplainsZeroSpending() {
        val bucket = ReportRange(ReportPeriod.DAY,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh")).first()
        var opened: Pair<TimeBucket,String>? = null
        compose.runOnUiThread { compose.activity.setContent {
            AutoLedgerTheme { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                TrendChart(listOf(ChartPoint(bucket,refund = 42000)),"Asia/Ho_Chi_Minh",ReportPeriod.DAY,false,compact = true) { interval,type -> opened = interval to type }
            } }
        } }
        compose.onNodeWithTag("trend-empty-plot").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.trend_refunds_only)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.trend_next_point)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.trend_open_refund)).performScrollTo().performClick()
        assertEquals(bucket to "REFUND",opened)
    }
    @Test fun changingBucketsResetsPointSelectionBeforeOpeningHistory() {
        val buckets = ReportRange(ReportPeriod.WEEK,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh"))
        var points by mutableStateOf(buckets.map { ChartPoint(it,expense = 100) })
        var opened: TimeBucket? = null
        compose.runOnUiThread { compose.activity.setContent {
            AutoLedgerTheme { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                TrendChart(points,"Asia/Ho_Chi_Minh",ReportPeriod.WEEK,false,compact = true) { bucket,_ -> opened = bucket }
            } }
        } }
        repeat(3) { compose.onNodeWithContentDescription(text(R.string.trend_next_point)).performScrollTo().performClick() }
        compose.runOnUiThread { points = listOf(ChartPoint(buckets.last(),expense = 200)) }
        compose.onNodeWithContentDescription(text(R.string.trend_next_point)).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.trend_open_expense)).performScrollTo().performClick()
        assertEquals(buckets.last(),opened)
    }
    @Test fun emptyReportsStillDrawDonutAndColumnFrame() {
        compose.runOnUiThread {
            compose.activity.setContent {
                AutoLedgerTheme {
                    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
                        CategoryChart(emptyList(),emptyList(),com.hipeteam.autoledger.transaction.model.AccountingTotals(0,0,0),compact = true)
                        TrendChart(emptyList(),"Asia/Ho_Chi_Minh",ReportPeriod.MONTH,false,compact = true) { _,_ -> }
                    }
                }
            }
        }
        compose.onNodeWithTag("category-donut").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("trend-empty-plot").performScrollTo().assertIsDisplayed()
        screenshot("empty-report-charts")
    }
    @Test fun intradayChartOpensHistoryWithValidDates() {
        val app = compose.activity.application as AutoLedgerApplication
        val store = androidx.lifecycle.ViewModelStore()
        lateinit var vm: LedgerViewModel
        val bucket = ReportRange(ReportPeriod.DAY,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh")).first()
        var opened by mutableStateOf(false)
        compose.runOnUiThread {
            vm = LedgerViewModel(app.ledger,app.notifications,app.settings)
            val capture = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle(),app.captureConnected)
            store.put("ledger",vm); store.put("capture",capture)
            compose.activity.setContent {
                AutoLedgerTheme {
                    if(opened) HistoryScreen(vm,capture,{},{})
                    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        TrendChart(listOf(ChartPoint(bucket,100,50)),"Asia/Ho_Chi_Minh",ReportPeriod.DAY,false) { interval,type -> vm.showChartHistory(interval,type); opened = true }
                    }
                }
            }
        }
        try {
            compose.onNodeWithText(text(R.string.trend_next_point)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.trend_open_expense)).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(bucket.start,vm.filter.value.start); assertEquals(bucket.end,vm.filter.value.end) }
            compose.onNodeWithText(compose.activity.getString(R.string.history_show_filters,3)).performClick()
            compose.onNodeWithText(text(R.string.ui_khoang_ngay)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.date_range_error)).assertDoesNotExist()
            compose.onNodeWithText(text(R.string.ui_ap_dung)).performScrollTo().assertIsEnabled()
        } finally { compose.runOnUiThread { store.clear() } }
    }
    @Test fun longAmountsRemainReadableOnNarrowScreenWithLargeText() {
        val totals = com.hipeteam.autoledger.transaction.model.AccountingTotals(9000000000000000,7000000000000000,0)
        compose.runOnUiThread {
            compose.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,1.8f)) {
                    AutoLedgerTheme { Column(Modifier.widthIn(max = 320.dp).fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        DashboardSummary(totals,false)
                    } }
                }
            }
        }
        compose.onNodeWithText(money(totals.income)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(money(totals.expenses)).performScrollTo().assertIsDisplayed()
        screenshot("summary-long-amounts")
    }
    @Test fun chartsSelectPointsAndOpenMatchingHistoryWithLargeText() {
        val buckets = ReportRange(ReportPeriod.WEEK,LocalDate.of(2026,10,7)).buckets(ZoneId.of("Asia/Ho_Chi_Minh"))
        val points = buckets.mapIndexed { index,bucket -> ChartPoint(bucket,100000L*(index+1),42000L*(index+1),2000) }
        var line by mutableStateOf(false)
        var opened: Pair<TimeBucket,String>? = null
        compose.runOnUiThread {
            compose.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,1.8f)) {
                    AutoLedgerTheme { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        key(line) { TrendChart(points,"Asia/Ho_Chi_Minh",ReportPeriod.WEEK,line) { bucket,type -> opened = bucket to type } }
                    } }
                }
            }
        }
        compose.onNodeWithText(text(R.string.trend_next_point)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.trend_open_income)).performScrollTo().performClick()
        assertEquals(buckets.first() to "INCOME",opened)
        compose.onNodeWithText(text(R.string.trend_bar_title)).performScrollTo()
        screenshot("bar-large-text")
        compose.runOnUiThread { line = true }
        compose.onNodeWithText(text(R.string.trend_next_point)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.trend_next_point)).performClick()
        compose.onNodeWithText(text(R.string.trend_open_history)).performScrollTo().performClick()
        assertEquals(buckets[1] to "EXPENSE",opened)
        compose.onNodeWithText(text(R.string.trend_line_title)).performScrollTo()
        screenshot("line-large-text")
    }
    @Test fun dashboardHidesFinancialChartsWithAmountsAndShowsThemOnRequest() {
        val app = compose.activity.application as AutoLedgerApplication
        val previous = kotlinx.coroutines.runBlocking { app.settings.amountsHidden.first() }
        try {
            kotlinx.coroutines.runBlocking { app.settings.setAmountsHidden(true) }
            compose.waitForIdle()
            compose.onNodeWithText(text(R.string.trend_bar_title)).assertDoesNotExist()
            compose.onNodeWithContentDescription(text(R.string.amounts_show)).performScrollTo().performClick()
            compose.waitUntil(10000) { kotlinx.coroutines.runBlocking { !app.settings.amountsHidden.first() } }
            compose.waitUntil(10000) {
                compose.onAllNodesWithContentDescription(text(R.string.amounts_hide)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            waitForDashboardReport()
            compose.onNodeWithTag("dashboard").performScrollToNode(hasText(text(R.string.trend_bar_title)))
            compose.onNodeWithText(text(R.string.trend_bar_title)).performScrollTo().assertIsDisplayed()
            screenshot("dashboard-bars")
            compose.onNodeWithTag("dashboard").performScrollToNode(hasText(text(R.string.ui_phan_bo_theo_danh_muc)))
            compose.onNodeWithText(text(R.string.ui_phan_bo_theo_danh_muc)).assertIsDisplayed()
            compose.onNodeWithTag("dashboard").performScrollToNode(hasTestTag("category-donut"))
            compose.onNodeWithTag("category-donut").assertIsDisplayed()
            screenshot("dashboard-donut")
            compose.onNodeWithText(text(R.string.ux_navigation_history),useUnmergedTree = true).performClick()
            compose.onNodeWithText(text(R.string.ui_tong_quan),useUnmergedTree = true).performClick()
            waitForDashboardReport()
            compose.onNodeWithTag("dashboard").performScrollToNode(hasText(text(R.string.trend_bar_title)))
            compose.onNodeWithText(text(R.string.trend_bar_title)).assertIsDisplayed()
            compose.activityRule.scenario.recreate()
            waitForDashboardReport()
            compose.onNodeWithTag("dashboard").performScrollToNode(hasText(text(R.string.trend_bar_title)))
            compose.onNodeWithText(text(R.string.trend_bar_title)).assertIsDisplayed()
        } finally { kotlinx.coroutines.runBlocking { app.settings.setAmountsHidden(previous) } }
    }
    private fun waitForDashboardReport() {
        lateinit var vm: LedgerViewModel
        compose.runOnIdle { vm = androidx.lifecycle.ViewModelProvider(compose.activity)[LedgerViewModel::class.java] }
        compose.waitUntil(10000) {
            vm.chartReadState.value.status == CatalogReadStatus.READY && vm.report.value.totals != null && !vm.report.value.error
        }
        compose.waitForIdle()
    }
    private fun text(id: Int) = compose.activity.getString(id)
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val folder = java.io.File(compose.activity.getExternalFilesDir(null),"report-charts").apply { mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        java.io.File(folder,"$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
