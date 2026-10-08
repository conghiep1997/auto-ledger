package com.hipeteam.autoledger

import android.app.LocaleManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hipeteam.autoledger.i18n.categoryLabel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.rules.RuleChain
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppLanguageUiTest {
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(KeepDeviceAwakeRule()).around(compose)
    private var original: android.os.LocaleList? = null
    @After fun restoreLanguage() {
        original?.let { locales -> compose.runOnUiThread {
            compose.activity.getSystemService(LocaleManager::class.java).applicationLocales = locales
        } }
    }
    @Test fun switchLanguagesRetainsPreferencesAndDefaultCategoryIds() {
        val app = compose.activity.application as AutoLedgerApplication
        val manager = app.getSystemService(LocaleManager::class.java)
        original = manager.applicationLocales
        val before = runBlocking { Triple(app.settings.sources.first(),app.settings.reportingZone.first(),app.ledger.categories.first()) }
        compose.runOnUiThread { manager.applicationLocales = android.os.LocaleList.forLanguageTags("vi") }
        awaitText("Cài đặt")
        compose.onNodeWithText("Cài đặt",useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Ngôn ngữ: Tiếng Việt"))
        compose.onNodeWithText("Ngôn ngữ: Tiếng Việt").performScrollTo().performClick()
        compose.onNodeWithText("English").performClick()
        awaitText("Language: English")
        assertEquals("en",manager.applicationLocales.toLanguageTags())
        screenshot("settings-en")
        compose.activityRule.scenario.recreate()
        awaitText("Language: English")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Category"))
        compose.onNodeWithText("Category",useUnmergedTree = true).performClick()
        awaitText("Categories & rules")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Food"))
        compose.onNodeWithText("Food").assertIsDisplayed()
        screenshot("categories-en")
        compose.onNodeWithText("Transactions",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Needs review (",substring = true).performClick()
        compose.onNodeWithText("Notifications to review").assertExists()
        compose.onNodeWithText("‹ Back to transactions").performClick()
        compose.onNodeWithText("Overview",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Net cash flow").assertExists()
        screenshot("dashboard-en")
        compose.onNodeWithText("Settings",useUnmergedTree = true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("Language: English"))
        compose.onNodeWithText("Language: English").performScrollTo().performClick()
        compose.onNodeWithText("Tiếng Việt").performClick()
        awaitText("Ngôn ngữ: Tiếng Việt")
        screenshot("settings-vi")
        runBlocking {
            assertEquals(before.first,app.settings.sources.first())
            assertEquals(before.second,app.settings.reportingZone.first())
            assertEquals(before.third,app.ledger.categories.first())
            assertEquals("Ăn uống",categoryLabel(app.ledger.categories.first().first { it.id == "FOOD" }))
        }
        compose.onNodeWithText("Ngôn ngữ: Tiếng Việt").performClick()
        compose.onNodeWithText("Theo hệ thống").performClick()
        val expected = if(manager.systemLocales[0].language == "en") "Language: System default" else "Ngôn ngữ: Theo hệ thống"
        awaitText(expected)
        assertTrue(manager.applicationLocales.isEmpty)
    }
    private fun awaitText(text: String) {
        compose.waitUntil(10000) { composeHierarchyReady {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        } }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle(); android.os.SystemClock.sleep(400)
        val file = File(compose.activity.getExternalFilesDir(null),"device-acceptance/$name.png")
        file.parentFile?.mkdirs()
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        // Locale recreation can briefly leave SurfaceFlinger without a capturable frame.
        val bitmap = requireNotNull((1..5).firstNotNullOfOrNull {
            automation.takeScreenshot().also { frame -> if(frame == null) android.os.SystemClock.sleep(200) }
        }) { "No screenshot frame after locale recreation" }
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
