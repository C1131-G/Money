package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DashboardTest {
    private var next = 0
    private val today = LocalDate.parse("2026-01-15")

    private fun entry(
        kind: String,
        amount: Long,
        date: String,
        category: String?,
    ) = Operation("${next++}", "owner", kind, amount, null, null, category, null, "", date, "${date}T00:00:00Z")

    @Test fun filtersByPeriodAcrossTheNewYear() {
        assertEquals(true, Period.LAST_MONTH.includes("2025-12-31", today))
        assertEquals(false, Period.MONTH.includes("2025-12-31", today))
        assertEquals(false, Period.YEAR.includes("2025-12-31", today))
        assertEquals(true, Period.ALL.includes("2020-01-01", today))
    }

    @Test fun ranksCategoriesNetOfRefunds() {
        val entries =
            listOf(
                entry("expense", 500, "2026-01-02", "food"),
                entry("card_purchase", 900, "2026-01-03", "travel"),
                entry("refund", 100, "2026-01-04", "food"),
                entry("expense", 200, "2025-12-05", "gifts"),
                entry("refund", 200, "2025-12-06", "gifts"),
                entry("income", 5_000, "2026-01-01", "pay"),
                entry("invest_bond", 700, "2026-01-01", null),
            )
        assertEquals(listOf("travel" to 900L, "food" to 400L), spendingByCategory(entries))
        val months = monthlySpending(entries, today, 2)
        assertEquals(listOf(YearMonth.parse("2025-12") to 0L, YearMonth.parse("2026-01") to 1_300L), months)
    }

    @Test fun shortensChartAmounts() {
        assertEquals("₹950", compactAmount(95_000))
        assertEquals("₹12.5k", compactAmount(1_250_000))
        assertEquals("₹3L", compactAmount(30_000_000))
        assertEquals("₹1.2Cr", compactAmount(1_200_000_000))
    }
}
