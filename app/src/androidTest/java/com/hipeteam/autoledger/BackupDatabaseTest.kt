package com.hipeteam.autoledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupDatabaseTest : BackupContractTest() {
    override fun context() = InstrumentationRegistry.getInstrumentation().targetContext
}
