package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.CaptureDeliveryCache
import com.hipeteam.autoledger.notification.CaptureSourceGate
import com.hipeteam.autoledger.notification.CaptureSources
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.Assert.*
import org.junit.Test

class CaptureSourceGateTest {
    private val selected = CaptureSources(mapOf(TransactionSource.VIB to "test.vib"),emptyList())

    @Test fun startupDefersContentExtractionUntilPackageSelectionIsKnown() {
        val gate = CaptureSourceGate<Pair<String,() -> String>>()
        val extracted = mutableListOf<String>()
        val delivered = mutableListOf<String>()
        fun arrival(pkg: String) = pkg to { extracted.add(pkg); "content:$pkg" }
        val deliver: (Pair<String,() -> String>,CaptureSources) -> Unit = { value,sources ->
            if(sources.detect(value.first) != null) delivered.add(value.second())
        }
        gate.submit(arrival("test.vib"),deliver)
        gate.submit(arrival("messaging.app"),deliver)
        assertTrue(extracted.isEmpty())
        gate.configure(selected,deliver)
        assertEquals(listOf("test.vib"),extracted)
        assertEquals(listOf("content:test.vib"),delivered)
        gate.submit(arrival("messaging.app"),deliver)
        assertEquals(listOf("test.vib"),extracted)
    }

    @Test fun earlyCallbackIsDeliveredAfterSourcesLoadEvenIfNotificationWasRemoved() {
        val gate = CaptureSourceGate<String>()
        val received = mutableListOf<String>()
        val deliver: (String,CaptureSources) -> Unit = { value,sources ->
            if(sources.detect(value) != null) received.add(value)
        }
        assertTrue(gate.submit("test.vib",deliver))
        assertTrue(gate.submit("unselected.app",deliver))
        assertTrue(received.isEmpty())
        // Configuration activation does not need the OS active-notifications list.
        gate.configure(selected,deliver)
        assertEquals(listOf("test.vib"),received)
        gate.configure(selected,deliver)
        assertEquals(1,received.size)
    }

    @Test fun startupBufferIsBoundedAndLoadedEmptyConfigurationRejectsUnselectedApps() {
        val gate = CaptureSourceGate<String>(capacity = 1)
        val received = mutableListOf<String>()
        val deliver: (String,CaptureSources) -> Unit = { value,sources ->
            if(sources.detect(value) != null) received.add(value)
        }
        assertTrue(gate.submit("test.vib",deliver))
        assertFalse(gate.submit("overflow",deliver))
        gate.configure(CaptureSources(emptyMap(),emptyList()),deliver)
        assertTrue(received.isEmpty())
        gate.configure(selected,deliver)
        assertTrue(received.isEmpty())
        assertTrue(gate.submit("test.vib",deliver))
        assertEquals(listOf("test.vib"),received)
    }

    @Test fun activeRescanSkipsAcceptedInputsButResetAllowsThemAgain() {
        val cache = CaptureDeliveryCache(capacity = 2)
        cache.remember("accepted",0)
        assertTrue(cache.contains("accepted",0))
        assertFalse(cache.contains("overflow",0))
        assertFalse(cache.contains("accepted",1))
        cache.remember("after-reset",1)
        cache.remember("second",1)
        cache.remember("third",1)
        assertFalse(cache.contains("after-reset",1))
        assertTrue(cache.contains("third",1))
        cache.clear()
        assertFalse(cache.contains("third",1))
    }
}
