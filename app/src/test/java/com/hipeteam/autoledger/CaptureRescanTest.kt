package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.CaptureRescan
import org.junit.Assert.*
import org.junit.Test

class CaptureRescanTest {
    @Test fun failedReadRetriesWithoutAnotherNotificationAndSuccessStopsRetrying() {
        val retry = CaptureRescan()
        var scans = 0
        retry.request()
        retry.retry(true) { scans++; false }
        retry.retry(true) { scans++; true }
        retry.retry(true) { scans++; true }
        assertEquals(2,scans)
    }

    @Test fun exceptionLeavesRequestAvailableForNextAttempt() {
        val retry = CaptureRescan()
        retry.request()
        assertTrue(runCatching { retry.retry(true) { throw IllegalStateException("Synthetic scan failure") } }.isFailure)
        var recovered = false
        retry.retry(true) { recovered = true; true }
        assertTrue(recovered)
    }

    @Test fun newOverflowDuringSuccessfulScanStillRequiresAnotherScan() {
        val retry = CaptureRescan()
        var scans = 0
        retry.request()
        retry.retry(true) { scans++; retry.request(); true }
        retry.retry(true) { scans++; true }
        assertEquals(2,scans)
    }

    @Test fun disconnectAndOverlappingAttemptDoNotConsumePendingWork() {
        val retry = CaptureRescan()
        var scans = 0
        retry.request()
        retry.retry(false) { fail("Disconnected listener scanned"); true }
        retry.retry(true) {
            scans++
            retry.request()
            retry.retry(true) { fail("Overlapping scan started"); true }
            true
        }
        retry.retry(true) { scans++; true }
        assertEquals(2,scans)
    }
}
