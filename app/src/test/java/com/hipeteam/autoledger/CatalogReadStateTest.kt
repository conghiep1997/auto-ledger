package com.hipeteam.autoledger

import com.hipeteam.autoledger.ui.ledger.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CatalogReadStateTest {
    @Test fun failedReadHasExplicitErrorAndRetryResubscribesToTheSource() = runBlocking {
        val retry = MutableStateFlow(0)
        var reads = 0
        val states = mutableListOf<CatalogReadState<String>>()
        val source = flow {
            reads++
            if (reads == 1) {
                emit(listOf("previous value"))
                throw IOException("Controlled read failure")
            }
            emit(listOf("recovered value"))
            awaitCancellation()
        }
        val job = launch { source.readCatalog(retry).collect { states.add(it) } }
        try {
            withTimeout(2000) { while(states.lastOrNull()?.status != CatalogReadStatus.ERROR) yield() }
            assertTrue(states.last().values.isEmpty())
            assertTrue(states.any { it.status == CatalogReadStatus.READY && it.values == listOf("previous value") })
            retry.value++
            withTimeout(2000) { while(states.last().status != CatalogReadStatus.READY) yield() }
            assertEquals(2,reads)
            assertEquals(listOf("recovered value"),states.last().values)
            assertEquals(2,states.count { it.status == CatalogReadStatus.LOADING })
        } finally { job.cancelAndJoin() }
    }

    @Test
    fun cancellationIsNotConvertedToAReadError() = runBlocking {
        val states = flow<List<String>> { throw CancellationException("Controlled cancellation") }
            .readCatalog(flowOf(0)).toList()
        assertTrue(states.none { it.status == CatalogReadStatus.ERROR })
    }
}
