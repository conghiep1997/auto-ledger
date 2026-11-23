package com.hipeteam.autoledger.notification

import java.util.concurrent.atomic.AtomicBoolean

/** Consume only the request being attempted; failures and requests during a scan survive. */
internal class CaptureRescan {
    private val pending = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    val hasPending: Boolean get() = pending.get()

    fun request() { pending.set(true) }

    fun retry(connected: Boolean,scan: () -> Boolean) {
        if(!connected || !running.compareAndSet(false,true)) return
        try {
            if(!pending.getAndSet(false)) return
            var completed = false
            try { completed = scan() }
            finally { if(!completed) pending.set(true) }
        } finally { running.set(false) }
    }
}
