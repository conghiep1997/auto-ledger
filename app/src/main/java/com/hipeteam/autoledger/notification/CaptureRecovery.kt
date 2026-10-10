package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.data.repository.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared by startup, the listener and manual recovery; one replay owns an intake file at a time. */
internal class CaptureRecovery(
    private val inbox: CaptureInbox,
    private val repository: NotificationRepository,
    private val sources: suspend () -> CaptureSources,
    private val ready: suspend () -> Unit = {},
    private val waiting: (Int) -> Unit = {},
) {
    private val replayLock = Mutex()

    suspend fun replay(id: String,epoch: Long): Boolean = withContext(Dispatchers.IO) {
        ready()
        replayLock.withLock {
            try { inbox.replay(id,epoch,repository,sources) }
            finally { waiting(inbox.pending().size) }
        }
    }

    suspend fun recover() = withContext(Dispatchers.IO) {
        ready()
        var failure: Exception? = null
        replayLock.withLock {
            // Freeze file identities before any suspending settings read. New arrivals belong
            // to the next batch, whose configuration cannot predate those arrivals.
            val (epoch,pending) = synchronized(inbox) { repository.captureEpoch to inbox.pending() }
            try {
                for(id in pending) {
                    try { inbox.replay(id,epoch,repository,sources) }
                    catch(e: CancellationException) { throw e }
                    catch(e: Exception) { if(failure == null) failure = e }
                }
            } finally { waiting(inbox.pending().size) }
        }
        // Healthy events must progress even if a different encrypted file cannot be read.
        repository.resumePending()
        failure?.let { throw it }
    }
}
