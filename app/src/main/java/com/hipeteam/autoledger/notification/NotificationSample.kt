package com.hipeteam.autoledger.notification

import java.time.Instant

/** Sanitized collection artifact; postedAt is delivery time, not a verified transaction time. */
data class NotificationSample(
    val packageName: String,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val postedAt: Instant,
)
