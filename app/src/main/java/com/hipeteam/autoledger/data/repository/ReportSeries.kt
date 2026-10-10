package com.hipeteam.autoledger.data.repository

import androidx.sqlite.db.SimpleSQLiteQuery
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import kotlinx.coroutines.flow.map

data class TimeBucket(val start: Long,val end: Long)
data class BucketTotal(val bucket: Int,val type: String,val total: Long)
data class ChartPoint(val interval: TimeBucket,val income: Long = 0,val expense: Long = 0,val refund: Long = 0)

/** Aggregate in SQLite; never load individual transactions to draw a chart. */
fun reportSeries(db: AutoLedgerDatabase,buckets: List<TimeBucket>) : kotlinx.coroutines.flow.Flow<List<ChartPoint>> {
    require(buckets.size in 1..31)
    require(buckets.all { it.start < it.end } && buckets.zipWithNext().all { (a,b) -> a.end == b.start })
    val cases = buckets.dropLast(1).mapIndexed { index,_ -> "WHEN t.transactionTime < ? THEN $index" }.joinToString(" ")
    val bucket = if(cases.isEmpty()) "0" else "CASE $cases ELSE ${buckets.lastIndex} END"
    val args = buckets.dropLast(1).map { it.end } + listOf(buckets.first().start,buckets.last().end)
    val query = SimpleSQLiteQuery("""SELECT $bucket AS bucket,
        COALESCE(t.typeOverride,t.parsedType) AS type,SUM(t.amount) AS total
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId=t.id
        WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED' AND t.transactionTime >= ? AND t.transactionTime < ?
        AND COALESCE(l.kind,'') != 'INTERNAL_TRANSFER'
        AND COALESCE(t.typeOverride,t.parsedType) IN ('INCOME','EXPENSE','REFUND')
        GROUP BY bucket,type ORDER BY bucket""",args.toTypedArray())
    return db.ledgerDao().reportSeries(query).map { rows ->
        buckets.mapIndexed { index,interval ->
            val group = rows.filter { it.bucket == index }
            ChartPoint(interval,group.firstOrNull { it.type == "INCOME" }?.total ?: 0,
                group.firstOrNull { it.type == "EXPENSE" }?.total ?: 0,group.firstOrNull { it.type == "REFUND" }?.total ?: 0)
        }
    }
}
