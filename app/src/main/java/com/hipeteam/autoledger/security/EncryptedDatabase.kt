package com.hipeteam.autoledger.security

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

object EncryptedDatabase {
    fun create(context: Context,name: String = "autoledger-secure.db",legacyName: String = "autoledger.db"): AutoLedgerDatabase {
        val factory = SupportSQLiteOpenHelper.Factory { configuration -> object : SupportSQLiteOpenHelper {
            private var wal = false
            private val helper = lazy { prepare(context,name,legacyName,configuration).also { it.setWriteAheadLoggingEnabled(wal) } }
            override val databaseName get() = configuration.name
            override val writableDatabase get() = helper.value.writableDatabase
            override val readableDatabase get() = helper.value.readableDatabase
            override fun setWriteAheadLoggingEnabled(enabled: Boolean) { wal = enabled; if(helper.isInitialized()) helper.value.setWriteAheadLoggingEnabled(enabled) }
            override fun close() { if(helper.isInitialized()) helper.value.close() }
        } }
        return Room.databaseBuilder(context,AutoLedgerDatabase::class.java,name)
            .openHelperFactory(factory)
            .addMigrations(AutoLedgerDatabase.MIGRATION_1_2,AutoLedgerDatabase.MIGRATION_2_3,AutoLedgerDatabase.MIGRATION_3_4,AutoLedgerDatabase.MIGRATION_4_5,AutoLedgerDatabase.MIGRATION_5_6,AutoLedgerDatabase.MIGRATION_6_7)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    // Room has checked/migrated the exported schema before removing the legacy copy.
                    if(context.getDatabasePath(legacyName).exists()) check(context.deleteDatabase(legacyName)) { "Could not remove legacy plaintext database" }
                }
            }).build()
    }

    @Synchronized private fun prepare(context: Context,name: String,legacyName: String,
        configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
            System.loadLibrary("sqlcipher")
            val target = context.getDatabasePath(name)
            val key = DatabaseSecret.load(context,name,target.exists())
            migrate(context.getDatabasePath(legacyName),target,key)
            val callback = configuration.callback
            val guarded = object : SupportSQLiteOpenHelper.Callback(callback.version) {
                override fun onConfigure(db: SupportSQLiteDatabase) = callback.onConfigure(db)
                override fun onCreate(db: SupportSQLiteDatabase) = callback.onCreate(db)
                override fun onUpgrade(db: SupportSQLiteDatabase,oldVersion: Int,newVersion: Int) = callback.onUpgrade(db,oldVersion,newVersion)
                override fun onDowngrade(db: SupportSQLiteDatabase,oldVersion: Int,newVersion: Int) = callback.onDowngrade(db,oldVersion,newVersion)
                override fun onOpen(db: SupportSQLiteDatabase) = callback.onOpen(db)
                override fun onCorruption(db: SupportSQLiteDatabase) { error("Encrypted database cannot be opened; preserving existing files") }
            }
            return SupportOpenHelperFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name).callback(guarded).build())
    }

    private fun migrate(legacy: File,target: File,key: ByteArray) {
        if(target.exists() || !legacy.exists()) return
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile,target.name + ".migrating")
        if(temporary.exists()) check(SQLiteDatabase.deleteDatabase(temporary))
        val preserve = net.zetetic.database.DatabaseErrorHandler { _,_ -> error("Legacy database is invalid; preserving financial history") }
        SQLiteDatabase.openOrCreateDatabase(temporary,key,null,preserve).close()
        SQLiteDatabase.openDatabase(legacy.absolutePath,ByteArray(0),null,SQLiteDatabase.OPEN_READWRITE,preserve,null).use { source ->
            val version = source.version
            source.execSQL("ATTACH DATABASE ? AS encrypted KEY ?",arrayOf(temporary.absolutePath,String(key,Charsets.US_ASCII)))
            try {
                source.rawQuery("SELECT sqlcipher_export('encrypted')",emptyArray<String>()).use { check(it.moveToFirst()) }
                source.execSQL("PRAGMA encrypted.user_version = $version")
                source.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",emptyArray<String>()).use { tables ->
                    while(tables.moveToNext()) {
                        val table = "\"" + tables.getString(0).replace("\"","\"\"") + "\""
                        for((left,right) in listOf("main" to "encrypted","encrypted" to "main")) {
                            source.rawQuery("SELECT COUNT(*) FROM (SELECT * FROM $left.$table EXCEPT SELECT * FROM $right.$table)",emptyArray<String>()).use {
                                check(it.moveToFirst() && it.getLong(0) == 0L) { "Encrypted migration content mismatch" }
                            }
                        }
                    }
                }
                source.rawQuery("PRAGMA encrypted.integrity_check",emptyArray<String>()).use { check(it.moveToFirst() && it.getString(0) == "ok") }
            } finally { source.execSQL("DETACH DATABASE encrypted") }
        }
        check(temporary.renameTo(target)) { "Could not commit encrypted migration" }
    }
}
