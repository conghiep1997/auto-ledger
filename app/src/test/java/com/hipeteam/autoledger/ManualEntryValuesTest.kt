package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.repository.ManualEntryValues
import org.junit.Assert.*
import org.junit.Test

class ManualEntryValuesTest {
    @Test fun acceptsWholeVndAndRejectsAmbiguousAmounts() {
        assertEquals(50000L,ManualEntryValues.amount("50.000"))
        assertEquals(Long.MAX_VALUE,ManualEntryValues.amount(Long.MAX_VALUE.toString()))
        listOf("0","-50000","50.00","1,2","1.000,000","9223372036854775808","VND 50000").forEach { assertNull(ManualEntryValues.amount(it)) }
    }
    @Test fun rejectsInvalidDatesAndAmbiguousOrMissingWallClockTimes() {
        assertNotNull(ManualEntryValues.time("2026-10-03","14:05","Asia/Ho_Chi_Minh"))
        assertNull(ManualEntryValues.time("2026-02-30","14:05","Asia/Ho_Chi_Minh"))
        assertNull(ManualEntryValues.time("2026-10-03","24:00","Asia/Ho_Chi_Minh"))
        assertNull(ManualEntryValues.time("2026-11-01","01:30","America/New_York"))
        assertNull(ManualEntryValues.time("2026-03-08","02:30","America/New_York"))
    }
}
