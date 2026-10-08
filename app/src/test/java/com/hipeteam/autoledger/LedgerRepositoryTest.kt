package com.hipeteam.autoledger

import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = android.app.Application::class)
class LedgerRepositoryTest : LedgerContractTest() {
    override fun context(): android.content.Context = ApplicationProvider.getApplicationContext()
    override fun performanceReportFile() = java.io.File("build/reports/performance/simulated-reads.json")
    override fun performanceEnvironment() = "Robolectric API 33, in-memory Room, synthetic data"
}
