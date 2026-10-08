package com.hipeteam.autoledger

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.settings.SettingsRepository
import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SettingsRepositoryTest {
    @Test fun amountsArePrivateByDefaultAndExplicitVisibilityPersists() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(context)
        settings.reset()
        try {
            assertTrue(settings.amountsHidden.first())
            settings.setAmountsHidden(false)
            assertFalse(SettingsRepository(context).amountsHidden.first())
            settings.setAmountsHidden(true)
            assertTrue(SettingsRepository(context).amountsHidden.first())
        } finally { settings.reset() }
    }
    @Test fun monthAndFiltersPersistForAFreshRepositoryAndInvalidStateFallsBack() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(context)
        settings.reset()
        val choice = com.hipeteam.autoledger.settings.LedgerSelection("2025-02",
            com.hipeteam.autoledger.data.repository.HistoryFilter(source="TPBANK",type="EXPENSE",category="FOOD",status="IGNORED",search="Ăn trưa",start=1,end=1000,page=3))
        try {
            settings.saveLedgerSelection(choice)
            assertEquals(choice,SettingsRepository(context).ledgerSelection.first())
            assertEquals(com.hipeteam.autoledger.settings.LedgerSelection(),com.hipeteam.autoledger.settings.LedgerSelection.decode("{broken"))
            assertEquals(com.hipeteam.autoledger.settings.LedgerSelection(),com.hipeteam.autoledger.settings.LedgerSelection.decode(choice.encode().replace("2025-02","invalid")))
        } finally { settings.reset() }
    }
    @Test fun unrelatedPreferencesDoNotRequestAnotherSourceScan() = runBlocking {
        val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        settings.reset()
        val emissions = Channel<Map<TransactionSource, String>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) { settings.sources.collect { emissions.send(it) } }
        try {
            assertTrue(withTimeout(5000) { emissions.receive() }.values.all(String::isEmpty))
            settings.setRetention(30)
            settings.setZone("UTC")
            assertNull(withTimeoutOrNull(300) { emissions.receive() })
            settings.setPackage(TransactionSource.TPBANK, "test.bank")
            assertEquals("test.bank", withTimeout(5000) { emissions.receive() }[TransactionSource.TPBANK])
        } finally {
            collector.cancelAndJoin()
            settings.reset()
            emissions.close()
        }
    }
}
