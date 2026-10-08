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
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel

class TransactionNotificationListener : NotificationListenerService() {
    private val app get() = application as AutoLedgerApplication
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var selectedPackages: Map<TransactionSource, String> = emptyMap()
    @Volatile private var extendedPackages: List<com.hipeteam.autoledger.source.ExtendedSource> = emptyList()
    private val connected = MutableStateFlow(false)
    // Only wake-up signals are coalesced; every accepted input is committed to Room first.
    private val processingSignals = Channel<Unit>(Channel.CONFLATED)
    private lateinit var captureQueue: CaptureQueue<Pair<NotificationInput,Long>>

    override fun onCreate() {
        super.onCreate()
        captureQueue = CaptureQueue(scope,onFailure = {
            app.captureStatus.value = com.hipeteam.autoledger.i18n.tr(com.hipeteam.autoledger.R.string.capture_write_failed)
        }) { (input,capturedEpoch) ->
            if (SourceDetector.detect(input.packageName,app.settings.sources.first(),app.settings.extendedSources.first()) == input.source &&
                app.notifications.capture(input,capturedEpoch) != null) processingSignals.trySend(Unit)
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
                app.restoreRecovery.await()
                combine(app.settings.sources,app.settings.extendedSources,connected) { selections,extended,active -> Triple(selections,extended,active) }
                    .distinctUntilChanged().collect { (selections,extended,active) ->
                    selectedPackages = selections
                    extendedPackages = extended
                    if (active) captureActiveNotifications()
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { app.captureStatus.value = "Không đọc được cấu hình nguồn thông báo" }
        }
    }

    override fun onListenerConnected() {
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
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = "Dịch vụ bị ngắt; thông báo trong thời gian này có thể bị bỏ lỡ"
        try { requestRebind(ComponentName(this, TransactionNotificationListener::class.java)) }
        catch (_: Exception) { app.captureStatus.value = "Hãy kiểm tra lại quyền truy cập thông báo" }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Reject unrelated apps before allocating a coroutine or extracting financial text.
        val source = SourceDetector.detect(sbn.packageName, selectedPackages,extendedPackages) ?: return
        val capturedEpoch = app.notifications.captureEpoch
        val input = try { NotificationExtractor.extract(sbn, source, Instant.now()) }
        catch (_: Exception) {
            app.captureStatus.value = "Không đọc được thông báo từ nguồn đã chọn"
            return
        }
        if (!CapturePolicy.withinLimits(input)) {
            app.captureStatus.value = "Thông báo quá dài; không lưu để bảo vệ bộ nhớ. Kiểm tra giao dịch trong ứng dụng nguồn."
            return
        }
        if (!CapturePolicy.mayStore(input)) return
        if (!captureQueue.submit(input to capturedEpoch)) {
            app.captureStatus.value = com.hipeteam.autoledger.i18n.tr(com.hipeteam.autoledger.R.string.capture_queue_full)
        }
    }

    override fun onDestroy() {
        connected.value = false
        app.captureConnected.value = false
        app.captureStatus.value = "Dịch vụ thông báo đã dừng"
        scope.cancel()
        captureQueue.close()
        processingSignals.close()
        super.onDestroy()
    }
}
