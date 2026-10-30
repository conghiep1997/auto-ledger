package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.hipeteam.autoledger.backup.EncryptedBackup
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.*
import java.time.Instant

abstract class BackupContractTest {
    @Test fun plansAndLearnedSourcesRestoreWithCaptureDisabled() = runBlocking {
        val planning = LedgerRepository(db).planning
        planning.saveBudget(BudgetEntity("FOOD",200000))
        val plan = RecurringEntryEntity(java.util.UUID.randomUUID().toString(),"Rent","EXPENSE",100000,"","","2026-10-01","MONTH",1,10)
        planning.saveRecurring(plan)
        val rule = com.hipeteam.autoledger.parser.GenericNotificationParser.learn("Operation 42000 VND","42000",com.hipeteam.autoledger.transaction.model.TransactionType.EXPENSE)
        settings.saveExtendedSource(com.hipeteam.autoledger.source.ExtendedSource("test.extra","Extra",rules = listOf(rule)))
        val saved = archive()
        notifications.clearAll()
        settings.removeExtendedSource("test.extra")
        backup.restore(ByteArrayInputStream(saved),password())
        assertEquals(200000L,planning.budgets.first().single().amount)
        assertEquals(plan,planning.recurring.first().single())
        val restored = settings.extendedSources.first().single()
        assertFalse(restored.enabled)
        assertEquals(listOf(rule),restored.rules)
    }
    protected abstract fun context(): Context
    @Test fun legacySchemaFiveArchiveRecoversAppAndRetainsItAfterEvidenceCleanup() = runBlocking {
        val rawId = requireNotNull(notifications.capture(sample("legacy")))
        notifications.confirmNotification(rawId,ManualEntry("EXPENSE","DEBIT",100,"FOOD","Synthetic"))
        val bytes = archive()
        val header = bytes.copyOfRange(0,40)
        val spec = javax.crypto.spec.PBEKeySpec(password(),header.copyOfRange(12,28),600000,256)
        val key = javax.crypto.spec.SecretKeySpec(javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")
        spec.clearPassword()
        val decrypt = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(javax.crypto.Cipher.DECRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,header.copyOfRange(28,40))); updateAAD(header)
        }
        val json = org.json.JSONObject(java.util.zip.GZIPInputStream(ByteArrayInputStream(decrypt.doFinal(bytes.copyOfRange(40,bytes.size)))).bufferedReader().use { it.readText() })
        json.put("version",2).put("schema",5)
        json.getJSONObject("tables").apply { remove("account_checkpoints"); remove("recurring_payments") }
        json.getJSONObject("tables").getJSONArray("transactions").getJSONObject(0).apply {
            remove("sourcePackage"); remove("bookingState"); put("accountIdentifier",org.json.JSONObject.NULL)
        }
        val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        nonce.copyInto(header,28)
        val encrypt = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(javax.crypto.Cipher.ENCRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,nonce)); updateAAD(header)
        }
        val legacy = ByteArrayOutputStream().also { output ->
            output.write(header)
            java.util.zip.GZIPOutputStream(javax.crypto.CipherOutputStream(output,encrypt)).use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
        }.toByteArray()
        backup.restore(ByteArrayInputStream(legacy),password())
        assertEquals("test.bank",db.ledgerDao().transaction(1)?.sourcePackage)
        notifications.cleanupRaw(Long.MAX_VALUE)
        val current = archive()
        backup.restore(ByteArrayInputStream(current),password())
        assertEquals("APP|test.bank",LedgerRepository(db).accountGroups(false).first().single().key)
    }
    private lateinit var db: AutoLedgerDatabase
    @Test fun financialTrustMetadataSurvivesEncryptedRoundTrip() = runBlocking {
        val ledger = LedgerRepository(db)
        val due = java.time.LocalDate.of(2024,1,15)
        val plan = com.hipeteam.autoledger.data.db.RecurringEntryEntity(java.util.UUID.randomUUID().toString(),"Rent","EXPENSE",50000,"","",due.toString(),"MONTH",15,1)
        ledger.planning.saveRecurring(plan)
        val id = ledger.planning.post(plan.id,plan.nextDate,java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
        ledger.saveCheckpoint("UNKNOWN|Cash",123000,0)
        val old = requireNotNull(db.ledgerDao().transaction(id))
        db.ledgerDao().updateTransaction(old.copy(bookingState = "PROVISIONAL"))
        val bytes = archive()
        notifications.clearAll()
        assertNull(ledger.checkpoint("UNKNOWN|Cash").first())
        backup.restore(ByteArrayInputStream(bytes),password())
        assertEquals(123000L,ledger.checkpoint("UNKNOWN|Cash").first()?.balance)
        assertEquals(id,db.ledgerDao().recurringPayment(plan.id,plan.nextDate)?.transactionId)
        assertEquals("PROVISIONAL",db.ledgerDao().transaction(id)?.bookingState)
        assertEquals(id,ledger.planning.post(plan.id,plan.nextDate,java.time.ZoneId.of("Asia/Ho_Chi_Minh")))
        assertEquals(1,ledger.history(com.hipeteam.autoledger.data.repository.HistoryFilter()).first().size)
    }
    private lateinit var notifications: NotificationRepository
    private lateinit var settings: SettingsRepository
    private lateinit var backup: EncryptedBackup
    private fun password() = "synthetic-passphrase-only".toCharArray()
    private fun sample(key: String) = NotificationInput("test.bank",key,1,Instant.EPOCH,TransactionSource.TPBANK,
        title = "Synthetic private title",text = "Unclear synthetic financial evidence +50.000 VND")
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        notifications = NotificationRepository(db); settings = SettingsRepository(context()); settings.reset()
        db.ledgerDao().seedCategories(DefaultCategories.values)
        backup = EncryptedBackup(db,notifications,settings,context().cacheDir)
    }
    @After fun close() = runBlocking { settings.reset(); db.close() }
    private suspend fun archive(): ByteArray {
        val output = ByteArrayOutputStream(); val secret = password()
        backup.export(output,secret); assertTrue(secret.all { it=='\u0000' }); return output.toByteArray()
    }
    @Test fun standaloneCashEntryRestoresWithoutNotificationEvidence() = runBlocking {
        val ledger = LedgerRepository(db)
        val id = ledger.createManual(java.util.UUID.randomUUID().toString(),ManualEntry("EXPENSE","DEBIT",42000,"FOOD","Cash meal",
            Instant.parse("2026-10-07T04:00:00Z").toEpochMilli(),accountName = "Cash wallet"))
        val saved = archive()
        notifications.clearAll()
        backup.restore(ByteArrayInputStream(saved),password())
        val restored = ledger.detail(id)
        assertEquals("MANUAL",restored.transaction.entryOrigin)
        assertEquals("Cash wallet",restored.transaction.accountIdentifier)
        assertEquals(42000L,restored.transaction.amount)
        assertTrue(restored.raw.isEmpty())
        assertEquals(id,ledger.history(HistoryFilter(account = "UNKNOWN|Cash wallet")).first().single().id)
    }
    @Test fun interruptedRestoreRecoversSourcesAndRecoveryIsIdempotent() = runBlocking {
        settings.setPackage(TransactionSource.TPBANK,"test.bank")
        val expected = settings.sources.first()
        backup.writeRestoreJournal(expected)
        assertTrue(runCatching {
            db.withTransaction {
                settings.disableSources()
                db.openHelper.writableDatabase.execSQL("DELETE FROM backup_restore_journal")
                error("Simulated interruption before commit")
            }
        }.isFailure)
        // A new service instance represents process restart after SQLite rollback.
        val restarted = EncryptedBackup(db,notifications,settings,context().cacheDir)
        restarted.recoverInterruptedRestore()
        assertEquals(expected,settings.sources.first())
        settings.setPackage(TransactionSource.TPBANK,"test.changed")
        restarted.recoverInterruptedRestore()
        assertEquals("test.changed",settings.sources.first()[TransactionSource.TPBANK])
    }
    @Test fun exportRejectsTotalRowsBeforeWritingDestinationAndAcceptsExactLimit() = runBlocking {
        val categoryCount = db.ledgerDao().observeCategories().first().size.toLong()
        notifications.capture(sample("limit"))
        val output = ByteArrayOutputStream()
        val limited = EncryptedBackup(db,notifications,settings,context().cacheDir,categoryCount)
        assertTrue(runCatching { limited.export(output,password()) }.isFailure)
        assertEquals(0,output.size())
        val exact = EncryptedBackup(db,notifications,settings,context().cacheDir,categoryCount+1)
        exact.export(output,password())
        exact.restore(ByteArrayInputStream(output.toByteArray()),password())
        assertEquals(1,notifications.raw.first().size)
    }
    @Test fun roundTripRestoresEvidenceRulesAndTransferRelationsWithCaptureDisabled() = runBlocking {
        val debit = notifications.capture(sample("out"))!!
        val first = notifications.confirmNotification(debit,ManualEntry("EXPENSE","DEBIT",100,"FOOD","Synthetic expense"))
        val credit = notifications.capture(sample("in"))!!
        val second = notifications.confirmNotification(credit,ManualEntry("INCOME","CREDIT",100,"SALARY","Synthetic income"))
        notifications.confirmManual(first,second)
        notifications.capture(sample("pending"))
        db.ledgerDao().saveCategory(CategoryEntity("custom-backup","Custom category"))
        db.ledgerDao().saveRule(CategoryRuleEntity(categoryId="custom-backup",pattern="synthetic",operator="EQUALS"))
        val original = notifications.transactions.first()
        val bytes = archive()
        assertFalse(String(bytes,Charsets.ISO_8859_1).contains("Synthetic private title"))
        notifications.clearAll()
        settings.setPackage(TransactionSource.TPBANK,"test.bank")
        val staleEpoch = notifications.captureEpoch
        backup.restore(ByteArrayInputStream(bytes),password())
        assertEquals(original,notifications.transactions.first())
        assertEquals(3,notifications.raw.first().size)
        assertEquals(2,notifications.links.first().size)
        assertEquals(1,db.ledgerDao().observeRules().first().size)
        assertEquals("Custom category",db.ledgerDao().category("custom-backup")?.name)
        backup.recoverInterruptedRestore()
        assertTrue(settings.sources.first().values.all { it.isEmpty() })
        assertNull(notifications.capture(sample("stale"),staleEpoch))
        assertFalse(context().cacheDir.listFiles().orEmpty().any { it.name.startsWith("ledger-backup-") })
    }
    @Test fun wrongPasswordAndTamperedCiphertextPreserveHistoryAndSources() = runBlocking {
        notifications.capture(sample("saved"))
        settings.setPackage(TransactionSource.TPBANK,"test.bank")
        val expected = notifications.raw.first()
        val bytes = archive()
        val wrong = "incorrect-passphrase".toCharArray()
        assertTrue(runCatching { backup.restore(ByteArrayInputStream(bytes),wrong) }.isFailure)
        assertTrue(wrong.all { it=='\u0000' })
        assertEquals(expected,notifications.raw.first())
        val damaged = bytes.copyOf().also { it[it.lastIndex]=(it.last().toInt() xor 1).toByte() }
        assertTrue(runCatching { backup.restore(ByteArrayInputStream(damaged),password()) }.isFailure)
        assertEquals(expected,notifications.raw.first())
        assertEquals("test.bank",settings.sources.first()[TransactionSource.TPBANK])
    }
    @Test fun malformedOrTruncatedArchiveNeverClearsHistory() = runBlocking {
        notifications.capture(sample("saved"))
        val original = notifications.raw.first()
        assertTrue(runCatching { backup.restore(ByteArrayInputStream("not a backup".toByteArray()),password()) }.isFailure)
        val bytes = archive()
        assertTrue(runCatching { backup.restore(ByteArrayInputStream(bytes.copyOf(bytes.size/2)),password()) }.isFailure)
        assertEquals(original,notifications.raw.first())
    }
    @Test fun authenticatedInvalidValuesRollBackAndRestoreSourceSelections() = runBlocking {
        val raw = notifications.capture(sample("saved"))!!
        notifications.confirmNotification(raw,ManualEntry("EXPENSE","DEBIT",100,"FOOD","Synthetic expense"))
        settings.setPackage(TransactionSource.TPBANK,"test.bank")
        val original = notifications.transactions.first()
        val bytes = archive()
        val header = bytes.copyOfRange(0,40)
        val spec = javax.crypto.spec.PBEKeySpec(password(),header.copyOfRange(12,28),600000,256)
        val key = javax.crypto.spec.SecretKeySpec(javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")
        spec.clearPassword()
        val decrypt = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(javax.crypto.Cipher.DECRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,header.copyOfRange(28,40))); updateAAD(header)
        }
        val decoded = java.util.zip.GZIPInputStream(ByteArrayInputStream(decrypt.doFinal(bytes.copyOfRange(40,bytes.size)))).bufferedReader().use { it.readText() }
        val json = org.json.JSONObject(decoded)
        json.getJSONObject("tables").getJSONArray("transactions").getJSONObject(0).put("amount",-1)
        val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        nonce.copyInto(header,28)
        val encrypt = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(javax.crypto.Cipher.ENCRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,nonce)); updateAAD(header)
        }
        val edited = ByteArrayOutputStream().also { output ->
            output.write(header)
            java.util.zip.GZIPOutputStream(javax.crypto.CipherOutputStream(output,encrypt)).use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
        }.toByteArray()
        assertTrue(runCatching { backup.restore(ByteArrayInputStream(edited),password()) }.isFailure)
        assertEquals(original,notifications.transactions.first())
        assertEquals("test.bank",settings.sources.first()[TransactionSource.TPBANK])
    }
    @Test fun externalProviderWritesHappenAfterSnapshotAndCanFailWithoutChangingHistory() = runBlocking {
        notifications.capture(sample("before"))
        var called = false
        val failing = object : OutputStream() {
            override fun write(value: Int) = error("Unexpected single-byte provider write")
            override fun write(bytes: ByteArray,offset: Int,length: Int) {
                called = true
                runBlocking { notifications.capture(sample("during-provider")) }
                throw IOException("Controlled provider failure")
            }
        }
        assertTrue(runCatching { backup.export(failing,password()) }.isFailure)
        assertTrue(called)
        assertEquals(2,notifications.raw.first().size)
        assertFalse(context().cacheDir.listFiles().orEmpty().any { it.name.startsWith("ledger-backup-") })
    }
}
