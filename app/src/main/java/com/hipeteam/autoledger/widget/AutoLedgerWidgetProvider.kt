package com.hipeteam.autoledger.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.hipeteam.autoledger.AutoLedgerApplication
import com.hipeteam.autoledger.MainActivity
import com.hipeteam.autoledger.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class AutoLedgerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.hipeteam.autoledger.action.REFRESH_WIDGET"

        fun updateAll(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, AutoLedgerWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgets(context, appWidgetManager, ids)
            }
        }

        fun updateWidgets(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
            val app = context.applicationContext as? AutoLedgerApplication ?: return
            app.appScope.launch(Dispatchers.IO) {
                try {
                    app.restoreRecovery.await()
                    val zone = com.hipeteam.autoledger.notification.PlanningReminderReceiver.resolveReportingZone(
                        runCatching { app.settings.reportingZone.first() }.getOrNull(),
                        ZoneId.systemDefault(),
                    )
                    val today = LocalDate.now(zone)
                    val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
                    val todayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

                    val thisMonth = YearMonth.now(zone)
                    val monthStart = thisMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val monthEnd = thisMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

                    val hidden = try {
                        app.settings.amountsHidden.first()
                    } catch (_: Exception) {
                        false
                    }

                    val todayTotals = try {
                        app.database.ledgerDao().monthTotals(todayStart, todayEnd).first()
                    } catch (_: Exception) {
                        emptyList()
                    }

                    val monthTotals = try {
                        app.database.ledgerDao().monthTotals(monthStart, monthEnd).first()
                    } catch (_: Exception) {
                        emptyList()
                    }

                    val overallBudget = try {
                        app.database.ledgerDao().budget("")
                    } catch (_: Exception) {
                        null
                    }

                    val todayExpense = todayTotals.firstOrNull { it.type == "EXPENSE" }?.total ?: 0L
                    val monthExpense = monthTotals.firstOrNull { it.type == "EXPENSE" }?.total ?: 0L

                    val locale = Locale.getDefault()
                    val dateFormatter = DateTimeFormatter.ofPattern("d MMM", locale)
                    val dateString = today.format(dateFormatter)

                    val currencySuffix = context.getString(R.string.ui_currency_suffix)
                    val formattedTodayExpense = if (hidden) {
                        "••••••$currencySuffix"
                    } else {
                        formatAmount(todayExpense, locale, currencySuffix)
                    }

                    val (monthLabel, formattedMonthValue, monthColorRes) = if (overallBudget != null && overallBudget.amount > 0) {
                        val remaining = overallBudget.amount - monthExpense
                        if (hidden) {
                            Triple(
                                context.getString(R.string.widget_remaining_budget),
                                "••••••$currencySuffix",
                                R.color.widget_primary
                            )
                        } else if (remaining >= 0) {
                            Triple(
                                context.getString(R.string.widget_remaining_budget),
                                formatAmount(remaining, locale, currencySuffix),
                                R.color.widget_primary
                            )
                        } else {
                            Triple(
                                context.getString(R.string.widget_remaining_budget),
                                context.getString(R.string.widget_over_budget, formatAmount(-remaining, locale, currencySuffix)),
                                R.color.widget_expense
                            )
                        }
                    } else {
                        val value = if (hidden) {
                            "••••••$currencySuffix"
                        } else {
                            formatAmount(monthExpense, locale, currencySuffix)
                        }
                        Triple(
                            context.getString(R.string.widget_month_expense),
                            value,
                            R.color.widget_primary
                        )
                    }

                    val openAppIntent = Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val openAppPendingIntent = PendingIntent.getActivity(
                        context,
                        101,
                        openAppIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val quickRecordIntent = Intent(context, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_QUICK_RECORD
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val quickRecordPendingIntent = PendingIntent.getActivity(
                        context,
                        102,
                        quickRecordIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val views = RemoteViews(context.packageName, R.layout.widget_autoledger).apply {
                        setTextViewText(R.id.widget_header_date, dateString)
                        setTextViewText(R.id.widget_label_today, context.getString(R.string.widget_today_expense))
                        setTextViewText(R.id.widget_value_today, formattedTodayExpense)
                        setTextViewText(R.id.widget_label_month, monthLabel)
                        setTextViewText(R.id.widget_value_month, formattedMonthValue)
                        setTextColor(R.id.widget_value_month, context.getColor(monthColorRes))

                        setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
                        setOnClickPendingIntent(R.id.widget_btn_open_app, openAppPendingIntent)
                        setOnClickPendingIntent(R.id.widget_btn_quick_add, quickRecordPendingIntent)
                    }

                    for (widgetId in appWidgetIds) {
                        appWidgetManager.updateAppWidget(widgetId, views)
                    }
                } catch (_: Exception) {
                    // Safe fallback if database is locked or restoring
                }
            }
        }

        private fun formatAmount(value: Long, locale: Locale, suffix: String): String {
            val formatter = NumberFormat.getIntegerInstance(locale)
            return formatter.format(value) + suffix
        }
    }
}
