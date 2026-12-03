package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test

class InvestmentTest {
    private var next = 0

    private fun entry(
        kind: String,
        amount: Long,
        name: String,
        from: String? = null,
        to: String? = null,
    ) = Operation("${next++}", "owner", kind, amount, from, to, null, null, name, "2026-01-01", "2026-01-01T00:00:00Z")

    @Test fun tracksEachTypeSeparatelyAndIsNotSpending() {
        val bank = Account("bank", "owner", "Bank", "bank", 10_000, "2026-01-01")
        val entries =
            listOf(
                entry("invest_equity", 3_000, "Infosys", from = bank.id),
                entry("invest_equity", 1_000, "infosys "),
                entry("invest_mutual_fund", 2_000, "", from = bank.id),
                entry("withdraw_equity", 500, "Infosys", to = bank.id),
            )
        assertEquals(3_500L, invested(entries, "equity"))
        assertEquals(2_000L, invested(entries, "mutual_fund"))
        assertEquals(0L, invested(entries, "bond"))
        assertEquals(5_500L, invested(entries))
        assertEquals(listOf("Infosys" to 3_500L), holdings(entries, "equity"))
        assertEquals(listOf("Unnamed" to 2_000L), holdings(entries, "mutual_fund"))
        assertEquals(5_500L, balance(bank, entries))
        assertEquals(0L, totalSpent(entries))
        assertEquals(0L, totalIncome(entries))
        assertEquals("Mutual funds invested", investmentTitle("invest_mutual_fund"))
        assertEquals("Bonds taken out", investmentTitle("withdraw_bond"))
    }
}
