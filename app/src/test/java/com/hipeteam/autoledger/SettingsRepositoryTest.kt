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
    @Test fun orderSourceDefaultsAndLegacySettingsPreserveReviewOnlyPurpose() = runBlocking {
        val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        settings.reset()
        try {
            settings.addSourceApps(listOf(
                com.hipeteam.autoledger.source.InstalledSourceApp("test.grab","Grab"),
                com.hipeteam.autoledger.source.InstalledSourceApp("test.xanh","Xanh SM")))
            val sources = settings.extendedSources.first()
            assertEquals(2,sources.size)
            assertTrue(sources.all { it.purpose == com.hipeteam.autoledger.source.SourcePurpose.ORDERS })
            val encoded = com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(sources)
            assertEquals(sources,com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(encoded))
            val legacy = encoded.replace(",\"purpose\":\"ORDERS\"","")
            assertEquals(sources,com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(legacy))
            val financial = sources.first().copy(purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL)
            assertEquals(financial,com.hipeteam.autoledger.source.ExtendedSourceCodec.decode(
                com.hipeteam.autoledger.source.ExtendedSourceCodec.encode(listOf(financial))).single())
        } finally { settings.reset() }
    }
    @Test fun appGroupingIsDefaultAndCardPreferencePersists() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(context)
        settings.reset()
        assertFalse(settings.separateCards.first())
        settings.setSeparateCards(true)
        assertTrue(SettingsRepository(context).separateCards.first())
        settings.setSeparateCards(false)
        assertFalse(SettingsRepository(context).separateCards.first())
    }
    @Test fun bulkAddPreservesExistingBanksAndLearnedRulesAndDoesNotDuplicateSources() = runBlocking {
        val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        settings.reset()
        try {
            val first = com.hipeteam.autoledger.source.InstalledSourceApp("example.first","TPBank")
            val second = com.hipeteam.autoledger.source.InstalledSourceApp("example.second","TPBank Other")
            val wallet = com.hipeteam.autoledger.source.InstalledSourceApp("example.wallet","Ví điện tử")
            settings.addSourceApps(listOf(first))
            settings.addSourceApps(listOf(first,second,wallet))
            assertEquals(first.packageName,settings.sources.first()[TransactionSource.TPBANK])
            assertEquals(2,settings.extendedSources.first().size)
            val original = settings.extendedSources.first().single { it.packageName == wallet.packageName }.copy(enabled = false,
                rules = listOf(com.hipeteam.autoledger.source.LearnedNotificationRule("a".repeat(64),"b".repeat(64),com.hipeteam.autoledger.transaction.model.TransactionType.EXPENSE)))
            settings.saveExtendedSource(original)
            settings.addSourceApps(listOf(wallet))
            assertEquals(original.copy(enabled = true),settings.extendedSources.first().single { it.packageName == wallet.packageName })
            assertFalse(settings.sourceSetupPrompt.first())
        } finally { settings.reset() }
    }
    @Test fun onboardingCanBeDeferredAndInvalidBatchDoesNotPartiallyEnableCapture() = runBlocking {
        val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        settings.reset()
        try {
            assertTrue(settings.sourceSetupPrompt.first())
            settings.dismissSourceSetup()
            assertFalse(settings.sourceSetupPrompt.first())
            val valid = com.hipeteam.autoledger.source.InstalledSourceApp("example.bank","Ngân hàng")
            try {
                settings.addSourceApps(listOf(valid,com.hipeteam.autoledger.source.InstalledSourceApp("invalid","Bad")))
                fail("Invalid batch accepted")
            } catch (_: IllegalArgumentException) { }
            assertTrue(settings.extendedSources.first().isEmpty())
            assertTrue(settings.sources.first().values.all { it.isBlank() })
        } finally { settings.reset() }
    }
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
