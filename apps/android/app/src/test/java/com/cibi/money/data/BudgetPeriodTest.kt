package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetPeriodTest {
    @Test
    fun periodRunsFromTheStartDayIntoTheNextMonth() {
        val december = budgetPeriod(YearMonth.of(2026, 12), 11)
        assertEquals(LocalDate.parse("2026-12-11"), december.start)
        assertEquals(LocalDate.parse("2027-01-10"), december.endInclusive)
        assertEquals(YearMonth.of(2026, 11), budgetMonth(LocalDate.parse("2026-12-10"), 11))
        assertEquals(YearMonth.of(2026, 12), budgetMonth(LocalDate.parse("2027-01-10"), 11))
        assertEquals(LocalDate.parse("2027-02-28"), budgetPeriod(YearMonth.of(2027, 2), 1).endInclusive)
    }

    @Test
    fun budgetCountsOnlyEntriesInItsPeriod() {
        val budget = Budget("budget", "owner", "food", "2026-12", 100_000)

        fun spent(
            date: String,
            amount: Long,
        ) = Operation(date, "owner", "expense", amount, "bank", null, "food", null, "", date, date)
        val entries = listOf(spent("2026-12-10", 1), spent("2026-12-11", 20), spent("2027-01-10", 300), spent("2027-01-11", 4_000))
        assertEquals(320, budgetSpent(budget, entries, 11))
    }
}
