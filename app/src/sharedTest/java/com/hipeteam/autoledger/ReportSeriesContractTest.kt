package com.hipeteam.autoledger

import androidx.room.Room
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.ui.ledger.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import java.time.*
import java.util.UUID

abstract class ReportSeriesContractTest {
    protected abstract fun context(): android.content.Context
    @Test fun aggregatedSeriesMatchesLedgerAndRespectsBoundariesAndEdits() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        try {
            val ledger = LedgerRepository(db)
            val buckets = ReportRange(ReportPeriod.MONTH,LocalDate.of(2026,3,1)).buckets(ZoneId.of("America/New_York"))
            suspend fun add(type: String,amount: Long,time: Long) = ledger.createManual(UUID.randomUUID().toString(),ManualEntry(type,if(type == "EXPENSE") "DEBIT" else "CREDIT",amount,null,"Chart fixture",time))
            val expense = add("EXPENSE",42000,buckets[7].start)
            add("REFUND",2000,buckets[7].end-1)
            add("INCOME",100000,buckets[8].start)
            add("EXPENSE",999,buckets.last().end)
            val ignored = add("EXPENSE",1000,buckets[7].start)
            ledger.edit(ignored,"EXPENSE",null,"Ignored",true)
            val outgoing = add("EXPENSE",42000,buckets[7].start)
            val incoming = add("INCOME",42000,buckets[7].start)
            db.ledgerDao().linkTransfer(TransferLink(outgoing,"chart-transfer","INTERNAL_TRANSFER",0,"ACTIVE"))
            db.ledgerDao().linkTransfer(TransferLink(incoming,"chart-transfer","INTERNAL_TRANSFER",0,"ACTIVE"))
            val rows = ledger.series(buckets).first()
            assertEquals(31,rows.size)
            assertEquals(42000L,rows[7].expense)
            assertEquals(2000L,rows[7].refund)
            assertEquals(100000L,rows[8].income)
            assertEquals(42000L,rows.sumOf { it.expense })
            assertEquals(0L,rows.first().expense)
            ledger.edit(expense,"TRANSFER",null,"Internal",false,ownershipConfirmed = true)
            assertEquals(0L,ledger.series(buckets).first().sumOf { it.expense })
        } finally { db.close() }
    }
}
