package com.hipeteam.autoledger.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint

internal object AutoLedgerMigrations {
    fun recoverSourcePackages(db: SupportSQLiteDatabase) {
        db.execSQL("""UPDATE transactions SET sourcePackage=(
            SELECT CASE WHEN COUNT(DISTINCT r.packageName)=1 THEN MIN(r.packageName) ELSE NULL END
            FROM transaction_raw_links l JOIN raw_notifications r ON r.id=l.rawId WHERE l.transactionId=transactions.id)
            WHERE sourcePackage IS NULL""")
        db.query("SELECT id,accountIdentifier FROM transactions WHERE sourcePackage IS NULL AND source='GENERIC' AND accountIdentifier IS NOT NULL").use { cursor ->
            while (cursor.moveToNext()) {
                val pkg = cursor.getString(1).substringBefore("#card:")
                if (Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(pkg)) {
                    db.execSQL("UPDATE transactions SET sourcePackage=? WHERE id=?", arrayOf<Any>(pkg, cursor.getLong(0)))
                }
            }
        }
    }

    fun recoverOrderBookingStates(db: SupportSQLiteDatabase) {
        db.execSQL("""UPDATE transactions SET bookingState='PROVISIONAL' WHERE entryOrigin='PARSER'
            AND EXISTS(SELECT 1 FROM transaction_raw_links l JOIN raw_notifications r ON r.id=l.rawId
                WHERE l.transactionId=transactions.id AND r.reason='ORDER_AUTO_RECORDED')
            AND NOT EXISTS(SELECT 1 FROM transfer_links x WHERE x.transactionId=transactions.id)""")
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN bookingState TEXT NOT NULL DEFAULT 'CONFIRMED'")
            recoverSourcePackages(db)
            recoverOrderBookingStates(db)
            db.execSQL("CREATE TABLE account_checkpoints (id TEXT NOT NULL PRIMARY KEY, balance INTEGER NOT NULL, asOf INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE recurring_payments (recurringId TEXT NOT NULL, dueDate TEXT NOT NULL, transactionId INTEGER NOT NULL, PRIMARY KEY(recurringId,dueDate), FOREIGN KEY(transactionId) REFERENCES transactions(id) ON DELETE CASCADE)")
            db.execSQL("CREATE UNIQUE INDEX index_recurring_payments_transactionId ON recurring_payments(transactionId)")
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN sourcePackage TEXT")
            db.execSQL("CREATE INDEX index_transactions_sourcePackage ON transactions(sourcePackage)")
            recoverSourcePackages(db)
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS budgets (categoryId TEXT NOT NULL PRIMARY KEY, amount INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS recurring_entries (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, amount INTEGER NOT NULL, categoryId TEXT NOT NULL, accountName TEXT NOT NULL, nextDate TEXT NOT NULL, period TEXT NOT NULL, anchorDay INTEGER NOT NULL, anchorMonth INTEGER NOT NULL, enabled INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS pending_learn (id INTEGER NOT NULL PRIMARY KEY, sourceJson TEXT NOT NULL, FOREIGN KEY(id) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_notifications_packageName_id ON raw_notifications(packageName,id)")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN manualEventIdentity TEXT")
            db.query("""SELECT t.id,r.packageName,r.notificationKey,r.postTime FROM transactions t
                JOIN transaction_raw_links l ON l.transactionId=t.id JOIN raw_notifications r ON r.id=l.rawId
                WHERE t.entryOrigin='MANUAL' ORDER BY t.id,r.id""").use { cursor ->
                val assigned = mutableSetOf<Long>()
                val identities = mutableSetOf<String>()
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val identity = TransactionFingerprint.hash(cursor.getString(1), cursor.getString(2), cursor.getLong(3).toString())
                    if (id !in assigned && identities.add(identity)) {
                        db.execSQL("UPDATE transactions SET manualEventIdentity=? WHERE id=?", arrayOf<Any>(identity, id))
                        assigned.add(id)
                    }
                }
            }
            db.execSQL("CREATE UNIQUE INDEX index_transactions_manualEventIdentity ON transactions(manualEventIdentity)")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE raw_notifications ADD COLUMN reviewState TEXT NOT NULL DEFAULT 'OPEN'")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_notifications_reviewState_parseStatus ON raw_notifications(reviewState,parseStatus)")
            db.execSQL("ALTER TABLE transactions ADD COLUMN entryOrigin TEXT NOT NULL DEFAULT 'PARSER'")
        }
    }

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN parsedCategory TEXT")
            db.execSQL("UPDATE transactions SET parsedCategory = category")
            db.execSQL("CREATE TABLE IF NOT EXISTS categories (id TEXT NOT NULL, name TEXT NOT NULL, isDefault INTEGER NOT NULL, enabled INTEGER NOT NULL, PRIMARY KEY(id))")
            db.execSQL("CREATE TABLE IF NOT EXISTS category_rules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId TEXT NOT NULL, pattern TEXT NOT NULL, operator TEXT NOT NULL, source TEXT, priority INTEGER NOT NULL, enabled INTEGER NOT NULL)")
            DefaultCategories.values.forEach { db.execSQL("INSERT OR IGNORE INTO categories (id,name,isDefault,enabled) VALUES (?,?,1,1)", arrayOf(it.id, it.name)) }
        }
    }
}
