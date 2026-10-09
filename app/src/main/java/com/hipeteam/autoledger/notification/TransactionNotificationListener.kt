package com.hipeteam.autoledger.notification

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hipeteam.autoledger.AutoLedgerApplication
import com.hipeteam.autoledger.source.SourceDetector
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
    @Volatile private var selectedPackages: Map<TransactionSource, String> = emptyMap()
    @Volatile private var extendedPackages: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList()
    private val connected = MutableStateFlow(false)
    // Only wake-up signals are coalesced; every accepted input is committed to Room first.
    private val processingSignals = Channel<Unit>(Channel.CONFLATED)
    private lateinit var captureQueue: CaptureQueue<Pair<String,Long>>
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
        },onItemFailure = { (id,_),_ -> scheduled.remove(id) }) { (id,capturedEpoch) ->
            app.restoreRecovery.await()
            if (app.captureInbox.replay(id,app.settings.sources.first(),app.settings.extendedSources.first(),
                capturedEpoch,app.notifications)) processingSignals.trySend(Unit)
            app.captureWaiting.value = app.captureInbox.pending().size
            scheduled.remove(id)
        }
        scope.launch {
            for (signal in processingSignals) {
                try { app.restoreRecovery.await(); app.notifications.resumePending() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { app.captureStatus.value = "Lỗi xử lý dữ liệu; thử xử lý lại trong app" }
            }
        }
        scope.launch {
            try {
                combine(app.settings.sources,app.settings.extendedSources,connected) { selections,extended,active -> Triple(selections,extended,active) }
                    .retryWhen { error,_ ->
                        if (error is CancellationException) false else {
                            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.compat_source_retry)
                            kotlinx.coroutines.delay(30_000); true
                        }
                    }.distinctUntilChanged().collect { (selections,extended,active) ->
                    selectedPackages = selections
                    extendedPackages = extended
                    if (active) {
                        try { replayInbox() }
                        catch (_: Exception) { app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed) }
                        captureActiveNotifications()
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { app.captureStatus.value = "Không đọc được cấu hình nguồn thông báo" }
        }
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                try { replayInbox() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed) }
            }
        }
    }

    override fun onListenerConnected() {
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_CONNECTED)
        connected.value = true
        app.captureConnected.value = true
        app.captureStatus.value = "Đã kết nối dịch vụ thông báo"
        processingSignals.trySend(Unit)
    }

    private fun captureActiveNotifications() {
        if (!connected.value) return
        try { activeNotifications?.forEach(::onNotificationPosted) }
        catch (_: Exception) { app.captureStatus.value = "Không đọc được thông báo đang hiển thị" }
    }

    override fun onListenerDisconnected() {
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_DISCONNECTED)
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = "Dịch vụ bị ngắt; thông báo trong thời gian này có thể bị bỏ lỡ"
        try { requestRebind(ComponentName(this, TransactionNotificationListener::class.java)) }
        catch (_: Exception) { app.captureStatus.value = "Hãy kiểm tra lại quyền truy cập thông báo" }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Package settings refer to this Android user; never mix an OEM clone/work profile implicitly.
        if (sbn.user != android.os.Process.myUserHandle()) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "OTHER_PROFILE")
            return
        }
        // Reject unrelated apps before allocating a coroutine or extracting financial text.
        val source = SourceDetector.detect(sbn.packageName, selectedPackages,extendedPackages) ?: run {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,reason = "SOURCE_NOT_ENABLED")
            return
        }
        val capturedEpoch = app.notifications.captureEpoch
        val input = try { NotificationExtractor.extract(sbn, source, Instant.now()) }
        catch (_: Exception) {
            app.captureStatus.value = "Không đọc được thông báo từ nguồn đã chọn"
            return
        }
        if (!CapturePolicy.withinLimits(input)) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "CONTENT_LIMIT")
            app.captureStatus.value = "Thông báo quá dài; không lưu để bảo vệ bộ nhớ. Kiểm tra giao dịch trong ứng dụng nguồn."
            return
        }
        if (!CapturePolicy.mayStore(input)) {
            CaptureDiagnostics.record(DiagnosticEvent.NOTIFICATION_SKIPPED,input.packageName,input.source,reason = "AUTHENTICATION_MESSAGE")
            return
        }
        try {
            // Commit encrypted intake before returning the callback. Financial text never enters a plaintext spool.
            val id = synchronized(app.captureInbox) {
                if (capturedEpoch != app.notifications.captureEpoch) return
                app.captureInbox.store(input)
            }
            app.captureWaiting.value = app.captureInbox.pending().size
            CaptureDiagnostics.record(if(id == null) DiagnosticEvent.INTAKE_FULL else DiagnosticEvent.INTAKE_STORED,
                input.packageName,input.source)
            if (id == null) app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.compat_intake_full)
            else schedule(id,capturedEpoch)
        } catch (e: Exception) {
            CaptureDiagnostics.record(DiagnosticEvent.INTAKE_ERROR,input.packageName,input.source,error = e)
            app.captureStatus.value = getString(com.hipeteam.autoledger.R.string.capture_write_failed)
        }
    }

    override fun onDestroy() {
        CaptureDiagnostics.record(DiagnosticEvent.LISTENER_STOPPED)
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = "Dịch vụ thông báo đã dừng"
        scope.cancel()
        captureQueue.close()
        processingSignals.close()
        super.onDestroy()
    }
}
