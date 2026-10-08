package com.hipeteam.autoledger

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationReviewDatabaseTest : NotificationReviewContractTest() {
    override fun context() = InstrumentationRegistry.getInstrumentation().targetContext
}
