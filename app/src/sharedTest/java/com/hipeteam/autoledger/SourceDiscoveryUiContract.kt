package com.hipeteam.autoledger

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.hipeteam.autoledger.source.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*

abstract class SourceDiscoveryUiContract {
    protected open fun closeKeyboard() {}
    protected open fun pumpMain() {}
    protected open fun capturePicker() {}
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var original: String
    private lateinit var builtin: Map<TransactionSource,String>
    private var dismissed = false
    @Before fun savePreferences() = runBlocking {
        val settings = (compose.activity.application as AutoLedgerApplication).settings
        original = ExtendedSourceCodec.encode(settings.extendedSources.first())
        builtin = settings.sources.first()
        dismissed = settings.sourceSetupDismissed.first()
    }
    @After fun restorePreferences() = runBlocking {
        val settings = (compose.activity.application as AutoLedgerApplication).settings
        compose.activityRule.scenario.close()
        settings.restoreExtendedSources(original); settings.restoreSources(builtin); settings.setSourceSetupDismissed(dismissed)
    }
    @Test fun moneySourcesButtonRemainsAvailableAfterLeavingSetup() {
        compose.onNodeWithTag("manage-money-sources").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals(compose.activity.getString(R.string.source_manager_title))
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_apps)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.ui_quay_lai_cai_at)).performClick()
        compose.onNodeWithTag("manage-money-sources").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_apps)).assertIsDisplayed()
    }
    @Test fun rideAppSuggestionIsAddedInReviewOnlyMode() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        val visible = mutableStateOf(true)
        val ride = InstalledSourceApp("test.rides${System.nanoTime()}","Grab")
        compose.runOnUiThread { compose.activity.setContent {
            if(visible.value) com.hipeteam.autoledger.ui.transactions.SourceAppPicker(vm,listOf(ride),false,false,{}) { visible.value = false }
        } }
        compose.onNodeWithText(compose.activity.getString(R.string.order_source_review_only)).assertIsDisplayed()
        compose.onNodeWithText(ride.label).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_count,1)).performClick()
        compose.waitUntil(10000) { pumpMain(); !visible.value }
        Assert.assertEquals(SourcePurpose.ORDERS,vm.extendedSources.value.single { it.packageName == ride.packageName }.purpose)
        // @After restores persisted sources; avoid a redundant DataStore subscription
        // inside the Compose test main-thread runner after the picker has closed.
    }
    @Test fun searchAndSecondAddPreserveFirstSource() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        val visible = mutableStateOf(true)
        val suffix = java.util.UUID.randomUUID().toString().replace("-","")
        val bank = InstalledSourceApp("test.bank$suffix","Ngân hàng thử nghiệm A")
        val wallet = InstalledSourceApp("test.wallet$suffix","Ví điện tử thử nghiệm B")
        compose.runOnUiThread { compose.activity.setContent {
            if(visible.value) com.hipeteam.autoledger.ui.transactions.SourceAppPicker(vm,listOf(bank,wallet),false,false,{}) { visible.value = false }
        } }
        compose.onNodeWithTag("source-app-search").performTextInput("NGAN HANG THU NGHIEM")
        compose.onNodeWithText(bank.label).performClick()
        capturePicker()
        closeKeyboard()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_count,1)).performClick()
        compose.waitUntil(10000) { pumpMain(); !visible.value }
        compose.waitForIdle()
        compose.runOnUiThread { visible.value = true }
        compose.onNodeWithTag("source-app-search").performTextClearance()
        compose.onNodeWithTag("source-app-search").performTextInput("VI DIEN TU")
        compose.onNodeWithText(wallet.label).performClick()
        closeKeyboard()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_count,1)).performClick()
        compose.waitUntil(10000) { pumpMain(); !visible.value }
        runBlocking {
            val configured = app.settings.extendedSources.first()
            Assert.assertTrue(configured.any { it.packageName == bank.packageName && it.enabled })
            Assert.assertTrue(configured.any { it.packageName == wallet.packageName && it.enabled })
        }
    }
}
