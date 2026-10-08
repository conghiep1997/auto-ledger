package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import android.view.WindowManager
import com.hipeteam.autoledger.security.AppProtection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppProtectionNativeTest {
    @get:Rule val awake: org.junit.rules.TestRule = KeepDeviceAwakeRule()
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var originalLock = false
    private var originalScreen = false
    @Before fun rememberSettings() {
        val protection = AppProtection(compose.activity)
        originalLock = protection.lockEnabled; originalScreen = protection.screenProtected
    }
    @After fun restoreSettings() {
        AppProtection(compose.activity).setLock(originalLock)
        AppProtection(compose.activity).setScreen(originalScreen)
    }
    @Test fun enabledLockSurvivesRecreationAndBackgroundWithoutFinancialUi() {
        AppProtection(compose.activity).setLock(true)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(compose.activity.getString(R.string.security_locked)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.ui_tong_quan),useUnmergedTree=true).assertDoesNotExist()
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.onNodeWithText(compose.activity.getString(R.string.security_locked)).assertIsDisplayed()
    }
    @Test fun screenshotProtectionSurvivesRecreationAndCanBeRemoved() {
        compose.runOnUiThread { compose.activity.setScreenProtection(true) }
        compose.activityRule.scenario.recreate()
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        if(!originalLock) {
            compose.runOnUiThread { compose.activity.setScreenProtection(false) }
            assertEquals(0,compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
