package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.CaptureIdleMonitor
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class CaptureIdleMonitorTest {
    @Test fun sleepsWhenIdleAndRetriesWithBackoffOnlyWhileWorkRemains() = runBlocking {
        val pending = AtomicBoolean(false)
        val calls = AtomicInteger(0)
        val monitor = CaptureIdleMonitor(
            baseDelayMs = 20L,
            maxDelayMs = 80L,
            hasPendingWork = { pending.get() },
            onRetry = {
                if (calls.incrementAndGet() >= 2) pending.set(false)
            }
        )
        val job = launch { monitor.run() }
        try {
            kotlinx.coroutines.delay(60L)
            // No wakeups when idle
            assertEquals(0, calls.get())
            // Nudge when work arrives
            pending.set(true)
            monitor.nudge()
            kotlinx.coroutines.delay(120L)
            assertEquals(2, calls.get())
            // After pending becomes false, monitor parks again without polling
            kotlinx.coroutines.delay(80L)
            assertEquals(2, calls.get())
        } finally {
            monitor.close()
            job.cancel()
        }
    }
}
