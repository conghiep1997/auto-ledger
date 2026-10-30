package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant

data class NotificationInput(
    val packageName: String,
    val notificationKey: String,
    val postTime: Long,
    val receivedAt: Instant,
    val source: TransactionSource,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    val textLines: List<String> = emptyList(),
    val groupKey: String? = null,
    val groupSummary: Boolean = false,
) {
    // Choose the most complete body; never concatenate duplicate text/bigText amounts.
    val rawText: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val body = listOfNotNull(bigText, text, textLines.takeIf { it.isNotEmpty() }?.joinToString("\n"))
            .maxByOrNull { it.length }.orEmpty()
        listOfNotNull(title?.takeUnless { body.startsWith(it) }, body, subText?.takeUnless { body.contains(it) })
            .filter { it.isNotBlank() }.joinToString("\n")
    }

    val normalizedText: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        com.hipeteam.autoledger.parser.GenericNotificationParser.normalize(rawText)
    }
}
