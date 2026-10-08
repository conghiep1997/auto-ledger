package com.hipeteam.autoledger

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class IngestionRepositoryTest : IngestionContractTest() {
    override fun context(): Context = ApplicationProvider.getApplicationContext()
}
