package com.hipeteam.autoledger.ui.ledger

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

enum class CatalogReadStatus { LOADING, READY, ERROR }

data class CatalogReadState<T>(val values: List<T> = emptyList(), val status: CatalogReadStatus = CatalogReadStatus.LOADING)

/** Retry re-subscribes to Room after a failed read instead of completing the shared flow forever. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Flow<List<T>>.readCatalog(retry: Flow<Int>): Flow<CatalogReadState<T>> =
    retry.flatMapLatest {
        map { CatalogReadState(it, CatalogReadStatus.READY) }
            .onStart { emit(CatalogReadState()) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(CatalogReadState(status = CatalogReadStatus.ERROR))
            }
    }
