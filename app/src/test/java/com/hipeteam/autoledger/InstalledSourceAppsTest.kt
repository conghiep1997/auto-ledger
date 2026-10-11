package com.hipeteam.autoledger

import com.hipeteam.autoledger.source.*
import org.junit.Assert.*
import org.junit.Test

class InstalledSourceAppsTest {
    @Test fun customerOrderPackagesAreSuggestedRegardlessOfLocalizedLabel() {
        for (pkg in listOf("com.grabtaxi.passenger", "xyz.be.customer", "com.shopee.vn", "com.deliverynow", "com.gsm.customer")) {
            assertEquals(pkg, SourcePurpose.ORDERS, suggestedSourcePurpose(InstalledSourceApp(pkg, "Local name")))
        }
        for (label in listOf("Grab", "Shopee", "ShopeeFood", "Shopee Food", "XanhSM", "Green SM")) {
            assertEquals(label, SourcePurpose.ORDERS, suggestedSourcePurpose(InstalledSourceApp("example.customer", label)))
        }
    }

    @Test fun orderSuggestionsDoNotConfuseWalletsPartnersOrAmbiguousBeNames() {
        for (label in listOf("ShopeePay", "Shopee Pay", "Grab Driver", "Shopee Seller", "Green SM Merchant", "be", "Be Happy")) {
            assertEquals(label, SourcePurpose.FINANCIAL, suggestedSourcePurpose(InstalledSourceApp("example.unrelated", label)))
        }
        assertEquals(SourcePurpose.FINANCIAL, suggestedSourcePurpose(InstalledSourceApp("com.grabtaxi.driver", "Grab Driver")))
    }

    @Test fun discoverySuggestsFinancialAppsAndSearchIgnoresAccentsAndCase() {
        val bank = InstalledSourceApp("example.financial","Ngân hàng thử nghiệm")
        val wallet = InstalledSourceApp("example.wallet","Ví điện tử")
        assertEquals(com.hipeteam.autoledger.transaction.model.AccountType.BANK_ACCOUNT,suggestedSourceKind(bank))
        assertEquals(com.hipeteam.autoledger.transaction.model.AccountType.WALLET,suggestedSourceKind(wallet))
        assertTrue(sourceAppMatchesSearch(bank,"NGAN HANG"))
        assertTrue(sourceAppMatchesSearch(bank,"thu nghiem"))
        assertFalse(sourceAppMatchesSearch(bank,"khong co"))
        assertNull(suggestedSourceKind(InstalledSourceApp("example.vibration","Vibration")))
        assertNull(suggestedSourceKind(InstalledSourceApp("example.camera","Camera")))
    }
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
