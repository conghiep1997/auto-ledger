package com.hipeteam.autoledger

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.data.db.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class DatabaseMigrationTest {
    @Test fun versionOneMigratesWithoutLosingTransactionOverrides() = verifyMigration(1)
    @Test fun versionTwoMigratesWithoutLosingEvidenceAndRules() = verifyMigration(2)
    @Test fun versionThreeMigratesManualEventIdentityWithoutKeepingRawIdentifiers() = verifyMigration(3)
    @Test fun versionFourAddsPlanningWithoutLosingHistory() = verifyMigration(4)
    @Test fun versionFiveRecoversAppIdentityFromEvidence() = verifyMigration(5)
    @Test fun versionSixAddsFinancialTrustWithoutLosingHistory() = verifyMigration(6)
    private fun verifyMigration(oldVersion: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-test-$oldVersion.db"
        context.deleteDatabase(name)
        val schemaFile = listOf(File("schemas/com.hipeteam.autoledger.data.db.AutoLedgerDatabase/$oldVersion.json"),
            File("app/schemas/com.hipeteam.autoledger.data.db.AutoLedgerDatabase/$oldVersion.json")).first { it.exists() }
        val schema = JSONObject(schemaFile.readText()).getJSONObject("database")
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val old = SQLiteDatabase.openOrCreateDatabase(file,null)
        try {
            val entities = schema.getJSONArray("entities")
            for(i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                old.execSQL(entity.getString("createSql").replace("\u0024{TABLE_NAME}",entity.getString("tableName")))
                val indices = entity.optJSONArray("indices") ?: org.json.JSONArray()
                for(j in 0 until indices.length()) old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\u0024{TABLE_NAME}",entity.getString("tableName")))
            }
            old.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            old.execSQL("INSERT INTO room_master_table VALUES(42,?)",arrayOf(schema.getString("identityHash")))
            val tx = (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == "transactions" }
            val fields = tx.getJSONArray("fields")
            val names = (0 until fields.length()).map { fields.getJSONObject(it).getString("columnName") }
            val explicit: Map<String,Any?> = mapOf("id" to 1L,"identity" to "old-one","source" to "MOMO","accountType" to "WALLET",
                "direction" to "CREDIT","amount" to 123L,"currency" to "VND","description" to "old description",
                "rawText" to "old raw","parserVersion" to 2,"parsedType" to "INCOME","typeOverride" to "REFUND",
                "category" to "TRANSFER","categoryOverride" to "FOOD","descriptionOverride" to "edited",
                "status" to "IGNORED","timestampOrigin" to "SOURCE","parsedCategory" to "TRANSFER","entryOrigin" to "MANUAL")
            val values = names.mapIndexed { index,column -> explicit[column] ?: if(fields.getJSONObject(index).optBoolean("notNull",false)) 1L else null }
            old.execSQL("INSERT INTO transactions (${names.joinToString(",")}) VALUES (${names.joinToString(",") { "?" }})",values.toTypedArray())
            val raw = (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == "raw_notifications" }
            val rawFields = raw.getJSONArray("fields")
            val rawNames = (0 until rawFields.length()).map { rawFields.getJSONObject(it).getString("columnName") }
            val rawExplicit: Map<String,Any?> = mapOf("id" to 1L,"deliveryIdentity" to "old-evidence","packageName" to "test.bank",
                "notificationKey" to "old-key","source" to "MOMO","textLines" to "","rawText" to "old raw",
                "parseStatus" to "PARSED","groupSummary" to 0L,"reviewState" to "CONFIRMED")
            val rawValues = rawNames.mapIndexed { index,column -> rawExplicit[column] ?: if(rawFields.getJSONObject(index).optBoolean("notNull",false)) 1L else null }
            old.execSQL("INSERT INTO raw_notifications (${rawNames.joinToString(",")}) VALUES (${rawNames.joinToString(",") { "?" }})",rawValues.toTypedArray())
            old.execSQL("INSERT INTO transaction_raw_links (rawId,transactionId) VALUES (1,1)")
            if(oldVersion == 6) {
                val orderValues = names.mapIndexed { index,column -> when(column) {
                    "id" -> 2L; "identity" -> "old-order"; "entryOrigin" -> "PARSER"; "status" -> "ACTIVE"
                    else -> values[index]
                } }
                old.execSQL("INSERT INTO transactions (${names.joinToString(",")}) VALUES (${names.joinToString(",") { "?" }})",orderValues.toTypedArray())
                val evidence = rawNames.mapIndexed { index,column -> when(column) {
                    "id" -> 2L; "deliveryIdentity" -> "old-order-evidence"; "reason" -> "ORDER_AUTO_RECORDED"
                    else -> rawValues[index]
                } }
                old.execSQL("INSERT INTO raw_notifications (${rawNames.joinToString(",")}) VALUES (${rawNames.joinToString(",") { "?" }})",evidence.toTypedArray())
                old.execSQL("INSERT INTO transaction_raw_links (rawId,transactionId) VALUES (2,2)")
            }
            if(oldVersion >= 2) {
                DefaultCategories.values.forEach { old.execSQL("INSERT INTO categories (id,name,isDefault,enabled) VALUES (?,?,1,1)",arrayOf(it.id,it.name)) }
                old.execSQL("INSERT INTO category_rules (id,categoryId,pattern,operator,source,priority,enabled) VALUES (1,'FOOD','coffee','CONTAINS',NULL,1,1)")
            }
            old.version = oldVersion
        } finally { old.close() }
        val migrated = Room.databaseBuilder(context,AutoLedgerDatabase::class.java,name)
            .addMigrations(AutoLedgerDatabase.MIGRATION_1_2,AutoLedgerDatabase.MIGRATION_2_3,AutoLedgerDatabase.MIGRATION_3_4,AutoLedgerDatabase.MIGRATION_4_5,AutoLedgerDatabase.MIGRATION_5_6,AutoLedgerDatabase.MIGRATION_6_7).build()
        try {
            val t = requireNotNull(migrated.ledgerDao().transaction(1))
            assertEquals(123L,t.amount); assertEquals("REFUND",t.typeOverride)
            assertEquals("test.bank",t.sourcePackage)
            assertEquals("FOOD",t.categoryOverride); assertEquals("edited",t.descriptionOverride)
            assertEquals("IGNORED",t.status); assertEquals("TRANSFER",t.parsedCategory)
            assertEquals("CONFIRMED",t.bookingState)
            if(oldVersion == 6) assertEquals("PROVISIONAL",migrated.ledgerDao().transaction(2)?.bookingState)
            migrated.ledgerDao().saveCheckpoint(AccountCheckpoint("APP|test.bank",1000,0))
            assertEquals(1000L,migrated.ledgerDao().checkpoint("APP|test.bank").first()?.balance)
            assertEquals(if(oldVersion >= 3) "MANUAL" else "PARSER",t.entryOrigin)
            assertEquals(if(oldVersion >= 3) "CONFIRMED" else "OPEN",migrated.ledgerDao().raw(1)?.reviewState)
            if(oldVersion == 3) {
                val event = com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.hash("test.bank","old-key","1")
                assertEquals(event,t.manualEventIdentity)
                migrated.ledgerDao().deleteRaw(1)
                assertEquals(1L,migrated.ledgerDao().manualLineage("test.bank","old-key",1)?.id)
            }
            if(oldVersion != 3) {
                assertEquals("old raw",migrated.ledgerDao().raw(1)?.rawText)
                assertEquals(1,migrated.ledgerDao().evidence(1).size)
            }
            assertEquals(if(oldVersion >= 2) 1 else 0,migrated.ledgerDao().observeRules().first().size)
            assertEquals(DefaultCategories.values.size,migrated.ledgerDao().observeCategories().first().size)
        } finally { migrated.close(); context.deleteDatabase(name) }
    }
}
