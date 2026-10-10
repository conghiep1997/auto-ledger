package com.hipeteam.autoledger

import com.hipeteam.autoledger.source.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceHealthTest {
    @Test fun duplicateMappingIsDiagnosedEvenWhenAnExtendedSourceWouldAcceptIt() {
        assertEquals(SourceHealth.CONFLICT, sourceHealth("test.bank",
            mapOf(TransactionSource.VIB to "test.bank",TransactionSource.TPBANK to "test.bank"),
            listOf(ExtendedSource("test.bank","Bank")),setOf("test.bank")))
    }
    @Test fun visibleAppDoesNotMakeInvalidMomoMappingTrusted() {
        assertEquals(SourceHealth.REJECTED, sourceHealth("test.wallet",
            mapOf(TransactionSource.MOMO to "test.wallet"),emptyList(),setOf("test.wallet")))
    }
    @Test fun missingAppIsReportedAsNotVisibleRatherThanReady() {
        assertEquals(SourceHealth.NOT_VISIBLE, sourceHealth("test.bank",
            mapOf(TransactionSource.VIB to "test.bank"),emptyList(),emptySet()))
    }
    @Test fun disabledExtendedSourceIsNotAccepted() {
        assertEquals(SourceHealth.REJECTED, sourceHealth("test.bank",emptyMap(),
            listOf(ExtendedSource("test.bank","Bank",enabled = false)),setOf("test.bank")))
    }
    @Test fun selectedVisibleSourceIsReadyAndBlankMappingsDoNotConflict() {
        assertEquals(SourceHealth.READY, sourceHealth("test.bank",
            mapOf(TransactionSource.VIB to "test.bank",TransactionSource.TPBANK to ""),emptyList(),setOf("test.bank")))
    }
}
