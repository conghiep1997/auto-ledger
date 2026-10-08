package com.hipeteam.autoledger

import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.notification.MoMoSampleSanitizer
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.parser.momo.MoMoParser
import com.hipeteam.autoledger.source.*
import com.hipeteam.autoledger.transaction.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class MoMoGodOfWealthTest {
    private fun fixture(name: String) = requireNotNull(javaClass.getResource("/fixtures/momo/$name.txt")).readText(Charsets.UTF_8)
    private fun input(amount: String = "10.000") = NotificationInput(
        MoMoSource.PACKAGE_NAME, "momo-one", 123L, Instant.parse("2026-10-02T07:00:00Z"),
        TransactionSource.MOMO, title = fixture("god_of_wealth_title"),
        text = fixture("god_of_wealth_income").replace("10.000", amount),
    )
    private val registry = ParserRegistry()
    @Test fun realFixtureNormalizesAndPreservesOriginalFields() {
        val n = input()
        val t = (registry.parse(n) as ParseResult.Success).transaction
        assertEquals(TransactionSource.MOMO, t.source)
        assertEquals(AccountType.MOMO_GOD_OF_WEALTH, t.accountType)
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(TransactionType.INCOME, t.type)
        assertEquals(10000L, t.amount)
        assertEquals("VND", t.currency)
        assertEquals("TRANSFER", t.category)
        assertEquals(n.title + "\n" + n.text, t.rawText)
        assertEquals(n.text, t.description)
        assertEquals(n.receivedAt, t.transactionTime)
        assertEquals(TimestampOrigin.RECEIVED_FALLBACK, t.timestampOrigin)
        assertEquals(MoMoParser().version, t.parserVersion)
        assertNull(t.transactionId)
        assertNull(t.counterparty)
        assertEquals(n, MoMoSampleSanitizer.sanitize(n))
    }
    @Test fun multipleAmountsUseTheSameObservedLayout() {
        mapOf("10.000" to 10000L, "100.000" to 100000L, "1.000.000" to 1000000L,
            "50.000" to 50000L, "999" to 999L).forEach { (amount, expected) ->
            assertEquals(expected, (registry.parse(input(amount)) as ParseResult.Success).transaction.amount)
        }
    }
    @Test fun invalidAmountsNeverImport() {
        listOf("0", "10.00", "1.00.000", "999999999999999999999999", "-10.000", "10,000").forEach {
            assertTrue("Unexpected import: $it", registry.parse(input(it)) is ParseResult.Failure)
        }
    }
    @Test fun wrongTitlePackageAndMissingAmountNeverImport() {
        val n = input()
        listOf(n.copy(title = "Ưu đãi Túi Thần Tài"), n.copy(title = null),
            n.copy(packageName = "fake.momo"), n.copy(text = "Bạn đã nhận tiền vào Túi Thần Tài"),
            n.copy(text = "Nhắc bạn chuyển 10.000đ vào Túi Thần Tài"),
            n.copy(text = n.text + " Ưu đãi nhận thưởng 100.000đ.")).forEach {
            assertTrue(registry.parse(it) is ParseResult.Failure)
        }
    }
    @Test fun conflictingFullBodiesAreAmbiguous() {
        assertEquals(ParseStatus.AMBIGUOUS, (registry.parse(input().copy(bigText = input("100.000").text)) as ParseResult.Failure).status)
    }
    @Test fun matchingBigTextCanCompleteTruncatedText() {
        val n = input()
        val result = registry.parse(n.copy(text = "Bạn đã nhận 10.000đ…", bigText = n.text)) as ParseResult.Success
        assertEquals(10000L, result.transaction.amount)
    }
    @Test fun groupSummaryDoesNotImport() {
        assertTrue(registry.parse(input().copy(groupSummary = true)) is ParseResult.Failure)
    }
}
