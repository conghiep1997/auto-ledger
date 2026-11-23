package com.hipeteam.autoledger.notification

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/**
 * Event-driven retry monitor that parks with zero wakeups while idle and uses
 * bounded exponential backoff only while pending work remains.
 */
internal class CaptureIdleMonitor(
    private val baseDelayMs: Long = 30_000L,
    private val maxDelayMs: Long = 5 * 60_000L,
    private val hasPendingWork: () -> Boolean,
    private val onRetry: suspend () -> Unit,
) {
    private val signal = Channel<Unit>(Channel.CONFLATED)

    fun nudge() {
        signal.trySend(Unit)
    }

    suspend fun run() {
        for (wake in signal) {
            var currentDelayMs = baseDelayMs
            while (hasPendingWork()) {
                delay(currentDelayMs)
                if (!hasPendingWork()) break
                onRetry()
                if (!hasPendingWork()) break
                currentDelayMs = (currentDelayMs * 2L).coerceAtMost(maxDelayMs)
            }
        }
    }

    fun close() {
        signal.close()
    }
}
