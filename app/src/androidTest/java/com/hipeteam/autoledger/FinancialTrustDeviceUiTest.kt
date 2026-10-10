package com.hipeteam.autoledger
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.RunWith
import java.io.File
@RunWith(AndroidJUnit4::class)
class FinancialTrustDeviceUiTest : FinancialTrustUiContract() {
    override fun closeKeyboard() { androidx.test.espresso.Espresso.closeSoftKeyboard() }
    override fun screenshot(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(500,5000)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null),"ui-screenshots").apply { mkdirs() }
        File(directory,"trust-$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
