package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PhaseFourRulesTest {
    @Test fun monthlyScheduleClampsToMonthEndWithoutDrifting() {
        val start = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), recurringDate(start, "monthly", 1))
        assertEquals(LocalDate.of(2026, 3, 31), recurringDate(start, "monthly", 2))
        assertEquals(LocalDate.of(2028, 2, 29), recurringDate(LocalDate.of(2024, 2, 29), "yearly", 4))
    }

    @Test fun csvParsesQuotesAndMappedAmounts() {
        val csv = "Date,Details,Debit,Credit,Balance\r\n03/12/2026,\"Lunch, cafe\",120.50,,900.00\r\n03/12/2026,Refund,,20.00,920.00"
        val rows = statementLines(csvRecords(csv), CsvMapping(0, 1, 2, 3, 4))
        assertEquals("Lunch, cafe", rows[0].description)
        assertEquals(-12_050L, rows[0].amountMinor)
        assertEquals(2_000L, rows[1].amountMinor)
        assertEquals(92_000L, rows[1].balanceMinor)
    }

    @Test fun earmarksDoNotChangeCashAndCannotBeCountedTwice() {
        val account = Account("bank", "owner", "Bank", "bank", 10_000, "2026-12-01")
        val events =
            listOf(
                SavingsEvent("one", "owner", "goal-a", "bank", 4_000, "2026-12-02", ""),
                SavingsEvent("two", "owner", "goal-b", "bank", 3_000, "2026-12-02", ""),
            )
        assertEquals(10_000L, balance(account, emptyList()))
        assertEquals(3_000L, unearmarked(account, emptyList(), events))
        assertEquals(4_000L, savedForGoal("goal-a", events))
        assertTrue(
            unearmarked(account, emptyList(), events + SavingsEvent("three", "owner", "goal-b", "bank", 4_000, "2026-12-02", "")) < 0,
        )
    }

    @Test fun duplicateUsesSourceDateAmountAndNormalizedDescription() {
        val existing =
            Operation("one", "owner", "expense", 100, "bank", null, "food", null, "SHOP-ONE", "2026-12-02", "2026-12-02T00:00:00Z")
        assertTrue(possibleDuplicate(existing.copy(id = "two", note = "shop one"), listOf(existing)))
        assertFalse(possibleDuplicate(existing.copy(id = "three", fromAccountId = "cash"), listOf(existing)))
    }
}
