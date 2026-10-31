package com.hipeteam.autoledger

import androidx.room.Room
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase

/** SQLCipher's Android native binary and AndroidKeyStore require device tests. */
class TestAutoLedgerApplication : AutoLedgerApplication() {
    override fun createDatabase(): AutoLedgerDatabase {
        deleteDatabase("local-test.db")
        return Room.databaseBuilder(this,AutoLedgerDatabase::class.java,"local-test.db")
            .addMigrations(AutoLedgerDatabase.MIGRATION_1_2,AutoLedgerDatabase.MIGRATION_2_3,AutoLedgerDatabase.MIGRATION_3_4,AutoLedgerDatabase.MIGRATION_4_5,AutoLedgerDatabase.MIGRATION_5_6,AutoLedgerDatabase.MIGRATION_6_7).build()
    }
}
