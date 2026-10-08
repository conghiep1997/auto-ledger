package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.repository.*
import org.junit.Test
import org.junit.Assert.*

class ReviewSuggestionsTest {
    @Test fun oversizedEvidenceAndSpacedOrUnicodeSignConflictsStayManual() {
        assertEquals(ReviewHint(),ReviewSuggestions.from("1 ".repeat(32768)))
        listOf("Received - 50,000 VND","Received −50,000 VND","Paid + 50,000 VND").forEach {
            assertEquals(it,ReviewHint(),ReviewSuggestions.from(it))
        }
        assertNull(ReviewSuggestions.from("Paid 1\t250 VND").amount)
    }
    @Test fun doesNotReadAmountSuffixOrCompletedPaymentFromNegativeEvidence() {
        listOf("Thanh toán 1 250 VND tại cafe","Thanh toán 1\u00a0250 VND tại cafe",
            "Thanh toán 1\u202f250 VND tại cafe","Paid 1'250 VND for taxi").forEach {
            assertNull(it,ReviewSuggestions.from(it).amount)
        }
        listOf("Thanh toán 50.000 VND tại cafe thất bại","Payment of 50,000 VND for taxi failed",
            "Received -50,000 VND","Paid +50,000 VND","Thanh toán 50.000 VND đang xử lý",
            "Payment cancelled 50000 VND","Chưa thanh toán 50000 VND").forEach {
            assertEquals(it,ReviewHint(),ReviewSuggestions.from(it))
        }
        assertEquals(ReviewHint(50000L,"EXPENSE","FOOD"),ReviewSuggestions.from("Thanh toán -50.000 VND tại cafe"))
    }
    @Test fun suggestsOnlyAnExplicitSingleCurrencyAmountAndCompatibleKeywords() {
        assertEquals(ReviewHint(50000L,"EXPENSE","FOOD"),ReviewSuggestions.from("Thanh toán 50.000 VND tại cafe mẫu"))
        assertEquals(ReviewHint(50000L,"EXPENSE","TRANSPORT"),ReviewSuggestions.from("Paid 50,000 VND for taxi"))
        assertEquals(ReviewHint(100000L,"INCOME",null),ReviewSuggestions.from("Received 100000 VND"))
        assertEquals(50000L,ReviewSuggestions.from("Thanh toán 50.000 đ. Số dư: 1.000.000 đ").amount)
        assertEquals("EXPENSE",ReviewSuggestions.from("Mẫu kiểm thử nhập tay\nThanh toán 50.000 VND tại cafe").type)
    }
    @Test fun ambiguousAmountsPromotionsRefundsAndBalancesAreNotSuggested() {
        listOf("Thanh toán 50.000 đ và 60.000 đ","Thanh toán 50.000 đ và 50.000 đ",
            "Số dư: 50.000 VND","Khuyến mãi thanh toán 50.000 đ","Refund 50.000 VND",
            "Thanh toán 50.00 VND","Thanh toán 50k","Thanh toán 9223372036854775808 VND").forEach {
            assertNull(it,ReviewSuggestions.from(it).amount)
        }
        assertNull(ReviewSuggestions.from("Thanh toán và nhận từ khách 50.000 VND").type)
        assertNull(ReviewSuggestions.from("Chuyển khoản 50.000 VND").type)
        assertNull(ReviewSuggestions.from("Payment for cafe and taxi 50.000 VND").category)
        assertNull(ReviewSuggestions.from("Unrelated 123456789 account number").amount)
    }
}
