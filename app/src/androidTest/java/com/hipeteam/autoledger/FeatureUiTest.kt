package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeatureUiTest {
    @get:Rule val awake: org.junit.rules.TestRule = KeepDeviceAwakeRule()
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun healthScreenShowsConnectionAndRetainedSampleSummary() {
        compose.onNodeWithText(compose.activity.getString(R.string.ui_cai_at),useUnmergedTree=true).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(compose.activity.getString(R.string.health_title)))
        compose.onNodeWithText(compose.activity.getString(R.string.health_title)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.capture_details)).performScrollTo().performClick()
        val label = compose.activity.getString(R.string.health_stored,0L).substringBefore(':')
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(label,substring=true))
        compose.waitUntil(10000) { compose.onAllNodes(hasText(label,substring=true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(compose.activity.getString(R.string.health_help)))
        compose.onNodeWithText(compose.activity.getString(R.string.health_help)).assertIsDisplayed()
        compose.onNodeWithTag("capture-health-list").performScrollToNode(hasText(compose.activity.getString(R.string.ui_thiet_lap_nguon_xem_mau)))
        compose.onNodeWithText(compose.activity.getString(R.string.ui_thiet_lap_nguon_xem_mau)).performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals(compose.activity.getString(R.string.source_manager_title))
    }
    @Test fun destinationResultSurvivesLockedScreenDisposalBeforePasswordEntry() {
        val visible = androidx.compose.runtime.mutableStateOf(true)
        var requestCode = -1
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(code: Int,contract: androidx.activity.result.contract.ActivityResultContract<I,O>,
                input: I,options: androidx.core.app.ActivityOptionsCompat?) {
                requestCode = code
                visible.value = false // Same composition disposal as the app-lock branch.
            }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        val app = compose.activity.application as AutoLedgerApplication
        val ledger = com.hipeteam.autoledger.ui.ledger.LedgerViewModel(app.ledger,app.notifications,app.settings,app.backup)
        val capture = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        compose.runOnUiThread { compose.activity.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
                val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                if(visible.value) holder.SaveableStateProvider("ledger") {
                    com.hipeteam.autoledger.ui.ledger.LedgerScreen(ledger,capture,{false},{})
                }
            }
        } }
        compose.onNodeWithText(compose.activity.getString(R.string.ui_cai_at),useUnmergedTree=true).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(compose.activity.getString(R.string.backup_create)))
        compose.onNodeWithText(compose.activity.getString(R.string.backup_create)).performClick()
        compose.waitForIdle()
        org.junit.Assert.assertTrue(requestCode >= 0)
        compose.onNodeWithText(compose.activity.getString(R.string.backup_password)).assertDoesNotExist()
        compose.runOnUiThread {
            registry.dispatchResult(requestCode,android.app.Activity.RESULT_OK,
                android.content.Intent().setData(android.net.Uri.parse("content://synthetic/backup.albk")))
            visible.value = true
        }
        compose.onNodeWithText(compose.activity.getString(R.string.backup_password)).assertIsDisplayed()
    }
    @Test fun backupRequiresMatchingPasswordAfterDestinationSelection() {
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.ledger.BackupPasswordDialog(false,onDismiss = {}) {}
        } }
        compose.onAllNodesWithText(compose.activity.getString(R.string.backup_create)).filter(hasClickAction()).onFirst().assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.backup_password)).performTextInput("synthetic-long-password")
        compose.onAllNodesWithText(compose.activity.getString(R.string.backup_create)).filter(hasClickAction()).onFirst().assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.backup_confirm_password)).performTextInput("synthetic-long-password")
        compose.onAllNodesWithText(compose.activity.getString(R.string.backup_create)).filter(hasClickAction()).onFirst().assertIsEnabled()
    }
    @Test fun restoreFileSurvivesSavedCompositionRecreationWithoutSavingPassword() {
        val visible = androidx.compose.runtime.mutableStateOf(true)
        var requestCode = -1
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(code: Int,contract: androidx.activity.result.contract.ActivityResultContract<I,O>,
                input: I,options: androidx.core.app.ActivityOptionsCompat?) { requestCode = code }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        val app = compose.activity.application as AutoLedgerApplication
        val ledger = com.hipeteam.autoledger.ui.ledger.LedgerViewModel(app.ledger,app.notifications,app.settings,app.backup)
        val capture = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        compose.runOnUiThread { compose.activity.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
                val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                if(visible.value) holder.SaveableStateProvider("ledger") {
                    com.hipeteam.autoledger.ui.ledger.LedgerScreen(ledger,capture,{false},{})
                }
            }
        } }
        compose.onNodeWithText(compose.activity.getString(R.string.ui_cai_at),useUnmergedTree=true).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(compose.activity.getString(R.string.backup_restore)))
        compose.onNodeWithText(compose.activity.getString(R.string.backup_restore)).performClick()
        compose.runOnUiThread { registry.dispatchResult(requestCode,android.app.Activity.RESULT_OK,
            android.content.Intent().setData(android.net.Uri.parse("content://synthetic/restore.albk"))) }
        compose.onNodeWithText(compose.activity.getString(R.string.backup_password)).performTextInput("temporary-password")
        compose.runOnUiThread { visible.value = false }
        compose.waitForIdle()
        compose.runOnUiThread { visible.value = true }
        compose.onNodeWithText(compose.activity.getString(R.string.backup_password)).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertTextEquals(compose.activity.getString(R.string.backup_password),"")
    }
}

