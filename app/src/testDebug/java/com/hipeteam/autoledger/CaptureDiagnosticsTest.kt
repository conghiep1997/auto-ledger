package com.hipeteam.autoledger

import android.app.Application
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.diagnostics.DiagnosticEvent
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.ParserRegistry
import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONObject
import java.time.Instant
import kotlinx.coroutines.flow.first

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = Application::class)
class CaptureDiagnosticsTest {
    @Before fun reset() { CaptureDiagnostics.clear() }
    @After fun cleanup() { CaptureDiagnostics.clear() }
    @Test fun unrelatedNotificationsDoNotEvictParserDiagnostics() {
        CaptureDiagnostics.record(DiagnosticEvent.PARSER_RESULT,status = "AMBIGUOUS",reason = "GENERIC_UNCLEAR_AMOUNT")
        repeat(500) { CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "SOURCE_NOT_ENABLED") }
        assertEquals(1,CaptureDiagnostics.events.value.size)
        assertEquals("PARSER_RESULT",JSONObject(CaptureDiagnostics.events.value.single()).getString("event"))
        assertEquals(500L,JSONObject(CaptureDiagnostics.report()).getLong("ignoredNotificationCount"))
        CaptureDiagnostics.clear()
        assertEquals(0L,CaptureDiagnostics.ignoredNotifications.value)
    }
    @Test fun manualRevisionLogsCommittedReviewOutcome() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context,com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
        try {
            val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db,
                extendedSources = { listOf(ExtendedSource("test.bank","Test bank")) })
            val input = NotificationInput("test.bank","revision",1,Instant.now(),TransactionSource.TPBANK,text = "Unclear +50.000 VND")
            repo.ingest(input)
            val raw = repo.raw.first()
            repo.confirmNotification(raw.single().id,com.hipeteam.autoledger.data.repository.ManualEntry("EXPENSE","DEBIT",50000L,null,"Confirmed"))
            CaptureDiagnostics.clear()
            repo.ingest(input.copy(text = "Payment successful 42000 VND"))
            val committed = CaptureDiagnostics.events.value.map(::JSONObject).single { it.getString("event") == "PARSE_COMMITTED" }
            assertEquals("AMBIGUOUS",committed.getString("status"))
            assertEquals("MANUAL_REVISION_REVIEW",committed.getString("reason"))
            assertTrue(committed.has("parserVersion"))
        } finally { db.close() }
    }
    @Test fun parserLogsFallbackAndResultWithoutNotificationContent() {
        val input = NotificationInput("test.bank","private-key",1,Instant.now(),TransactionSource.TPBANK,
            text = "Payment successful 42000 VND")
        ParserRegistry().parseAttempt(input,listOf(ExtendedSource("test.bank","Private label")))
        val events = CaptureDiagnostics.events.value.map(::JSONObject)
        assertEquals(listOf("PARSER_FALLBACK","PARSER_RESULT"),events.map { it.getString("event") })
        assertEquals("PARSED",events.last().getString("status"))
        val report = CaptureDiagnostics.report()
        listOf("42000","private-key","Private label","Payment successful").forEach { assertFalse(report.contains(it)) }
        assertEquals("com.hipeteam.autoledger.debug",JSONObject(report).getString("applicationId"))
    }
    @Test fun logRejectsFreeTextReasonsAndExceptionMessages() {
        CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR,packageName = "private account 1234",
            reason = "Account 1234 has balance 42000",error = IllegalStateException("secret financial text"))
        val event = JSONObject(CaptureDiagnostics.events.value.single())
        assertFalse(event.has("package"))
        assertEquals("REDACTED",event.getString("reason"))
        assertEquals("IllegalStateException",event.getString("errorClass"))
        assertFalse(CaptureDiagnostics.report().contains("secret financial text"))
    }
    @Test fun logKeepsOnlyLatestTwoHundredEventsAndCanBeCleared() {
        repeat(205) { CaptureDiagnostics.record(DiagnosticEvent.PARSER_RESULT,parserVersion = it) }
        val events = CaptureDiagnostics.events.value
        assertEquals(200,events.size)
        assertEquals(5,JSONObject(events.first()).getInt("parserVersion"))
        assertEquals(204,JSONObject(events.last()).getInt("parserVersion"))
        CaptureDiagnostics.clear()
        assertTrue(CaptureDiagnostics.events.value.isEmpty())
    }

    @Test fun safeDiagnosticBufferEnforcesRedactionWithoutLogcatCallback() {
        val buffer = com.hipeteam.autoledger.diagnostics.SafeDiagnosticBuffer(maxEvents = 5)
        buffer.record(DiagnosticEvent.WORKER_ERROR, packageName = "com.bank.app",
            reason = "PROCESSING_LOOP_ERROR", error = IllegalStateException("sensitive 999,000 VND"))
        val item = JSONObject(buffer.events.value.single())
        assertEquals("WORKER_ERROR", item.getString("event"))
        assertEquals("com.bank.app", item.getString("package"))
        assertEquals("PROCESSING_LOOP_ERROR", item.getString("reason"))
        assertEquals("IllegalStateException", item.getString("errorClass"))
        assertFalse(buffer.report().contains("999,000"))
    }
}
