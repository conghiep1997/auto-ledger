package com.hipeteam.autoledger

import android.app.Application
import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.notification.NotificationExtractor
import com.hipeteam.autoledger.parser.ParseResult
import com.hipeteam.autoledger.parser.ParserRegistry
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@Suppress("DEPRECATION")
class NotificationFrameworkTest {
    @Test fun expandedAndroidNotificationExtractsAndParsesObservedBody() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val body = requireNotNull(javaClass.getResource("/fixtures/tpbank/income.txt")).readText(Charsets.UTF_8)
        val notification = Notification.Builder(context, "test_transactions")
            .setContentTitle("TPBank").setContentText("PS:+500.000VND")
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        val sbn = StatusBarNotification(context.packageName, context.packageName, 1, "test", 1000, 0, 0,
            notification, android.os.Process.myUserHandle(), 1234L)
        val input = NotificationExtractor.extract(sbn, TransactionSource.TPBANK, Instant.parse("2026-10-02T12:00:00Z"))
        assertEquals(body, input.bigText)
        assertEquals("PS:+500.000VND", input.text)
        assertEquals(1234L, input.postTime)
        assertEquals(sbn.key, input.notificationKey)
        assertFalse(input.groupSummary)
        assertEquals(500_000L, (ParserRegistry().parse(input) as ParseResult.Success).transaction.amount)
    }
    @Test fun groupSummaryIsRetainedAsInputButNeverBooked() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val body = requireNotNull(javaClass.getResource("/fixtures/tpbank/income.txt")).readText(Charsets.UTF_8)
        val notification = Notification.Builder(context, "test_transactions").setContentText(body)
            .setGroup("test_group").setGroupSummary(true).setSmallIcon(android.R.drawable.ic_dialog_info).build()
        val sbn = StatusBarNotification(context.packageName, context.packageName, 2, null, 1000, 0, 0,
            notification, android.os.Process.myUserHandle(), 1234L)
        val input = NotificationExtractor.extract(sbn, TransactionSource.TPBANK, Instant.now())
        assertTrue(input.groupSummary)
        assertTrue(ParserRegistry().parse(input) is ParseResult.Failure)
        assertTrue(input.rawText.contains("PS:+500.000VND"))
    }
}
