package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.*
import com.hipeteam.autoledger.source.TransactionSource
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MonetaryEvidenceTest {
    private fun input(text: String) = NotificationInput("test.bank","key",1,Instant.EPOCH,TransactionSource.GENERIC,text = text)
    @Test fun keepsSignedAmountsAndCurrencyAmountsWithoutSigns() {
        listOf("PS: +50.000", "Phat sinh -35,500 đ", "Received + 50000 VND", "Giao dich 50.000 VND", "Payment VND 42000", "Payment USD 42000", "Paid 12.50 USD", "Paid 50,00 VND").forEach {
            assertTrue(it,MonetaryEvidence.hasAmount(input(it)))
        }
    }
    @Test fun rejectsWordsReferencesBareSignsAndBalances() {
        listOf(
            "Thanh toan cho cua hang", "Payment successful", "Reference 123456", "Giao dich +/-", "Balance 50.000 VND", "So du: +50.000", "Paid 0 VND",
            "Báo cáo Chiến lược đầu tư tuần 26/10/2026 - 30/10/2026",
            "[LIVESTREAM] KÉO TRỤ HAY KÉO BẪY? | GIỮA PHIÊN CÙNG VPBANKS - 23.10.2026 - VPBankS",
            "Thông báo nâng cấp hệ thống Thẻ VIB Một số dịch vụ Thẻ sẽ tạm thời bị gián đoạn từ 20h00 - 20h10 và 23h00 - 23h20 ngày 22/10/2026.",
            "[LIVESTREAM] 4 HÀNH ĐỘNG THÔNG MINH KHI THỊ TRƯỜNG BÁN THÁO! | GIỮA PHIÊN CÙNG VPBANKS - 21.10.2026 - VPBankS",
            "Báo cáo Chiến lược đầu tư tuần 19/10/2026 - 23/10/2026",
            "Ngày cuối nhận ưu đãi +3% lãi suất Nhập mã TANGBANG khi mở tiền gửi trực tuyến trên MyVIB ngay",
            "[LIVESTREAM] ĐỎ VỎ NHƯNG XANH LÒNG | GIỮA PHIÊN CÙNG VPBANKS - 16.10.2026 - VPBankS",
            "- 23.10.2026",
            "- 30/10/2026",
            "20h00 - 20h10",
            "+3%",
            "Gói cước 30d chỉ với data khủng",
            "Phòng 2d tòa Landmark",
            "Thử thách 7d cùng ứng dụng",
            "Mở thẻ tín dụng nhận hoàn tiền đến 500.000 VND",
            "Tặng voucher 50.000đ khi mở tài khoản trực tuyến",
            "Cơ hội nhận 1.000.000 VND khi đăng ký ngay",
        ).forEach {
            assertFalse(it,MonetaryEvidence.hasAmount(input(it)))
        }
        assertFalse(MonetaryEvidence.hasAmount(input("Paid -50000").copy(groupSummary = true)))
    }
    @Test fun keepsLegitimateInterestAndBankNotifications() {
        listOf(
            "TPBank trả lãi tài khoản thanh toán tháng 10/2026. Bạn đã nhận tổng số tiền lãi 227 VND từ số đ...",
        ).forEach {
            assertTrue(it,MonetaryEvidence.hasAmount(input(it)))
        }
    }
}
