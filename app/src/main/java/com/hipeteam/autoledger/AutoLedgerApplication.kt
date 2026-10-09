package com.hipeteam.autoledger

import android.app.Application
import androidx.room.Room
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.settings.SettingsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

open class AutoLedgerApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val captureStatus = MutableStateFlow("Chưa kết nối dịch vụ thông báo")
    val captureConnected = MutableStateFlow(false)
    val captureWaiting = MutableStateFlow(0)
    protected open fun createDatabase(): AutoLedgerDatabase = com.hipeteam.autoledger.security.EncryptedDatabase.create(this)
    val database by lazy { createDatabase() }
    internal val captureInbox by lazy { com.hipeteam.autoledger.notification.CaptureInbox(this) }
    val notifications by lazy { NotificationRepository(database,extendedSources = { settings.extendedSources.first() },invalidateIntake = { captureInbox.clear(); captureWaiting.value = 0 }) }
    val ledger by lazy { com.hipeteam.autoledger.data.repository.LedgerRepository(database,cacheDir) }
    val settings by lazy { SettingsRepository(this) }
    val backup by lazy { com.hipeteam.autoledger.backup.EncryptedBackup(database,notifications,settings,cacheDir) }
    private var recoveryTask: Deferred<Unit>? = null
    val restoreRecovery: Deferred<Unit> get() = synchronized(this) {
        recoveryTask?.takeUnless { it.isCancelled } ?: appScope.async {
            backup.recoverInterruptedRestore(); notifications.completeLearnedSources(settings)
        }.also { recoveryTask = it }
    }
    override fun onCreate() {
        super.onCreate()
        // Remove interrupted exports from a previous process before new exports can start.
        cacheDir.listFiles()?.filter { it.name.startsWith("ledger-export-") && it.name.endsWith(".csv") }?.forEach { it.delete() }
        cacheDir.listFiles()?.filter { it.name.startsWith("ledger-backup-") && it.name.endsWith(".albk") }?.forEach { it.delete() }
        com.hipeteam.autoledger.i18n.AppText.initialize(this)
        captureWaiting.value = captureInbox.pending().size
        appScope.launch { try { restoreRecovery.await(); database.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values); notifications.resumePending() } catch (e: CancellationException) { throw e } catch (_: Exception) {
            captureStatus.value = "Không thể xử lý dữ liệu đã lưu. Kiểm tra dung lượng và thử lại."
        } }
    }
}
