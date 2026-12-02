package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class MonthlyReportTest {
    private val account = Account("bank", "owner", "Bank", "bank", 10_000, "2026-01-01")
    private val category = Category("food", "owner", "Food", "expense")
    private val budget = Budget("budget", "owner", "food", "2026-02", 5_000)

    private fun expense(
        id: String,
        date: String,
        amount: Long,
        note: String = "",
    ) = Operation(id, "owner", "expense", amount, "bank", null, "food", null, note, date, "${date}T00:00:00Z")

    @Test
    fun monthEndBalancesAndCorrectionsUseEntryDates() {
        val operations =
            listOf(expense("jan", "2026-01-31", 1_000), expense("feb", "2026-02-03", 2_000), expense("mar", "2026-03-01", 3_000))
        val report =
            monthlyReport(YearMonth.of(2026, 2), listOf(account), listOf(category), listOf(budget), emptyList(), emptyList(), operations)
        assertEquals(2_000, report.expenseMinor)
        assertEquals(5_000, report.budgetLimitMinor)
        assertEquals(7_000, report.accountBalances.single().amountMinor)
        assertEquals(listOf("feb"), report.entries.map { it.id })
        val corrected = operations.map { if (it.id == "feb") it.copy(deleted = true) else it }
        assertEquals(
            9_000,
            monthlyReport(
                YearMonth.of(2026, 2),
                listOf(account),
                listOf(category),
                listOf(budget),
                emptyList(),
                emptyList(),
                corrected,
            ).accountBalances.single().amountMinor,
        )
    }

    @Test
    fun csvEscapesNotesAndBlocksSpreadsheetFormulas() {
        val entry = expense("feb", "2026-02-03", 200, "=SUM(1,2)\"\nnext")
        val report =
            monthlyReport(YearMonth.of(2026, 2), listOf(account), listOf(category), emptyList(), emptyList(), emptyList(), listOf(entry))
        val csv = reportCsv(report, listOf(account), listOf(category), emptyList(), emptyList())
        assertTrue(csv.contains("\"'=SUM(1,2)\"\"\nnext\""))
        assertTrue(csv.contains("\"2.00\""))
        assertFalse(csv.contains("\"=SUM"))
    }

    @Test
    fun deletedCardAppearsOnlyBeforeItsDeletionMonth() {
        val card = Card("card", "owner", "Visa", 1_500, "2026-01-01", 20, 10, deleted = true, deletedAt = "2026-03-02T00:00:00Z")
        val before = monthlyReport(YearMonth.of(2026, 2), emptyList(), emptyList(), emptyList(), emptyList(), listOf(card), emptyList())
        val after = monthlyReport(YearMonth.of(2026, 3), emptyList(), emptyList(), emptyList(), emptyList(), listOf(card), emptyList())
        assertEquals(1_500, before.cardBalances.single().amountMinor)
        assertTrue(after.cardBalances.isEmpty())
    }
}
