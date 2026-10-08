package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import android.view.WindowManager
import com.hipeteam.autoledger.security.AppProtection
import kotlinx.coroutines.cancel
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi")
class AppProtectionUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @After fun cleanup() {
        val app = compose.activity.application as AutoLedgerApplication
        AppProtection(app).setLock(false); AppProtection(app).setScreen(false)
        compose.activityRule.scenario.close(); app.appScope.cancel(); app.database.close()
    }
    @Test fun enabledLockHidesFinancialUiAfterActivityRecreation() {
        AppProtection(compose.activity).setLock(true)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("AutoLedger đã khóa").assertIsDisplayed()
        compose.onNodeWithText("Mở khóa AutoLedger").assertIsDisplayed()
        compose.onNodeWithText("Dòng tiền ròng").assertDoesNotExist()
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
    }
    @Test fun screenProtectionCanBeEnabledDisabledAndRestored() {
        compose.runOnUiThread { compose.activity.setScreenProtection(true) }
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        compose.activityRule.scenario.recreate()
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        compose.runOnUiThread { compose.activity.setScreenProtection(false) }
        assertEquals(0,compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
    }
    @Test fun unsecuredDeviceCannotEnableAppLock() {
        compose.runOnUiThread { compose.activity.setAppLock(true) }
        assertFalse(AppProtection(compose.activity).lockEnabled)
        compose.onNodeWithText(compose.activity.getString(R.string.security_need_device_lock)).assertIsDisplayed()
    }
}
