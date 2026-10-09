package com.hipeteam.autoledger.notification

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** Bounded pending writes. Rejection is explicit; accepted events are never evicted. */
internal class CaptureQueue<T>(scope: CoroutineScope, capacity: Int = 128,
    private val onFailure: (Exception) -> Unit,
    private val onItemFailure: (T, Exception) -> Unit = { _, _ -> }, consume: suspend (T) -> Unit) {
    private val queue = Channel<T>(capacity)
    private val worker: Job = scope.launch {
        for (item in queue) {
            for (attempt in 0..2) {
                try { consume(item); break }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    if (attempt == 2) { onItemFailure(item,e); onFailure(e) } else delay(250L shl attempt)
                }
            }
        }
    }
    fun submit(item: T): Boolean = queue.trySend(item).isSuccess
    fun close() { queue.close(); worker.cancel() }
}
