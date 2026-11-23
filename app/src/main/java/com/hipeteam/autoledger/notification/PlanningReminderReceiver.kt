package com.hipeteam.autoledger.notification

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import com.hipeteam.autoledger.AutoLedgerApplication
import com.hipeteam.autoledger.MainActivity
import com.hipeteam.autoledger.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.time.*

/** Opt-in, inexact daily reminders; never books money and never puts amounts on the lock screen. */
class PlanningReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as AutoLedgerApplication
        app.appScope.launch {
            try {
                val enabled = app.settings.remindersEnabled.first()
                if(intent.action == Intent.ACTION_BOOT_COMPLETED) { schedule(context,enabled); return@launch }
                if(!enabled || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return@launch
                app.restoreRecovery.await()
                val zone = resolveReportingZone(runCatching { app.settings.reportingZone.first() }.getOrNull())
                val today = LocalDate.now(zone)
                val plans = app.ledger.planning.recurring.first()
                val budgets = app.ledger.planning.budgetProgress(YearMonth.from(today),zone).first()
                if(!com.hipeteam.autoledger.data.repository.PlanningReminderPolicy.shouldNotify(plans,budgets,today)) return@launch
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(CHANNEL,context.getString(R.string.trust_reminders),NotificationManager.IMPORTANCE_DEFAULT))
                val launch = PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                manager.notify(6201,Notification.Builder(context,CHANNEL).setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(context.getString(R.string.app_name)).setContentText(context.getString(R.string.trust_reminder_body))
                    .setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(launch).setAutoCancel(true).build())
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { com.hipeteam.autoledger.diagnostics.CaptureDiagnostics.record(com.hipeteam.autoledger.diagnostics.DiagnosticEvent.WORKER_ERROR,error = e) }
            finally { pending.finish() }
        }
    }
    companion object {
        private const val CHANNEL = "planning-reminders"

        internal fun resolveReportingZone(zoneId: String?, fallback: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")): ZoneId =
            zoneId?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallback

        fun schedule(context: Context,enabled: Boolean) {
            val alarm = context.getSystemService(AlarmManager::class.java)
            val intent = PendingIntent.getBroadcast(context,6201,Intent(context,PlanningReminderReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if(!enabled) {
                alarm.cancel(intent)
                context.getSystemService(NotificationManager::class.java).cancel(6201)
                return
            }
            val now = ZonedDateTime.now()
            val morning = now.toLocalDate().atTime(9,0).atZone(now.zone).let { if(it <= now) it.plusDays(1) else it }
            alarm.setInexactRepeating(AlarmManager.RTC_WAKEUP,morning.toInstant().toEpochMilli(),AlarmManager.INTERVAL_DAY,intent)
        }
    }
}
