package com.hipeteam.autoledger

import com.hipeteam.autoledger.category.AutomaticCategories
import org.junit.Assert.*
import org.junit.Test

class AutomaticCategoriesTest {
    @Test fun accentsCaseAndRecognizedMerchantsMapToBroadCategories() {
        assertEquals("FOOD",AutomaticCategories.category("Thanh toán CÀ PHÊ", "EXPENSE"))
        assertEquals("GROCERIES",AutomaticCategories.category("WINMART 123", "EXPENSE"))
        assertEquals("TRANSPORT",AutomaticCategories.category("GrabCar trip", "EXPENSE"))
        assertEquals("FOOD",AutomaticCategories.category("GrabFood", "EXPENSE"))
        assertEquals("SALARY",AutomaticCategories.category("Trả lương tháng 10", "INCOME"))
        assertEquals("HEALTH",AutomaticCategories.category("Nhà thuốc", "REFUND"))
    }
    @Test fun ambiguousOrUnrelatedTextDoesNotInventACategory() {
        assertNull(AutomaticCategories.category("coffee taxi", "EXPENSE"))
        assertNull(AutomaticCategories.category("Nguyen Van Luong chuyen tien", "INCOME"))
        assertNull(AutomaticCategories.category("coffee", "INCOME"))
        assertNull(AutomaticCategories.category("taxi", "TRANSFER"))
        assertNull(AutomaticCategories.category("salary", "UNKNOWN"))
        assertNull(AutomaticCategories.category("coffeeshop123", "EXPENSE"))
        assertNull(AutomaticCategories.category("a".repeat(4097), "EXPENSE"))
    }
}
