package com.hipeteam.autoledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SourceDiscoveryUiTest : SourceDiscoveryUiContract() {
    override fun closeKeyboard() { androidx.test.espresso.Espresso.closeSoftKeyboard() }
    @get:org.junit.Rule val awake: org.junit.rules.TestRule = KeepDeviceAwakeRule()
}
