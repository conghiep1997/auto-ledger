package com.hipeteam.autoledger.notification

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hipeteam.autoledger.AutoLedgerApplication
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import com.hipeteam.autoledger.diagnostics.CaptureDiagnostics
import com.hipeteam.autoledger.diagnostics.DiagnosticEvent

class TransactionNotificationListener : NotificationListenerService() {
    private val app get() = application as AutoLedgerApplication
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class Arrival(val packageName: String,val epoch: Long,val isRedacted: Boolean,val extract: (TransactionSource) -> NotificationInput)
    private val sourceGate = CaptureSourceGate<Arrival>()
    private val accepted = CaptureDeliveryCache()
    private val retryActive = CaptureRescan()
    private val connected = MutableStateFlow(false)
    // Only wake-up signals are coalesced; captured inputs are retained in the encrypted inbox.
    private val processingSignals = Channel<Unit>(Channel.CONFLATED)
    private lateinit var captureQueue: CaptureQueue<Pair<String,Long>>
    private lateinit var idleMonitor: CaptureIdleMonitor
    private val scheduled = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun schedule(id: String, epoch: Long = app.notifications.captureEpoch) {
        if (!scheduled.add(id)) return
        if (!captureQueue.submit(id to epoch)) scheduled.remove(id)
    }

    private fun replayInbox() {
        val pending = app.captureInbox.pending()
        app.captureWaiting.value = pending.size
        pending.forEach { schedule(it) }
    }

    override fun onCreate() {
        super.onCreate()
        captureQueue = CaptureQueue(scope,onFailure = {
            CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR,error = it)
            app.captureStatus.value = com.hipeteam.autoledger.i18n.tr(com.hipeteam.autoledger.R.string.capture_write_failed)
        },onItemFailure = { (id,_),_ ->
            scheduled.remove(id)
            idleMonitor.nudge()
        }) { (id,capturedEpoch) ->
            if (app.captureRecovery.replay(id,capturedEpoch)) processingSignals.trySend(Unit)
            app.captureWaiting.value = app.captureInbox.pending().size
            scheduled.remove(id)
            retryActiveNotifications()
        }
        idleMonitor = CaptureIdleMonitor(
            hasPendingWork = { connected.value && (retryActive.hasPending || app.captureInbox.pending().isNotEmpty()) },
            onRetry = {
                try { replayInbox(); retryActiveNotifications() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "IDLE_RETRY_FAILED", error = e)
                    app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed)
                }
            },
        )
        scope.launch {
            for (signal in processingSignals) {
                try { app.restoreRecovery.await(); app.notifications.resumePending() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "RESUME_PENDING_FAILED", error = e)
                    app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_processing_failed)
                }
            }
        }
        scope.launch {
            try {
                combine(app.settings.captureSources,connected) { selections,active -> selections to active }
                    .retryWhen { error,_ ->
                        if (error is CancellationException) false else {
                            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.compat_source_retry)
                            kotlinx.coroutines.delay(30_000); true
                        }
                    }.distinctUntilChanged().collect { (selections,active) ->
                    if(sourceGate.current != selections) accepted.clear()
                    sourceGate.configure(selections,::captureArrival)
                    if (active) {
                        try { replayInbox() }
                        catch (e: Exception) {
                            CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "REPLAY_INBOX_FAILED", error = e)
                            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed)
                        }
                        retryActive.request()
                        retryActiveNotifications()
                        idleMonitor.nudge()
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "SOURCE_CONFIG_FAILED", error = e)
                app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_settings_failed)
            }
        }
        scope.launch { idleMonitor.run() }
    }

    override fun onListenerConnected() {
        ListenerHealth.record(this, ListenerHealth.CONNECTED)
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_CONNECTED)
        connected.value = true
        app.captureConnected.value = true
        app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_connected)
        processingSignals.trySend(Unit)
        idleMonitor.nudge()
    }

    private fun captureActiveNotifications(): Boolean {
        if (!connected.value) return false
        return try {
            val notifications = activeNotifications ?: return false
            notifications.forEach(::onNotificationPosted)
            true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "ACTIVE_SCAN_FAILED", error = e)
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_active_failed)
            false
        }
    }

    private fun retryActiveNotifications() {
        retryActive.retry(connected.value,::captureActiveNotifications)
    }

    override fun onListenerDisconnected() {
        ListenerHealth.record(this, ListenerHealth.INTERRUPTED)
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_DISCONNECTED)
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_disconnected)
        try { requestRebind(ComponentName(this, TransactionNotificationListener::class.java)) }
        catch (e: Exception) {
            CaptureDiagnostics.record(DiagnosticEvent.WORKER_ERROR, reason = "REBIND_REQUEST_FAILED", error = e)
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_check_access)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Package settings refer to this Android user; never mix an OEM clone/work profile implicitly.
        if (sbn.user != android.os.Process.myUserHandle()) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "OTHER_PROFILE")
            return
        }
        // Once configuration is loaded, reject unrelated apps before extracting text.
        val sources = sourceGate.current
        val source = sources?.detect(sbn.packageName)
        if(sources != null && source == null) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "SOURCE_NOT_ENABLED")
            return
        }
        val capturedEpoch = app.notifications.captureEpoch
        val receivedAt = Instant.now()
        if(!sourceGate.submit(Arrival(sbn.packageName,capturedEpoch,NotificationExtractor.isRedacted(sbn)) { selected -> NotificationExtractor.extract(sbn,selected,receivedAt) },::captureArrival)) {
            retryActive.request()
            idleMonitor.nudge()
            CaptureDiagnostics.record(DiagnosticEvent.INTAKE_FULL,reason = "STARTUP_BUFFER_FULL")
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.compat_intake_full)
        }
    }

    private fun captureArrival(arrival: Arrival,sources: CaptureSources) {
        val source = sources.detect(arrival.packageName) ?: run {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "SOURCE_NOT_ENABLED")
            return
        }
        val capturedEpoch = arrival.epoch
        if(capturedEpoch != app.notifications.captureEpoch) return
        val input = try { arrival.extract(source) }
        catch (e: Exception) {
            CaptureDiagnostics.record(DiagnosticEvent.INTAKE_ERROR, arrival.packageName, source, reason = "EXTRACT_FAILED", error = e)
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_read_failed)
            return
        }
        if (!CapturePolicy.withinLimits(input)) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "CONTENT_LIMIT")
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_oversized)
            return
        }
        if (arrival.isRedacted) {
            ListenerHealth.record(this, ListenerHealth.SENSITIVE_REDACTED)
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "SENSITIVE_CONTENT_REDACTED")
        }
        if (!CapturePolicy.mayStore(input)) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "AUTHENTICATION_MESSAGE")
            return
        }
        if(sources.extended.any { it.enabled && it.packageName == input.packageName &&
                it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS } &&
            !OrderNotificationPolicy.isRelevant(input)) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "ORDER_NO_MONEY_EVIDENCE")
            return
        }
        if(!WalletNotificationPolicy.accepts(input,sources.extended)) return
        val identity = com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.raw(input)
        if(capturedEpoch != app.notifications.captureEpoch || accepted.contains(identity,capturedEpoch)) return
        try {
            // Commit encrypted intake before returning the callback. Financial text never enters a plaintext spool.
            val id = synchronized(app.captureInbox) {
                if (capturedEpoch != app.notifications.captureEpoch) return
                app.captureInbox.store(input)
            }
            app.captureWaiting.value = app.captureInbox.pending().size
            CaptureDiagnostics.record(if(id == null) DiagnosticEvent.INTAKE_FULL else DiagnosticEvent.INTAKE_STORED,
                input.packageName,input.source)
            if (id == null) {
                retryActive.request()
                idleMonitor.nudge()
                app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.compat_intake_full)
            } else {
                accepted.remember(identity,capturedEpoch)
                schedule(id,capturedEpoch)
            }
        } catch (e: Exception) {
            retryActive.request()
            idleMonitor.nudge()
            CaptureDiagnostics.record(DiagnosticEvent.INTAKE_ERROR,input.packageName,input.source,error = e)
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed)
        }
    }

    override fun onDestroy() {
        ListenerHealth.record(this, ListenerHealth.INTERRUPTED)
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_STOPPED)
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.status_stopped)
        scope.cancel()
        sourceGate.clear()
        captureQueue.close()
        if (::idleMonitor.isInitialized) idleMonitor.close()
        processingSignals.close()
        super.onDestroy()
    }
}
