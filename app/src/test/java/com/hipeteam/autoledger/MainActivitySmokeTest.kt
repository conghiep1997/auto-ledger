package com.hipeteam.autoledger

import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.cancel

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "vi",sdk = [33], application = TestAutoLedgerApplication::class)
class MainActivitySmokeTest {
    @Test fun permissionAndIngestionScreenInitializesWithoutCrashing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        try {
            assertNotNull(activity.findViewById<View>(android.R.id.content))
            assertFalse(activity.isFinishing)
        } finally {
            controller.pause().stop().destroy()
            val app = activity.application as AutoLedgerApplication
            app.appScope.cancel()
            app.database.close()
        }
    }
}
