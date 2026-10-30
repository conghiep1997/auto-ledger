package com.hipeteam.autoledger.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant

object NotificationExtractor {
    private val sensitivePatterns = listOf(
        "noi dung nhay cam", "noi dung bi an", "an noi dung", "hidden content", "sensitive content"
    )

    fun isRedacted(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val full = "$title $text $bigText".lowercase()
        return (text.isEmpty() && bigText.isEmpty() && title.isNotEmpty()) || sensitivePatterns.any { full.contains(it) }
    }

    fun extract(sbn: StatusBarNotification, source: TransactionSource, receivedAt: Instant): NotificationInput {
        val notification = sbn.notification
        val extras = notification.extras
        fun field(key: String): String? = extras.getCharSequence(key)?.toString()
        return NotificationInput(
            packageName = sbn.packageName,
            notificationKey = sbn.key,
            postTime = sbn.postTime,
            receivedAt = receivedAt,
            source = source,
            title = field(Notification.EXTRA_TITLE),
            text = field(Notification.EXTRA_TEXT),
            bigText = field(Notification.EXTRA_BIG_TEXT),
            subText = field(Notification.EXTRA_SUB_TEXT),
            textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty(),
            groupKey = sbn.groupKey,
            groupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        )
    }
}
