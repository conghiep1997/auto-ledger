package com.hipeteam.autoledger

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Test-only window flags survive recreation without changing the user's screen timeout. */
internal class KeepDeviceAwakeRule : TestWatcher() {
    private val activities = mutableSetOf<Activity>()
    private val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity,state: Bundle?) {
            activities.add(activity)
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        override fun onActivityResumed(activity: Activity) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity,state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) { activities.remove(activity) }
    }
    override fun starting(description: Description) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = instrumentation.targetContext.applicationContext as Application
        instrumentation.runOnMainSync { application.registerActivityLifecycleCallbacks(callbacks) }
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP"))
            .use { it.readBytes() }
    }
    override fun finished(description: Description) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = instrumentation.targetContext.applicationContext as Application
        instrumentation.runOnMainSync {
            application.unregisterActivityLifecycleCallbacks(callbacks)
            activities.forEach { it.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            activities.clear()
        }
    }
}

/** Locale changes can detach all Compose roots briefly on physical devices. */
internal fun composeHierarchyReady(check: () -> Boolean): Boolean = try {
    check()
} catch(error: IllegalStateException) {
    if(error.message?.startsWith("No compose hierarchies found") == true) false else throw error
}
