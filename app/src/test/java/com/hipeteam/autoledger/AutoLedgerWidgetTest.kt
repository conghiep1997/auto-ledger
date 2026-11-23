package com.hipeteam.autoledger

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.widget.AutoLedgerWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AutoLedgerWidgetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun testWidgetConstants() {
        assertEquals("com.hipeteam.autoledger.action.REFRESH_WIDGET", AutoLedgerWidgetProvider.ACTION_REFRESH_WIDGET)
        assertEquals("com.hipeteam.autoledger.action.QUICK_RECORD", MainActivity.ACTION_QUICK_RECORD)
    }

    @Test
    fun testWidgetResourcesExist() {
        val widgetName = context.getString(R.string.widget_name)
        val todayExpense = context.getString(R.string.widget_today_expense)
        val monthExpense = context.getString(R.string.widget_month_expense)
        val remainingBudget = context.getString(R.string.widget_remaining_budget)
        val actionAdd = context.getString(R.string.widget_action_add)

        assertTrue(widgetName.isNotBlank())
        assertTrue(todayExpense.isNotBlank())
        assertTrue(monthExpense.isNotBlank())
        assertTrue(remainingBudget.isNotBlank())
        assertTrue(actionAdd.isNotBlank())
    }

    @Test
    fun testQuickRecordIntentStructure() {
        val quickRecordIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_RECORD
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        assertEquals(MainActivity.ACTION_QUICK_RECORD, quickRecordIntent.action)
        assertEquals(MainActivity::class.java.name, quickRecordIntent.component?.className)
        assertTrue(quickRecordIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(quickRecordIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
    }

    @Test
    fun testLayoutInflatesWithoutCrashing() {
        val inflater = android.view.LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.widget_autoledger, null)
        assertNotNull(view)
        assertNotNull(view.findViewById(R.id.widget_root))
        assertNotNull(view.findViewById(R.id.widget_app_icon))
        assertNotNull(view.findViewById(R.id.widget_value_today))
        assertNotNull(view.findViewById(R.id.widget_value_month))
        assertNotNull(view.findViewById(R.id.widget_btn_quick_add))
        assertNotNull(view.findViewById(R.id.widget_btn_open_app))
    }

    @Test
    fun testResolveReportingZoneFallsBackOnInvalidZoneId() {
        val valid = com.hipeteam.autoledger.notification.PlanningReminderReceiver.resolveReportingZone("Asia/Tokyo")
        assertEquals(java.time.ZoneId.of("Asia/Tokyo"), valid)
        val fallback = com.hipeteam.autoledger.notification.PlanningReminderReceiver.resolveReportingZone("Invalid/Zone_Name")
        assertEquals(java.time.ZoneId.of("Asia/Ho_Chi_Minh"), fallback)
    }
}
