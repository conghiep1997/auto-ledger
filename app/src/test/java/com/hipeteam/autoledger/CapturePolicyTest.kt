package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.source.TransactionSource
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant

class CapturePolicyTest {
    private fun input(text: String) = NotificationInput("test.bank","key",1L,Instant.EPOCH,
        TransactionSource.TPBANK,text = text)
    @Test fun rejectsAuthenticationVariantsInEveryField() {
        listOf("Mã xác thực 123456","Ma dang nhap 123456","Ma bao mat 123456",
            "Authentication code 123456","Security code 123456","Your passcode is 123456",
            java.text.Normalizer.normalize("Mã xác thực 123456",java.text.Normalizer.Form.NFD)).forEach {
            assertFalse(CapturePolicy.mayStore(input(it)))
            assertFalse(CapturePolicy.mayStore(input("Payment").copy(subText = it)))
            assertFalse(CapturePolicy.mayStore(input("Payment").copy(textLines = listOf(it))))
        }
        assertTrue(CapturePolicy.mayStore(input("Chi 50.000 VND tại cửa hàng")))
    }
    @Test fun rejectsOversizedContentWithoutTruncatingTransactionEvidence() {
        val boundary = "a".repeat(CapturePolicy.MAX_CONTENT_CHARS)
        assertTrue(CapturePolicy.withinLimits(input(boundary)))
        assertFalse(CapturePolicy.mayStore(input(boundary + "a")))
        assertFalse(CapturePolicy.withinLimits(input(boundary).copy(title = "a")))
        assertFalse(CapturePolicy.withinLimits(input("normal").copy(textLines = List(101) { "line" })))
        assertFalse(CapturePolicy.withinLimits(input("normal").copy(notificationKey = "a".repeat(4097))))
    }
}
