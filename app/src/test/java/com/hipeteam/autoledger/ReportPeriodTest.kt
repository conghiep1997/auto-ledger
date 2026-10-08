package com.hipeteam.autoledger

import com.hipeteam.autoledger.ui.ledger.*
import org.junit.Test
import org.junit.Assert.*
import java.time.*

class ReportPeriodTest {
    @Test fun skippedCivilDateProducesNoEmptyBuckets() {
        val zone = ZoneId.of("Pacific/Apia")
        val date = LocalDate.of(2011,12,30)
        assertTrue(ReportRange(ReportPeriod.DAY,date).buckets(zone).isEmpty())
        assertTrue(ReportRange(ReportPeriod.CUSTOM,date,date).buckets(zone).isEmpty())
        val range = ReportRange(ReportPeriod.MONTH,date)
        val buckets = range.buckets(zone)
        assertEquals(30,buckets.size)
        assertTrue(buckets.all { it.start < it.end })
        assertTrue(buckets.zipWithNext().all { (a,b) -> a.end == b.start })
        assertEquals(range.bounds(zone).first,buckets.first().start)
        assertEquals(range.bounds(zone).second,buckets.last().end)
    }

    @Test fun chartBucketsPartitionCalendarPeriodsAcrossDstAndLongRanges() {
        val zone = ZoneId.of("America/New_York")
        listOf(ReportRange(ReportPeriod.DAY,LocalDate.of(2026,11,1)),ReportRange(ReportPeriod.MONTH,LocalDate.of(2026,3,8)),
            ReportRange(ReportPeriod.YEAR,LocalDate.of(2024,2,29)),ReportRange(ReportPeriod.CUSTOM,LocalDate.of(2020,1,1),LocalDate.of(2026,10,7))).forEach { range ->
            val buckets = range.buckets(zone)
            val bounds = range.bounds(zone)
            assertTrue(buckets.size in 1..31)
            assertEquals(bounds.first,buckets.first().start)
            assertEquals(bounds.second,buckets.last().end)
            assertTrue(buckets.all { it.start < it.end })
            assertTrue(buckets.zipWithNext().all { (a,b) -> a.end == b.start })
        }
        val days = ReportRange(ReportPeriod.MONTH,LocalDate.of(2026,3,8)).buckets(zone)
        assertEquals(23*3600000L,days[7].end-days[7].start)
    }
    @Test fun localDayHonorsDaylightSavingAndWeekStartsMonday() {
        val date = LocalDate.of(2026,3,8)
        val (start,end) = ReportRange(ReportPeriod.DAY,date).bounds(ZoneId.of("America/New_York"))
        assertEquals(23*3600000L,end-start)
        val week = ReportRange(ReportPeriod.WEEK,LocalDate.of(2026,1,1)).dates()
        assertEquals(LocalDate.of(2025,12,29),week.first)
        assertEquals(LocalDate.of(2026,1,5),week.second)
    }
    @Test fun leapMonthYearAndCustomEndAreExclusive() {
        val date = LocalDate.of(2024,2,29)
        assertEquals(LocalDate.of(2024,3,1),ReportRange(ReportPeriod.MONTH,date).dates().second)
        assertEquals(LocalDate.of(2025,1,1),ReportRange(ReportPeriod.YEAR,date).dates().second)
        val range = ReportRange(ReportPeriod.CUSTOM,date,LocalDate.of(2024,3,2))
        assertEquals(LocalDate.of(2024,3,3),range.dates().second)
        assertEquals(LocalDate.of(2024,3,3),range.shift(1).date)
        assertEquals(LocalDate.of(2024,3,5),range.shift(1).endDate)
    }
}
