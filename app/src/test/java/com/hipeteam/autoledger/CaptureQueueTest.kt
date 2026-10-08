package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.CaptureQueue
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class CaptureQueueTest {
    @Test fun stalledWriterRejectsOverflowWithoutEvictingAcceptedEvents() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delivered = CompletableDeferred<Unit>()
        val values = mutableListOf<Int>()
        val queue = CaptureQueue<Int>(this,capacity = 2,onFailure = { throw it }) {
            if (it == 1) { started.complete(Unit); release.await() }
            values.add(it)
            if (it == 3) delivered.complete(Unit)
        }
        assertTrue(queue.submit(1)); started.await()
        assertTrue(queue.submit(2)); assertTrue(queue.submit(3)); assertFalse(queue.submit(4))
        release.complete(Unit); withTimeout(5000) { delivered.await() }
        assertEquals(listOf(1,2,3),values)
        queue.close(); assertFalse(queue.submit(5))
    }
    @Test fun failedWriteIsReportedAndNextEventStillRuns() = runBlocking {
        val delivered = CompletableDeferred<Unit>()
        var failures = 0
        val queue = CaptureQueue<Int>(this,onFailure = { failures++ }) {
            if (it == 1) error("storage failure") else delivered.complete(Unit)
        }
        queue.submit(1); queue.submit(2)
        withTimeout(5000) { delivered.await() }
        assertEquals(1,failures); queue.close()
    }
}
