package com.hipeteam.autoledger.notification

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Bounded pending writes. Rejection is explicit; accepted events are never evicted. */
internal class CaptureQueue<T>(scope: CoroutineScope, capacity: Int = 128,
    private val onFailure: (Exception) -> Unit, consume: suspend (T) -> Unit) {
    private val queue = Channel<T>(capacity)
    private val worker: Job = scope.launch {
        for (item in queue) {
            try { consume(item) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { onFailure(e) }
        }
    }
    fun submit(item: T): Boolean = queue.trySend(item).isSuccess
    fun close() { queue.close(); worker.cancel() }
}
