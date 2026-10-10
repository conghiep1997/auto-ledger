package com.hipeteam.autoledger
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = android.app.Application::class)
class FinancialTrustRepositoryTest : FinancialTrustContractTest() {
    override fun context(): android.content.Context = ApplicationProvider.getApplicationContext()
}
