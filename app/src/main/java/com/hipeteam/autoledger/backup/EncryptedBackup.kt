package com.hipeteam.autoledger.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.io.*
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.coroutineContext

/** Versioned logical archive; no device key is exported and provider IO is outside snapshot creation. */
class EncryptedBackup(private val db: AutoLedgerDatabase,private val notifications: NotificationRepository,
    private val settings: SettingsRepository,private val directory: File, private val maxRows: Long = MAX_ROWS) {
    private val restoreMutex = kotlinx.coroutines.sync.Mutex()
    companion object {
        private val MAGIC = byteArrayOf(65,76,66,75,0,0,0,1)
        private const val ITERATIONS = 600000
        private const val MAX_ROWS = 1000000L
        private const val MAX_ARCHIVE = 16L * 1024 * 1024
        private const val MAX_CONTENT = 64L * 1024 * 1024
        private const val MAX_FIELD_CHARS = 262144
        private val LEGACY_TABLES = listOf("categories","category_rules","transactions","raw_notifications","transaction_raw_links","transfer_links")
    }
    private val PLANNING_TABLES = LEGACY_TABLES + listOf("budgets","recurring_entries")
    private val TABLES = PLANNING_TABLES + listOf("account_checkpoints","recurring_payments")
    private fun key(password: CharArray,salt: ByteArray): SecretKeySpec {
        require(password.size in 12..256) { "BACKUP_PASSWORD" }
        val spec = PBEKeySpec(password,salt,ITERATIONS,256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try { SecretKeySpec(bytes,"AES") } finally { bytes.fill(0) }
        } finally { spec.clearPassword() }
    }
    private fun cipher(mode: Int,key: SecretKeySpec,header: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode,key,GCMParameterSpec(128,header.copyOfRange(28,40))); updateAAD(header)
    }
    private class LimitedInput(input: InputStream,private val limit: Long): FilterInputStream(input) {
        private var count = 0L
        private fun record(size: Int): Int { if(size > 0) { count += size; require(count <= limit) { "BACKUP_TOO_LARGE" } }; return size }
        override fun read(): Int = super.read().also { if(it >= 0) record(1) }
        override fun read(bytes: ByteArray,offset: Int,length: Int): Int = record(`in`.read(bytes,offset,length))
    }
    private class LimitedOutput(output: OutputStream,private val limit: Long = MAX_ARCHIVE): FilterOutputStream(output) {
        private var count = 0L
        override fun write(value: Int) { count++; require(count <= limit) { "BACKUP_TOO_LARGE" }; out.write(value) }
        override fun write(bytes: ByteArray,offset: Int,length: Int) {
            count += length; require(count <= limit) { "BACKUP_TOO_LARGE" }; out.write(bytes,offset,length)
        }
    }

    suspend fun export(output: OutputStream,password: CharArray) = withContext(Dispatchers.IO) {
        val file = File.createTempFile("ledger-backup-",".albk",directory)
        try {
            val random = SecureRandom()
            val salt = ByteArray(16).also(random::nextBytes)
            val nonce = ByteArray(12).also(random::nextBytes)
            val header = MAGIC + byteArrayOf(0,9,39,(-64).toByte()) + salt + nonce // 600000, big endian
            val secret = key(password,salt)
            file.outputStream().use { raw ->
                val limited = LimitedOutput(raw)
                limited.write(header)
                JsonWriter(OutputStreamWriter(LimitedOutput(GZIPOutputStream(CipherOutputStream(limited,cipher(Cipher.ENCRYPT_MODE,secret,header))),MAX_CONTENT),Charsets.UTF_8)).use { writer ->
                    db.withTransaction {
                        writer.beginObject().name("version").value(4L).name("schema").value(7L)
                        writer.name("extendedSources").value(com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(settings.extendedSources.first()))
                        writer.name("tables").beginObject()
                        val connection = db.openHelper.writableDatabase
                        var totalRows = 0L
                        for(table in TABLES) {
                            writer.name(table).beginArray()
                            connection.query("SELECT * FROM $table ORDER BY " + if(table == "transaction_raw_links") "rawId" else if(table == "transfer_links") "transactionId" else if(table == "budgets") "categoryId" else if(table == "recurring_payments") "recurringId,dueDate" else "id").use { cursor ->
                                var rows = 0
                                while(cursor.moveToNext()) {
                                    require(++totalRows <= maxRows) { "BACKUP_TOO_LARGE" }
                                    if(++rows % 100 == 0) coroutineContext.ensureActive()
                                    writer.beginObject()
                                    for(index in 0 until cursor.columnCount) {
                                        writer.name(cursor.getColumnName(index))
                                        when(cursor.getType(index)) {
                                            android.database.Cursor.FIELD_TYPE_NULL -> writer.nullValue()
                                            android.database.Cursor.FIELD_TYPE_INTEGER -> writer.value(cursor.getLong(index))
                                            android.database.Cursor.FIELD_TYPE_STRING -> {
                                                val value = cursor.getString(index)
                                                require(value.length <= MAX_FIELD_CHARS) { "BACKUP_TOO_LARGE" }
                                                writer.value(value)
                                            }
                                            else -> error("Unexpected database value")
                                        }
                                    }
                                    writer.endObject()
                                }
                            }
                            writer.endArray()
                        }
                        writer.endObject().endObject()
                    }
                }
            }
            // The temporary file is already encrypted, including if the process is killed.
            output.use { destination -> file.inputStream().use { input -> copy(input,destination) } }
        } finally { file.delete(); password.fill('\u0000') }
    }

    private suspend fun copy(input: InputStream,output: OutputStream) {
        val buffer = ByteArray(32768)
        while(true) {
            coroutineContext.ensureActive()
            val size = input.read(buffer)
            if(size < 0) break
            output.write(buffer,0,size)
        }
    }

    suspend fun restore(input: InputStream,password: CharArray) = restoreMutex.withLock { withContext(Dispatchers.IO) {
        val file = File.createTempFile("ledger-backup-",".albk",directory)
        try {
            input.use { source -> file.outputStream().use { copy(LimitedInput(source,MAX_ARCHIVE),it) } }
            val header = ByteArray(40)
            file.inputStream().use { DataInputStream(it).readFully(header) }
            require(header.copyOfRange(0,8).contentEquals(MAGIC) && header.copyOfRange(8,12).contentEquals(byteArrayOf(0,9,39,(-64).toByte()))) { "BACKUP_FORMAT" }
            val secret = key(password,header.copyOfRange(12,28))
            // Authenticate and structurally validate the entire archive before changing sources/history.
            parse(file,header,secret,null)
            coroutineContext.ensureActive()
            recoverInterruptedRestoreUnlocked()
            val oldSources = settings.sources.first()
            val oldExtended = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(settings.extendedSources.first())
            writeRestoreJournal(oldSources,oldExtended)
            try {
                notifications.replaceHistory {
                    settings.disableSources()
                    val connection = db.openHelper.writableDatabase
                    for(table in TABLES.asReversed()) connection.execSQL("DELETE FROM $table")
                    parse(file,header,secret,connection)
                    connection.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { "BACKUP_RELATIONS" } }
                    connection.query("""SELECT COUNT(*) FROM transactions WHERE amount<=0 OR currency!='VND'
                        OR id<=0 OR source NOT IN ('TPBANK','VIB','MOMO','GENERIC','UNKNOWN')
                        OR direction NOT IN ('CREDIT','DEBIT') OR status NOT IN ('ACTIVE','IGNORED') OR bookingState NOT IN ('CONFIRMED','PROVISIONAL')
                        OR COALESCE(typeOverride,parsedType) NOT IN ('INCOME','EXPENSE','REFUND','TRANSFER','UNKNOWN')
                        OR (COALESCE(typeOverride,parsedType) IN ('INCOME','REFUND') AND direction!='CREDIT')
                        OR (COALESCE(typeOverride,parsedType)='EXPENSE' AND direction!='DEBIT')""").use {
                        require(it.moveToFirst() && it.getLong(0)==0L) { "BACKUP_VALUES" }
                    }
                    connection.query("""SELECT COUNT(*) FROM transfer_links GROUP BY pairId
                        HAVING COUNT(*)!=2 OR COUNT(DISTINCT kind)!=1""").use { require(!it.moveToFirst()) { "BACKUP_RELATIONS" } }
                    connection.query("""SELECT pairId FROM transfer_links l JOIN transactions t ON t.id=l.transactionId
                        GROUP BY pairId HAVING MIN(t.amount)!=MAX(t.amount) OR COUNT(DISTINCT t.currency)!=1
                        OR (MIN(l.kind)='INTERNAL_TRANSFER' AND COUNT(DISTINCT t.direction)!=2)
                        OR (MIN(l.kind)='DUPLICATE_EVIDENCE' AND COUNT(DISTINCT t.direction)!=1)""").use { require(!it.moveToFirst()) { "BACKUP_RELATIONS" } }
                    connection.query("""SELECT COUNT(*) FROM transfer_links WHERE kind NOT IN ('INTERNAL_TRANSFER','DUPLICATE_EVIDENCE')
                        OR previousStatus NOT IN ('ACTIVE','IGNORED') OR pairId=''""").use { require(it.moveToFirst() && it.getLong(0)==0L) { "BACKUP_RELATIONS" } }
                    connection.query("""SELECT COUNT(*) FROM category_rules r LEFT JOIN categories c ON c.id=r.categoryId
                        WHERE c.id IS NULL OR r.operator NOT IN ('CONTAINS','EQUALS') OR length(trim(r.pattern)) NOT BETWEEN 1 AND 200
                        OR r.enabled NOT IN (0,1) OR (r.source IS NOT NULL AND r.source NOT IN ('TPBANK','VIB','MOMO','GENERIC'))""").use { require(it.moveToFirst() && it.getLong(0)==0L) { "BACKUP_VALUES" } }
                    connection.query("""SELECT COUNT(*) FROM raw_notifications WHERE id<=0 OR attempts<0
                        OR source NOT IN ('TPBANK','VIB','MOMO','GENERIC','UNKNOWN') OR reviewState NOT IN ('OPEN','DISMISSED','CONFIRMED')
                        OR parseStatus NOT IN ('PENDING','PARSED','UNSUPPORTED','INVALID','AMBIGUOUS','RETRYABLE_ERROR')""").use { require(it.moveToFirst() && it.getLong(0)==0L) { "BACKUP_VALUES" } }
                    db.ledgerDao().seedCategories(com.hipeteam.autoledger.data.db.DefaultCategories.values)
                    connection.execSQL("DELETE FROM backup_restore_journal")
                }
            } catch (error: Throwable) {
                withContext(kotlinx.coroutines.NonCancellable) { recoverInterruptedRestoreUnlocked() }
                throw error
            }
        } finally { file.delete(); password.fill('\u0000') }
    } }

    // The journal survives a rolled-back restore; successful replacement deletes it in
    // the SAME SQLite transaction. It is internal recovery metadata, never in archives.
    private fun journalDatabase(): SupportSQLiteDatabase = db.openHelper.writableDatabase.also {
        it.execSQL("CREATE TABLE IF NOT EXISTS backup_restore_journal (id INTEGER PRIMARY KEY CHECK(id=1), sources TEXT NOT NULL)")
    }
    internal fun writeRestoreJournal(sources: Map<com.hipeteam.autoledger.source.TransactionSource,String>,extended: String = "[]") {
        val json = org.json.JSONObject()
        sources.forEach { (source,value) -> json.put(source.name,value) }
        json.put("extended",extended)
        journalDatabase().execSQL("INSERT OR REPLACE INTO backup_restore_journal(id,sources) VALUES(1,?)", arrayOf(json.toString()))
    }
    suspend fun recoverInterruptedRestore() = restoreMutex.withLock {
        withContext(Dispatchers.IO) { recoverInterruptedRestoreUnlocked() }
    }
    private suspend fun recoverInterruptedRestoreUnlocked() {
        val connection = journalDatabase()
        val encoded = connection.query("SELECT sources FROM backup_restore_journal WHERE id=1").use {
            if(it.moveToFirst()) it.getString(0) else null
        } ?: return
        val json = org.json.JSONObject(encoded)
        val sources = com.hipeteam.autoledger.source.TransactionSource.entries
            .filter { it != com.hipeteam.autoledger.source.TransactionSource.UNKNOWN && it != com.hipeteam.autoledger.source.TransactionSource.GENERIC }
            .associateWith { json.getString(it.name) }
        settings.restoreSources(sources)
        settings.restoreExtendedSources(json.optString("extended","[]"))
        connection.execSQL("DELETE FROM backup_restore_journal")
    }

    private suspend fun parse(file: File,header: ByteArray,key: SecretKeySpec,connection: SupportSQLiteDatabase?) {
        val schemaConnection = connection ?: db.openHelper.readableDatabase
        val definitions = TABLES.associateWith { table ->
            schemaConnection.query("PRAGMA table_info($table)").use { cursor -> buildList {
                while(cursor.moveToNext()) add(Triple(cursor.getString(1),cursor.getString(2),cursor.getInt(3)!=0))
            } }
        }
        file.inputStream().use { input ->
            DataInputStream(input).readFully(ByteArray(40))
            val decrypted = CipherInputStream(input,cipher(Cipher.DECRYPT_MODE,key,header))
            JsonReader(InputStreamReader(LimitedInput(GZIPInputStream(decrypted),MAX_CONTENT),Charsets.UTF_8)).use { reader ->
                reader.beginObject()
                require(reader.nextName()=="version") { "BACKUP_FORMAT" }
                val version = reader.nextLong()
                require(version in 1L..4L) { "BACKUP_FORMAT" }
                require(reader.nextName()=="schema" && reader.nextLong()==when(version) { 1L -> 4L; 2L -> 5L; 3L -> 6L; else -> 7L }) { "BACKUP_FORMAT" }
                var restoredExtended: String? = null
                if(version >= 2L) {
                    require(reader.nextName()=="extendedSources") { "BACKUP_FORMAT" }
                    val encoded = reader.nextString()
                    require(encoded.length <= MAX_FIELD_CHARS) { "BACKUP_TOO_LARGE" }
                    restoredExtended = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(encoded).map { it.copy(enabled = false) })
                }
                require(reader.nextName()=="tables") { "BACKUP_FORMAT" }
                reader.beginObject()
                var count = 0L
                for(table in when(version) { 1L -> LEGACY_TABLES; 2L,3L -> PLANNING_TABLES; else -> TABLES }) {
                    require(reader.nextName()==table) { "BACKUP_FORMAT" }
                    reader.beginArray()
                    val fields = definitions.getValue(table)
                    val names = fields.map { it.first }
                    val statement = connection?.compileStatement("INSERT INTO $table (${names.joinToString(",")}) VALUES (${names.joinToString(",") { "?" }})")
                    try {
                        while(reader.hasNext()) {
                            coroutineContext.ensureActive(); require(++count <= maxRows) { "BACKUP_TOO_LARGE" }
                            reader.beginObject()
                            val values = mutableMapOf<String,Any?>()
                            while(reader.hasNext()) {
                                val name = reader.nextName()
                                require(name in names && !values.containsKey(name)) { "BACKUP_FORMAT" }
                                val value: Any? = when(reader.peek()) {
                                    JsonToken.NULL -> { reader.nextNull(); null }
                                    JsonToken.NUMBER -> reader.nextLong()
                                    JsonToken.STRING -> reader.nextString().also { require(it.length <= MAX_FIELD_CHARS) { "BACKUP_TOO_LARGE" } }
                                    else -> error("BACKUP_FORMAT")
                                }
                                values[name] = value
                            }
                            reader.endObject()
                            if(version < 3L && table == "transactions") {
                                require("sourcePackage" !in values) { "BACKUP_FORMAT" }
                                values["sourcePackage"] = null
                            }
                            if(version < 4L && table == "transactions") {
                                require("bookingState" !in values) { "BACKUP_FORMAT" }
                                values["bookingState"] = "CONFIRMED"
                            }
                            if(table == "transactions") require(values["bookingState"] in listOf("CONFIRMED","PROVISIONAL")) { "BACKUP_VALUES" }
                            if(table == "account_checkpoints") {
                                val id = values["id"] as String
                                require(id.length in 2..240 && id.contains('|') && (values["asOf"] as Long) in 0..253402300799999L) { "BACKUP_VALUES" }
                            }
                            if(table == "recurring_payments") {
                                java.util.UUID.fromString(values["recurringId"] as String)
                                require(java.time.LocalDate.parse(values["dueDate"] as String).year in 1970..9998 && (values["transactionId"] as Long)>0)
                            }
                            require(values.keys==names.toSet()) { "BACKUP_FORMAT" }
                            for((name,type,required) in fields) {
                                val value = values[name]
                                require((value==null && !required) || (type=="INTEGER" && value is Long) || (type=="TEXT" && value is String)) { "BACKUP_VALUES" }
                            }
                            if(table == "budgets") require((values["amount"] as Long) > 0 && (values["categoryId"] as String).length <= 200) { "BACKUP_VALUES" }
                            if(table == "recurring_entries") {
                                com.hipeteam.autoledger.data.repository.RecurringDates.validate(com.hipeteam.autoledger.data.db.RecurringEntryEntity(values["id"] as String,values["name"] as String,values["type"] as String,values["amount"] as Long,values["categoryId"] as String,values["accountName"] as String,values["nextDate"] as String,values["period"] as String,(values["anchorDay"] as Long).toInt(),(values["anchorMonth"] as Long).toInt(),(values["enabled"] as Long)==1L))
                                require(values["enabled"] in listOf(0L,1L) && (values["anchorDay"] as Long) in 1L..31L && (values["anchorMonth"] as Long) in 1L..12L)
                            }
                            if(statement != null) {
                                statement.clearBindings()
                                names.forEachIndexed { index,name -> when(val value = values[name]) {
                                    null -> statement.bindNull(index+1)
                                    is Long -> statement.bindLong(index+1,value)
                                    is String -> statement.bindString(index+1,value)
                                } }
                                statement.executeInsert()
                            }
                        }
                    } finally { statement?.close() }
                    reader.endArray()
                }
                reader.endObject(); reader.endObject()
                require(reader.peek()==JsonToken.END_DOCUMENT) { "BACKUP_FORMAT" }
                if(connection != null) com.hipeteam.autoledger.data.db.AutoLedgerDatabase.recoverSourcePackages(connection)
                if(connection != null && version < 4L) com.hipeteam.autoledger.data.db.AutoLedgerDatabase.recoverOrderBookingStates(connection)
                if(connection != null && restoredExtended != null) settings.restoreExtendedSources(restoredExtended)
                // Consume the authenticated stream fully even if the gzip decoder read ahead.
                val tail = ByteArray(4096)
                while(decrypted.read(tail)>=0) { coroutineContext.ensureActive() }
            }
        }
    }
}
