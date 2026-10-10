package com.hipeteam.autoledger

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SourceDiscoveryLocalUiTest : SourceDiscoveryUiContract() {
    override fun pumpMain() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
    }
    override fun capturePicker() {
        val file = java.io.File("build/reports/ui-screenshots/source-app-picker.png")
        file.parentFile?.mkdirs()
        val bitmap = compose.onNodeWithTag("source-app-picker-content").captureToImage().asAndroidBitmap()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
    }
}
