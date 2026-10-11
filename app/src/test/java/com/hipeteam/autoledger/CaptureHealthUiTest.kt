package com.hipeteam.autoledger

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.hipeteam.autoledger.ui.transactions.CaptureHealthScreen
import com.hipeteam.autoledger.ui.transactions.IngestionViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureHealthUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun missingSourceWarningIsVisibleWithoutExpandingDetails() {
        val app = compose.activity.application as AutoLedgerApplication
        val previous = runBlocking { app.settings.extendedSources.first() }
        val vm = IngestionViewModel(app.notifications,app.settings,app.captureStatus,SavedStateHandle())
        try {
            runBlocking { app.settings.restoreExtendedSources(com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(
                listOf(com.hipeteam.autoledger.source.ExtendedSource("test.missingapp","Missing source")))) }
            compose.runOnUiThread { compose.activity.setContent {
                com.hipeteam.autoledger.ui.theme.AutoLedgerTheme { CaptureHealthScreen(vm,{ true },{},onBack = {}) }
            } }
            compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(compose.activity.getString(R.string.capture_source_not_visible)))
            compose.onNodeWithText(compose.activity.getString(R.string.capture_source_not_visible)).assertIsDisplayed()
            compose.onNodeWithText("Missing source").assertIsDisplayed()
            compose.onNodeWithText("Missing source: test.missingapp").assertDoesNotExist()
        } finally {
            runBlocking { app.settings.restoreExtendedSources(com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(previous)) }
        }
    }

    @Test fun extendedSourceReadinessTracksAccessAndConnection() {
        val app = compose.activity.application as AutoLedgerApplication
        val previous = runBlocking { app.settings.extendedSources.first() }
        val access = androidx.compose.runtime.mutableStateOf(false)
        val connected = kotlinx.coroutines.flow.MutableStateFlow(false)
        val vm = IngestionViewModel(app.notifications,app.settings,app.captureStatus,SavedStateHandle(),captureConnected = connected)
        try {
            runBlocking { app.settings.restoreExtendedSources(com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(
                listOf(com.hipeteam.autoledger.source.ExtendedSource("test.readiness","Synthetic source")))) }
            compose.runOnUiThread { compose.activity.setContent {
                com.hipeteam.autoledger.ui.theme.AutoLedgerTheme {
                    com.hipeteam.autoledger.ui.transactions.ExtendedSourcesPanel(vm,emptyList(),showManualAdd = false,access = access.value)
                }
            } }
            compose.waitUntil(5_000) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                compose.onAllNodesWithText("Synthetic source").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(compose.activity.getString(R.string.ux_source_access_needed)).assertIsDisplayed()
            compose.runOnUiThread { access.value = true }
            compose.onNodeWithText(compose.activity.getString(R.string.ux_source_reconnecting)).assertIsDisplayed()
            connected.value = true
            compose.waitUntil(5_000) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                compose.onAllNodesWithText(compose.activity.getString(R.string.source_capture_on)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(compose.activity.getString(R.string.source_capture_on)).assertIsDisplayed()
        } finally {
            runBlocking { app.settings.restoreExtendedSources(com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(previous)) }
        }
    }

    @Test fun intakeOnlyBacklogCanBeRecoveredWithoutAConnectedListener() {
        val app = compose.activity.application as AutoLedgerApplication
        val waiting = kotlinx.coroutines.flow.MutableStateFlow(1)
        val recovered = java.util.concurrent.atomic.AtomicBoolean(false)
        val vm = IngestionViewModel(app.notifications,app.settings,app.captureStatus,SavedStateHandle(),
            captureWaiting = waiting,recoverCaptureInbox = { recovered.set(true); waiting.value = 0 })
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.theme.AutoLedgerTheme {
                CaptureHealthScreen(vm,{ false },{},onBack = {})
            }
        } }
        compose.waitForIdle()
        compose.waitUntil(5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            vm.health.value.values.isNotEmpty()
        }
        val label = compose.activity.getString(R.string.health_recover)
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).assertIsEnabled().performClick()
        compose.waitUntil(5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            recovered.get()
        }
        compose.waitUntil(5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(label).assertDoesNotExist()
    }

    @Test fun missingAccessDisablesReconnectAndSettingsActionRemainsAvailable() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = IngestionViewModel(app.notifications,app.settings,app.captureStatus,SavedStateHandle())
        var opened = false
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.theme.AutoLedgerTheme {
                CaptureHealthScreen(vm,{ false },{ opened = true },onBack = {})
            }
        } }
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(compose.activity.getString(R.string.capture_reconnect)))
        compose.onNodeWithText(compose.activity.getString(R.string.capture_reconnect)).assertIsNotEnabled()
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(compose.activity.getString(R.string.ui_mo_cai_at_quyen)))
        compose.onNodeWithText(compose.activity.getString(R.string.ui_mo_cai_at_quyen)).performClick()
        assertTrue(opened)
        val file = java.io.File("build/reports/ui-screenshots/capture-health.png")
        file.parentFile?.mkdirs()
        val bitmap = compose.onNodeWithTag("capture-health-list").captureToImage().asAndroidBitmap()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
    }
}
