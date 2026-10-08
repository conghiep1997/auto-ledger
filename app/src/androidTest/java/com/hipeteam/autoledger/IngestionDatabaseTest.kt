package com.hipeteam.autoledger

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IngestionDatabaseTest : IngestionContractTest() {
    override fun context(): Context = InstrumentationRegistry.getInstrumentation().targetContext
}
