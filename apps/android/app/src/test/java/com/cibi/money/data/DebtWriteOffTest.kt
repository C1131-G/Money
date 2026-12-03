package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DebtWriteOffTest {
    private val debt = Debt("debt", "owner", "lent", "Friend", 5_000, "2026-01-01", null)
    private val account = Account("bank", "owner", "Bank", "bank", 10_000, "2026-01-01")

    private fun writeOff(deleted: Boolean = false) =
        Operation(
            id = "lost",
            ownerId = "owner",
            kind = "debt_writeoff",
            amountMinor = 5_000,
            fromAccountId = null,
            toAccountId = null,
            categoryId = null,
            paymentMethod = null,
            note = "Moved away",
            entryDate = "2026-02-01",
            createdAt = "2026-02-01T00:00:00Z",
            deleted = deleted,
            debtId = debt.id,
        )

    @Test fun writeOffIsALossThatMovesNoMoneyAndCanBeUndone() {
        val lost = listOf(writeOff())
        assertEquals(0L, outstanding(debt, lost))
        assertEquals(5_000L, totalSpent(lost))
        assertEquals(0L, totalIncome(lost))
        assertEquals(10_000L, balance(account, lost))
        assertEquals(5_000L, outstanding(debt, listOf(writeOff(deleted = true))))
    }
}
