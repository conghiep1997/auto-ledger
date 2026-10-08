package com.hipeteam.autoledger.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant

object NotificationExtractor {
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
