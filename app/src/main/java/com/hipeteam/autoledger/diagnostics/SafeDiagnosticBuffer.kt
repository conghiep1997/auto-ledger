package com.hipeteam.autoledger.diagnostics

import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Metadata only. Never pass notification text, financial values or exception messages. */
internal class SafeDiagnosticBuffer(
    private val maxEvents: Int = 200,
    private val onEventLogged: (String) -> Unit = {},
) {
    private val buffer = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = buffer.asStateFlow()
    private val ignored = MutableStateFlow(0L)
    val ignoredNotifications: StateFlow<Long> = ignored.asStateFlow()
    private val code = Regex("[A-Z][A-Z0-9_]{0,79}")
    private val pkgRegex = Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+")
    private val classRegex = Regex("[A-Za-z0-9_$]{1,80}")

    @Synchronized
    fun record(
        event: DiagnosticEvent,
        packageName: String? = null,
        source: TransactionSource? = null,
        status: String? = null,
        reason: String? = null,
        parserVersion: Int? = null,
        error: Throwable? = null,
    ) {
        if (event == DiagnosticEvent.NOTIFICATION_SKIPPED && reason == "SOURCE_NOT_ENABLED") {
            ignored.value++
            return
        }
        val fields = linkedMapOf<String, Any>("time" to Instant.now().toString(), "event" to event.name)
        packageName?.takeIf { pkgRegex.matches(it) && it.length <= 255 }
            ?.let { fields["package"] = it }
        source?.let { fields["source"] = it.name }
        status?.let { fields["status"] = if (code.matches(it)) it else "REDACTED" }
        reason?.let { fields["reason"] = if (code.matches(it)) it else "REDACTED" }
        parserVersion?.let { fields["parserVersion"] = it }
        error?.let {
            fields["errorClass"] = it.javaClass.simpleName.takeIf { name -> classRegex.matches(name) } ?: "Exception"
        }
        // Every string above is restricted to metadata characters; no Android dependency
        // is needed while pure JVM parser tests exercise the same diagnostic path.
        val line = fields.entries.joinToString(",", "{", "}") { (key, value) ->
            "\"$key\":" + if (value is Int) value.toString() else "\"$value\""
        }
        buffer.value = (buffer.value + line).takeLast(maxEvents)
        onEventLogged(line)
    }

    @Synchronized
    fun clear() {
        buffer.value = emptyList()
        ignored.value = 0L
    }

    fun report(): String = JSONObject()
        .put("applicationId", com.hipeteam.autoledger.BuildConfig.APPLICATION_ID)
        .put("version", com.hipeteam.autoledger.BuildConfig.VERSION_NAME)
        .put("androidSdk", android.os.Build.VERSION.SDK_INT)
        .put("ignoredNotificationCount", ignoredNotifications.value)
        .put("events", JSONArray().apply { events.value.forEach { put(JSONObject(it)) } })
        .toString(2)
}
