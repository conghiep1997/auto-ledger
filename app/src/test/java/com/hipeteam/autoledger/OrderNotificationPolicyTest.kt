package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class OrderNotificationPolicyTest {
    private val source = ExtendedSource("com.grabtaxi.passenger","Grab",purpose = SourcePurpose.ORDERS)
    private fun input(text: String) = NotificationInput(source.packageName,"key",1,Instant.EPOCH,
        TransactionSource.GENERIC,text = text)

    @Test fun nonFinancialUpdatesAndOffersNeverEnterReview() {
        for(text in listOf("Tài xế đã đến", "Đơn hàng đang giao", "Chuyến đi hoàn tất", "Mã đơn 42000",
            "Ưu đãi GrabFood giảm 50.000đ", "Voucher 100,000 VND", "Số dư: 50.000đ", "Thanh toán 12.34 VND")) {
            assertFalse(text,OrderNotificationPolicy.isRelevant(input(text)))
            val result = ParserRegistry().parse(input(text),listOf(source)) as ParseResult.Failure
            assertEquals(text,"ORDER_NO_MONEY_EVIDENCE",result.reason)
        }
    }
    @Test fun pricesFeesAndRefundsKeepEvidenceWithoutInferringPayment() {
        for(text in listOf("Cước chuyến đi 42.000đ", "Đơn hàng tổng cộng 120,000 VND", "Phí hủy 10.000 ₫",
            "Đã hoàn tiền 50.000đ", "Payment successful VND 42000", "Chưa thanh toán 50.000đ")) {
            assertTrue(text,OrderNotificationPolicy.isRelevant(input(text)))
            val result = ParserRegistry().parse(input(text),listOf(source)) as ParseResult.Failure
            assertEquals(ParseStatus.AMBIGUOUS,result.status)
        }
    }
    @Test fun completeBodyAndSeparateMoneyFieldsAreExamined() {
        assertTrue(OrderNotificationPolicy.isRelevant(input("Chuyến đi hoàn tất").copy(bigText = "Cước chuyến đi 42.000đ")))
        assertTrue(OrderNotificationPolicy.isRelevant(input("Chuyến đi hoàn tất").copy(subText = "42.000đ")))
        assertFalse(OrderNotificationPolicy.isRelevant(input("Paid 42.000đ").copy(groupSummary = true)))
        assertFalse(OrderNotificationPolicy.isRelevant(input("Paid 42.000đ").copy(title = "OTP 123456")))
        assertTrue(OrderNotificationPolicy.isRelevant(input("Đã thanh toán 42.000đ; voucher đã sử dụng")))
    }
}
