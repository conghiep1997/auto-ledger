package com.hipeteam.autoledger

import com.hipeteam.autoledger.source.*
import org.junit.Assert.*
import org.junit.Test

class InstalledSourceAppsTest {
    @Test fun bankSuggestionsMatchBrandNamesWithoutMatchingUnrelatedVibratorApps() {
        assertTrue(matchesSourceApp(TransactionSource.TPBANK,InstalledSourceApp("example.bank","TPBank Mobile")))
        assertTrue(matchesSourceApp(TransactionSource.VIB,InstalledSourceApp("example.myvib","MyVIB")))
        assertFalse(matchesSourceApp(TransactionSource.VIB,InstalledSourceApp("example.vibration","Vibration")))
        assertFalse(matchesSourceApp(TransactionSource.TPBANK,InstalledSourceApp("example.sms","Messages")))
    }
    @Test fun momoRequiresExactPackageEvenWhenAnotherAppUsesTheSameLabel() {
        assertTrue(matchesSourceApp(TransactionSource.MOMO,InstalledSourceApp(MoMoSource.PACKAGE_NAME,"MoMo")))
        assertFalse(matchesSourceApp(TransactionSource.MOMO,InstalledSourceApp("example.wallet","MoMo")))
        assertFalse(matchesSourceApp(TransactionSource.UNKNOWN,InstalledSourceApp(MoMoSource.PACKAGE_NAME,"MoMo")))
    }

    @Test fun bankSuggestionsRejectBrandSubstringsInsideUnrelatedNames() {
        for (label in listOf("NotTPBank", "TPBanking", "TPBank123")) {
            assertFalse(matchesSourceApp(TransactionSource.TPBANK,InstalledSourceApp("example.unrelated",label)))
        }
        for (label in listOf("MyVibration", "MyVIBHelper", "VIB123")) {
            assertFalse(matchesSourceApp(TransactionSource.VIB,InstalledSourceApp("example.unrelated",label)))
        }
        assertTrue(matchesSourceApp(TransactionSource.TPBANK,InstalledSourceApp("vn.tpbank.mobile","Bank")))
        assertTrue(matchesSourceApp(TransactionSource.TPBANK,InstalledSourceApp("example.bank","TP Bank Mobile")))
        assertTrue(matchesSourceApp(TransactionSource.VIB,InstalledSourceApp("vn.myvib.mobile","Bank")))
    }
}
