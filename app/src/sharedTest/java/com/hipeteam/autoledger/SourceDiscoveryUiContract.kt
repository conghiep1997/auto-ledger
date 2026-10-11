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
    @Test fun grantedNotificationAccessHidesSetupHelp() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.transactions.IngestionScreen(vm,androidx.compose.ui.Modifier,{ true },{})
        } }
        compose.onNodeWithText(compose.activity.getString(R.string.ux_setup_help)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.ux_allow_access)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_apps)).assertIsDisplayed()
    }
    @Test fun connectedSettingsRequireAnEnabledSourceBeforeClaimingCapture() {
        val app = compose.activity.application as AutoLedgerApplication
        val source = ExtendedSource("test.capturestatus","Test source",enabled = false)
        runBlocking {
            app.settings.restoreSources(emptyMap())
            app.settings.restoreExtendedSources(ExtendedSourceCodec.encode(listOf(source)))
        }
        val capture = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,
            androidx.lifecycle.SavedStateHandle(),captureConnected = kotlinx.coroutines.flow.MutableStateFlow(true))
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[com.hipeteam.autoledger.ui.ledger.LedgerViewModel::class.java]
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.ledger.SettingsScreen(vm,capture,{ true },{},com.hipeteam.autoledger.ui.ledger.SettingsPage.MAIN,{}, {}, {},onExport = {})
        } }
        compose.waitUntil(10000) {
            pumpMain()
            capture.extendedSources.value == listOf(source) && capture.sources.value.values.all { it.isBlank() }
        }
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(compose.activity.getString(R.string.capture_no_sources)))
        compose.onNodeWithText(compose.activity.getString(R.string.capture_no_sources)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.source_capture_on)).assertDoesNotExist()
        runBlocking { app.settings.restoreExtendedSources(ExtendedSourceCodec.encode(listOf(source.copy(enabled = true)))) }
        compose.waitUntil(10000) {
            pumpMain()
            capture.extendedSources.value == listOf(source.copy(enabled = true))
        }
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(compose.activity.getString(R.string.source_capture_on)))
        compose.onNodeWithText(compose.activity.getString(R.string.source_capture_on)).assertIsDisplayed()
    }
    @Test fun rideAppsRequireExplicitSearchAndRemainReviewOnlyWhenAdded() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        val visible = mutableStateOf(true)
        val ride = InstalledSourceApp("test.rides${System.nanoTime()}","Grab")
        compose.runOnUiThread { compose.activity.setContent {
            if(visible.value) com.hipeteam.autoledger.ui.transactions.SourceAppPicker(vm,listOf(ride),false,false,{}) { visible.value = false }
        } }
        compose.onNodeWithText(ride.label).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.source_select_suggested)).assertDoesNotExist()
        compose.onNodeWithTag("source-app-search").performTextInput("Grab")
        compose.onNodeWithText(compose.activity.getString(R.string.order_source_review_only)).assertIsDisplayed()
        compose.onNode(hasText(ride.label) and isToggleable()).performClick()
        closeKeyboard()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_count,1)).performClick()
        compose.waitUntil(10000) { pumpMain(); !visible.value }
        Assert.assertEquals(SourcePurpose.ORDERS,vm.extendedSources.value.single { it.packageName == ride.packageName }.purpose)
        // @After restores persisted sources; avoid a redundant DataStore subscription
        // inside the Compose test main-thread runner after the picker has closed.
    }
    @Test fun selectSuggestedSourcesOnlyAddsBanksAndWallets() {
        val app = compose.activity.application as AutoLedgerApplication
        val vm = com.hipeteam.autoledger.ui.transactions.IngestionViewModel(app.notifications,app.settings,app.captureStatus,androidx.lifecycle.SavedStateHandle())
        val visible = mutableStateOf(true)
        val bank = InstalledSourceApp("test.bank${System.nanoTime()}","Ngân hàng thử nghiệm")
        val orders = listOf(InstalledSourceApp("com.grabtaxi.passenger","Grab"),InstalledSourceApp("xyz.be.customer","Be"),
            InstalledSourceApp("com.shopee.vn","Shopee"),InstalledSourceApp("com.deliverynow","ShopeeFood"),InstalledSourceApp("com.gsm.customer","XanhSM"))
        compose.runOnUiThread { compose.activity.setContent {
            if(visible.value) com.hipeteam.autoledger.ui.transactions.SourceAppPicker(vm,listOf(bank) + orders,false,false,{}) { visible.value = false }
        } }
        for(order in orders) compose.onNodeWithText(order.label).assertDoesNotExist()
        compose.onNodeWithText(bank.label).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.source_select_suggested)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.source_add_count,1)).performClick()
        compose.waitUntil(10000) { pumpMain(); !visible.value }
        Assert.assertTrue(vm.extendedSources.value.any { it.packageName == bank.packageName && it.enabled })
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
