package com.hipeteam.autoledger

import android.app.Application
import androidx.room.Room
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.settings.SettingsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect

open class AutoLedgerApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val captureStatus = MutableStateFlow("")
    val captureConnected = MutableStateFlow(false)
    val captureWaiting = MutableStateFlow(0)
    val captureQuarantined = MutableStateFlow(0)
    protected open fun createDatabase(): AutoLedgerDatabase = com.hipeteam.autoledger.security.EncryptedDatabase.create(this)
    val database by lazy { createDatabase() }
    internal val captureInbox by lazy { com.hipeteam.autoledger.notification.CaptureInbox(this) }
    val notifications by lazy { NotificationRepository(database,extendedSources = { settings.extendedSources.first() },invalidateIntake = { captureInbox.clear(); captureWaiting.value = 0; captureQuarantined.value = 0 },
        onOrderFailure = { captureStatus.value = com.hipeteam.autoledger.i18n.tr(com.hipeteam.autoledger.R.string.order_decision_failed) }) }
    val ledger by lazy { com.hipeteam.autoledger.data.repository.LedgerRepository(database,cacheDir) }
    val settings by lazy { SettingsRepository(this) }
    internal val captureRecovery by lazy {
        com.hipeteam.autoledger.notification.CaptureRecovery(captureInbox,notifications,
            sources = { settings.captureSources.first() },ready = { restoreRecovery.await() },
            waiting = { captureWaiting.value = it; captureQuarantined.value = captureInbox.quarantined().size })
    }
    suspend fun recoverCapturedNotifications() = captureRecovery.recover()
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
        if (captureStatus.value.isEmpty()) captureStatus.value = getString(R.string.status_not_connected)
        database.invalidationTracker.addObserver(object : androidx.room.InvalidationTracker.Observer("transactions", "budgets") {
            override fun onInvalidated(tables: Set<String>) {
                com.hipeteam.autoledger.widget.AutoLedgerWidgetProvider.updateAll(this@AutoLedgerApplication)
            }
        })
        appScope.launch {
            settings.amountsHidden.collect {
                com.hipeteam.autoledger.widget.AutoLedgerWidgetProvider.updateAll(this@AutoLedgerApplication)
            }
        }
        com.hipeteam.autoledger.widget.AutoLedgerWidgetProvider.updateAll(this)
        appScope.launch {
            settings.remindersEnabled.collect { enabled -> com.hipeteam.autoledger.notification.PlanningReminderReceiver.schedule(this@AutoLedgerApplication,enabled) }
        }
        captureWaiting.value = captureInbox.pending().size
        captureQuarantined.value = captureInbox.quarantined().size
        appScope.launch { try { restoreRecovery.await(); database.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values); recoverCapturedNotifications() } catch (e: CancellationException) { throw e } catch (_: Exception) {
            captureStatus.value = getString(R.string.status_resume_failed)
        } }
    }
}
