package com.hipeteam.autoledger

import com.hipeteam.autoledger.category.CategoryRules
import com.hipeteam.autoledger.data.db.CategoryRuleEntity
import com.hipeteam.autoledger.export.CsvExport
import com.hipeteam.autoledger.ui.ledger.LedgerViewModel
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class LedgerLogicTest {
    @Test fun unicodeRulesRespectPriorityAndStableTieOrder() {
        val a = CategoryRuleEntity(id = 2,categoryId = "A",pattern = "CÀ PHÊ",priority = 1)
        val b = a.copy(id = 1,categoryId = "B")
        assertEquals("B",CategoryRules.category("MOMO","  cà  phê ",listOf(a,b)))
        assertEquals("A",CategoryRules.category("MOMO","cà phê",listOf(a.copy(priority = 2),b)))
    }
    @Test fun ruleSourceOperatorAndDisabledStateAreRespected() {
        val r = CategoryRuleEntity(categoryId = "A",pattern = "coffee",operator = "EQUALS",source = "VIB")
        assertNull(CategoryRules.category("MOMO","coffee",listOf(r)))
        assertNull(CategoryRules.category("VIB","coffee shop",listOf(r)))
        assertNull(CategoryRules.category("VIB","coffee",listOf(r.copy(enabled = false))))
        assertEquals("A",CategoryRules.category("VIB","COFFEE",listOf(r)))
    }
    @Test fun csvEscapesQuotesNewlinesAndFormulaPrefixes() {
        assertEquals("\"a\"\"b,c\n\"",CsvExport.cell("a\"b,c\n"))
        listOf("=A1"," +cmd","-1","@A1","\tvalue","\rvalue").forEach { assertTrue(CsvExport.cell(it).startsWith("\"'")) }
    }
    @Test fun monthBoundariesUseSelectedTimezoneIncludingDST() {
        val bounds = LedgerViewModel.bounds(YearMonth.of(2026,3),ZoneId.of("America/New_York"))
        assertEquals(Instant.parse("2026-03-01T05:00:00Z").toEpochMilli(),bounds.first)
        assertEquals(Instant.parse("2026-04-01T04:00:00Z").toEpochMilli(),bounds.second)
    }
}
