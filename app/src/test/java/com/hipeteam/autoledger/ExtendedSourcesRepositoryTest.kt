package com.hipeteam.autoledger

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = Application::class)
class ExtendedSourcesRepositoryTest : ExtendedSourcesContractTest() {
    override fun context() = ApplicationProvider.getApplicationContext<Application>()
}
