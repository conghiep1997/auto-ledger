package com.hipeteam.autoledger

import android.app.Application
import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.parser.*
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],application=Application::class)
class ParserSampleTest {
    @Test fun collectionPreservesFieldsAndDoesNotClaimSupportOrShareNotificationKey() {
        val input = NotificationInput("test.bank","private-notification-key",1,Instant.EPOCH,TransactionSource.TPBANK,
            title="Synthetic title",text="Email test@example.com",bigText="Unknown financial layout",subText="Synthetic detail",textLines=listOf("line one","line two"))
        val fixture = JSONObject(ParserSample.prepare(input,"1.2.3",1))
        assertEquals("1.2.3",fixture.getString("appVersion"))
        assertEquals("Synthetic title",fixture.getString("title"))
        assertTrue(fixture.getString("text").contains("[EMAIL]"))
        assertEquals(2,fixture.getJSONArray("textLines").length())
        assertFalse(fixture.toString().contains(input.notificationKey))
        assertFalse(fixture.getBoolean("reviewed"))
        assertEquals("REQUIRES_MANUAL_REVIEW",fixture.getString("expectedResult"))
        assertTrue(ParserRegistry().parse(input) is ParseResult.Failure)
    }
}
