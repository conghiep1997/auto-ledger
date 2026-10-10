package com.hipeteam.autoledger.notification

import com.hipeteam.autoledger.source.ExtendedSource
import com.hipeteam.autoledger.source.SourceDetector
import com.hipeteam.autoledger.source.TransactionSource

/** Both source lists must come from the same DataStore snapshot. Null means not loaded. */
internal data class CaptureSources(
    val selected: Map<TransactionSource, String>,
    val extended: List<ExtendedSource>,
) {
    fun detect(packageName: String) = SourceDetector.detect(packageName,selected,extended)
}

/** A bounded, memory-only startup buffer. Unselected inputs never reach persistent storage. */
internal class CaptureSourceGate<T>(private val capacity: Int = 128) {
    @Volatile var current: CaptureSources? = null
        private set
    private val pending = ArrayDeque<T>()

    fun submit(item: T, deliver: (T,CaptureSources) -> Unit): Boolean {
        val sources = synchronized(this) {
            current ?: run {
                if(pending.size >= capacity) return false
                pending.addLast(item)
                return true
            }
        }
        deliver(item,sources)
        return true
    }

    fun configure(sources: CaptureSources, deliver: (T,CaptureSources) -> Unit) {
        val waiting = synchronized(this) {
            current = sources
            pending.toList().also { pending.clear() }
        }
        waiting.forEach { deliver(it,sources) }
    }

    @Synchronized fun clear() { pending.clear(); current = null }
}

/** Avoid refilling intake with the same active notifications during overflow recovery. */
internal class CaptureDeliveryCache(private val capacity: Int = 512) {
    private val accepted = LinkedHashSet<String>()
    private var epoch = -1L
    @Synchronized fun clear() { accepted.clear(); epoch = -1L }
    @Synchronized fun contains(identity: String,currentEpoch: Long): Boolean {
        if(epoch != currentEpoch) { accepted.clear(); epoch = currentEpoch }
        return identity in accepted
    }
    @Synchronized fun remember(identity: String,currentEpoch: Long) {
        contains(identity,currentEpoch)
        accepted.add(identity)
        while(accepted.size > capacity) accepted.remove(accepted.first())
    }
}
