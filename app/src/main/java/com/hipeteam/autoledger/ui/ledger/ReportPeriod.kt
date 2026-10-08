package com.hipeteam.autoledger.ui.ledger

import java.time.*
import java.time.temporal.TemporalAdjusters

enum class ReportPeriod { DAY, WEEK, MONTH, YEAR, CUSTOM }

data class ReportRange(val period: ReportPeriod = ReportPeriod.MONTH, val date: LocalDate = LocalDate.now(),
    val endDate: LocalDate = date) {
    fun dates(): Pair<LocalDate,LocalDate> = when(period) {
        ReportPeriod.DAY -> date to date.plusDays(1)
        ReportPeriod.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusWeeks(1) }
        ReportPeriod.MONTH -> date.withDayOfMonth(1).let { it to it.plusMonths(1) }
        ReportPeriod.YEAR -> date.withDayOfYear(1).let { it to it.plusYears(1) }
        ReportPeriod.CUSTOM -> { require(endDate >= date); date to endDate.plusDays(1) }
    }
    fun bounds(zone: ZoneId): Pair<Long,Long> = dates().let { (start,end) ->
        start.atStartOfDay(zone).toInstant().toEpochMilli() to end.atStartOfDay(zone).toInstant().toEpochMilli()
    }
    fun buckets(zone: ZoneId): List<com.hipeteam.autoledger.data.repository.TimeBucket> {
        val (start,end) = dates()
        val boundaries = if(period == ReportPeriod.DAY) {
            val first = start.atStartOfDay(zone).toInstant()
            val last = end.atStartOfDay(zone).toInstant()
            generateSequence(first) { it.plusSeconds(7200).takeIf { next -> next < last } }.toList() + last
        } else {
            val days = java.time.temporal.ChronoUnit.DAYS.between(start,end)
            val count = when(period) { ReportPeriod.YEAR -> 12; ReportPeriod.CUSTOM -> minOf(days,12).toInt(); else -> days.toInt() }
            (0..count).map { index ->
                (if(period == ReportPeriod.YEAR) start.plusMonths(index.toLong()) else start.plusDays(days*index/count)).atStartOfDay(zone).toInstant()
            }
        }
        return boundaries.distinct().zipWithNext { a,b -> com.hipeteam.autoledger.data.repository.TimeBucket(a.toEpochMilli(),b.toEpochMilli()) }
    }
    fun shift(delta: Long): ReportRange {
        val next = when(period) {
            ReportPeriod.DAY -> date.plusDays(delta)
            ReportPeriod.WEEK -> date.plusWeeks(delta)
            ReportPeriod.MONTH -> date.plusMonths(delta)
            ReportPeriod.YEAR -> date.plusYears(delta)
            ReportPeriod.CUSTOM -> date.plusDays(Math.multiplyExact(java.time.temporal.ChronoUnit.DAYS.between(date,endDate)+1,delta))
        }
        return copy(date = next,endDate = endDate.plusDays(java.time.temporal.ChronoUnit.DAYS.between(date,next)))
    }
}
