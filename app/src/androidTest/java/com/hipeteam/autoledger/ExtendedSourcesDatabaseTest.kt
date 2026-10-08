package com.hipeteam.autoledger

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExtendedSourcesDatabaseTest : ExtendedSourcesContractTest() {
    override fun context() = ApplicationProvider.getApplicationContext<android.content.Context>()
}
