package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.repository.ManualEntryValues
import com.hipeteam.autoledger.parser.GenericNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedFeaturesTest {

    @Test
    fun testRefundKeywordDetection() {
        val samples = listOf(
            "Hoàn tiền 50.000 VND từ Shopee",
            "Ban nhan duoc 100,000d cashback chi tieu the",
            "Tra tien hang thanh cong 250000VND",
            "Hoan phi dich vu 15000VND",
            "Huy don va hoan tien 320000VND",
            "Giao dich dao reversal 500000 VND"
        )
        for (sample in samples) {
            assertTrue("Expected refund for: $sample", GenericNotificationParser.isRefundText(sample))
        }
    }

    @Test
    fun testMerchantExtraction() {
        val raw1 = "TK 1234 GD -45,000VND luc 12:30 tai HIGHLANDS COFFEE. Ref 987654"
        val m1 = GenericNotificationParser.extractMerchantOrDescription(raw1)
        assertEquals("HIGHLANDS COFFEE", m1)

        val raw2 = "Ban da thanh toan cho Circle K so tien 35.000VND"
        val m2 = GenericNotificationParser.extractMerchantOrDescription(raw2)
        assertEquals("Circle K", m2)

        val raw3 = "Giao dich tai POS LOTTE MART so tien 150000VND"
        val m3 = GenericNotificationParser.extractMerchantOrDescription(raw3)
        assertEquals("LOTTE MART", m3)
    }

    @Test
    fun testManualEntryArithmeticCalculation() {
        assertEquals(50000L, ManualEntryValues.amount("50000"))
        assertEquals(50000L, ManualEntryValues.amount("35000 + 15000"))
        assertEquals(150000L, ManualEntryValues.amount("50k + 100k"))
        assertEquals(200000L, ManualEntryValues.amount("50000 + 50000 + 100000"))
    }
}
