package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyBalanceTest {
    private val bank = Account("bank", "owner", "Bank", "bank", 10_000, "2026-12-02")
    private val wallet = Account("wallet", "owner", "Wallet", "wallet", 0, "2026-12-02")

    private fun operation(
        kind: String,
        amount: Long,
        from: String? = null,
        to: String? = null,
        deleted: Boolean = false,
    ) = Operation(kind + amount, "owner", kind, amount, from, to, null, null, "", "2026-12-02", "2026-12-02T00:00:00Z", deleted)

    @Test
    fun transfersMoveMoneyWithoutCreatingSpending() {
        val entries = listOf(operation("transfer", 2_000, "bank", "wallet"))
        assertEquals(8_000, balance(bank, entries))
        assertEquals(2_000, balance(wallet, entries))
        assertEquals(0, totalSpent(entries))
    }

    @Test
    fun refundAndDeletedExpenseCorrectSpending() {
        val entries =
            listOf(
                operation("expense", 3_000, from = "bank"),
                operation("refund", 500, to = "bank"),
                operation("expense", 200, from = "bank", deleted = true),
            )
        assertEquals(7_500, balance(bank, entries))
        assertEquals(2_500, totalSpent(entries))
    }

    @Test
    fun reconciliationDoesNotCountAsIncome() {
        val entries = listOf(operation("adjustment_in", 500, to = "bank"))
        assertEquals(10_500, balance(bank, entries))
        assertEquals(0, totalIncome(entries))
    }
}
