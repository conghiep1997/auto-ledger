package com.hipeteam.autoledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Run prepareInterruptedRestore, force-stop/relaunch the app with adb, then assertRecoveryAfterProcessRestart. */
@RunWith(AndroidJUnit4::class)
class InterruptedRestoreProcessTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as AutoLedgerApplication

    @Test fun prepareInterruptedRestore() = runBlocking {
        val expected = mapOf(
            TransactionSource.TPBANK to "com.synthetic.recovery.bank",
            TransactionSource.VIB to "com.synthetic.recovery.vib",
            TransactionSource.MOMO to "com.mservice.momotransfer"
        )
        expected.forEach { (source,packageName) -> app.settings.setPackage(source,packageName) }
        app.backup.writeRestoreJournal(expected)
        app.settings.disableSources()
        assertTrue(app.settings.sources.first().values.all(String::isEmpty))
    }

    @Test fun assertRecoveryAfterProcessRestart() = runBlocking {
        // Await Application.onCreate recovery as well as the durable preferences update.
        app.restoreRecovery.await()
        val sources = app.settings.sources.first()
        assertEquals("com.synthetic.recovery.bank",sources[TransactionSource.TPBANK])
        assertEquals("com.synthetic.recovery.vib",sources[TransactionSource.VIB])
        assertEquals("com.mservice.momotransfer",sources[TransactionSource.MOMO])
        app.database.openHelper.readableDatabase.query("SELECT id FROM backup_restore_journal").use {
            assertFalse("journal cleared after recovery",it.moveToFirst())
        }
        listOf(TransactionSource.TPBANK,TransactionSource.VIB,TransactionSource.MOMO).forEach { app.settings.setPackage(it,"") }
    }
}

