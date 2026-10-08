package com.hipeteam.autoledger

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hipeteam.autoledger.data.db.TransactionEntity
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.security.EncryptedDatabase
import com.hipeteam.autoledger.transaction.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedPerformanceTest {
    @Test fun encryptedTenThousandRecordReadsRemainBounded() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "performance-${System.nanoTime()}.db"
        val database = EncryptedDatabase.create(context,name,"$name.legacy")
        try {
            val dao = database.ledgerDao()
            val seed = TransactionEntity(identity="synthetic",source="TPBANK",accountType="BANK_ACCOUNT",accountIdentifier="****0000",
                transactionTime=1,direction="DEBIT",amount=100,currency="VND",balance=null,availableBalance=null,
                description="Synthetic benchmark",counterparty=null,transactionId=null,category=null,rawText="Synthetic evidence only",
                parserVersion=1,createdAt=1,updatedAt=1,timestampOrigin="SOURCE",parsedType="EXPENSE")
            database.withTransaction { repeat(10000) { dao.insertTransaction(seed.copy(identity="synthetic-$it",transactionTime=it.toLong())) } }
            val repository = LedgerRepository(database)
            val output = JSONObject().put("records",10000).put("environment","Android SQLCipher on-disk, synthetic data")
            suspend fun timed(name: String,block: suspend () -> Unit) {
                val started = System.nanoTime(); block(); output.put(name,(System.nanoTime()-started)/1000000.0)
            }
            timed("first_page_ms") { assertEquals(50,repository.history(HistoryFilter()).first().size) }
            timed("deep_page_190_ms") { assertEquals(50,repository.history(HistoryFilter(page=190)).first().size) }
            timed("aggregate_ms") { assertEquals(1000000L,AccountingTotals.fromTotals(repository.totals(Long.MIN_VALUE,Long.MAX_VALUE).first()).expenses) }
            val plans = org.json.JSONArray()
            database.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN SELECT id FROM transactions WHERE transactionTime>=0 AND transactionTime<10000 ORDER BY transactionTime DESC,id DESC LIMIT 50 OFFSET 9500").use {
                while(it.moveToNext()) plans.put(it.getString(3))
            }
            output.put("time_ordering_query_plan",plans)
            val file = File(context.cacheDir,"performance/encrypted-reads.json")
            file.parentFile?.mkdirs(); file.writeText(output.toString(2))
        } finally {
            database.close(); context.deleteDatabase(name)
            File(context.noBackupFilesDir,"$name.key").delete()
            File(context.noBackupFilesDir,"$name.key.bak").delete()
        }
    }
}
