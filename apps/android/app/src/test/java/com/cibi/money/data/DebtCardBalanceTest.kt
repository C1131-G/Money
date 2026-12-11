package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DebtCardBalanceTest {
    private val borrowed = Debt("borrowed", "owner", "borrowed", "Friend", 10_000, "2026-12-02", "2026-12-20")
    private val lent = Debt("lent", "owner", "lent", "Sibling", 5_000, "2026-12-02", null)
    private val card = Card("card", "owner", "Card", 2_000, "2026-12-02", 5, 25)

    private fun entry(
        kind: String,
        amount: Long,
        date: String = "2026-12-02",
        debtId: String? = null,
        cardId: String? = null,
    ) = Operation(
        "$kind-$amount",
        "owner",
        kind,
        amount,
        null,
        null,
        null,
        null,
        "",
        date,
        "2026-12-02T00:00:00Z",
        debtId = debtId,
        cardId = cardId,
    )

    @Test
    fun debtPrincipalAndInterestRemainSeparateFromIncomeAndSpending() {
        val entries =
            listOf(
                entry("borrow", 3_000, debtId = borrowed.id),
                entry("debt_interest_charge", 500, debtId = borrowed.id),
                entry("debt_payment", 4_000, debtId = borrowed.id),
                entry("lend", 2_000, debtId = lent.id),
                entry("debt_collection", 1_000, debtId = lent.id),
                entry("debt_interest_received", 100, debtId = lent.id),
            )
        assertEquals(9_500, outstanding(borrowed, entries))
        assertEquals(DebtBreakdown(9_500, 0), debtBreakdown(borrowed, entries))
        assertEquals(6_000, outstanding(lent, entries))
        assertEquals(100, totalIncome(entries))
        assertEquals(500, totalSpent(entries))
    }

    @Test
    fun partialRepaymentPaysInterestBeforePrincipal() {
        val entries =
            listOf(
                entry("debt_interest_charge", 500, debtId = borrowed.id),
                entry("debt_payment", 200, debtId = borrowed.id),
            )
        assertEquals(DebtBreakdown(10_000, 300), debtBreakdown(borrowed, entries))
    }

    @Test
    fun cardPurchaseCountsOnceAndPaymentOnlyReducesOwed() {
        val entries =
            listOf(
                entry("card_purchase", 3_000, "2026-12-06", cardId = card.id),
                entry("card_refund", 500, "2026-12-06", cardId = card.id),
                entry("card_interest", 100, "2026-12-06", cardId = card.id),
                entry("card_payment", 1_000, "2026-12-06", cardId = card.id),
            )
        assertEquals(3_600, cardOwed(card, entries))
        assertEquals(2_600, totalSpent(entries))
        assertEquals(2_500, cardCycleSpending(card, entries, LocalDate.parse("2026-12-06")))
        assertEquals(500, cardBilledAmount(card, entries, LocalDate.parse("2026-12-06")))
    }

    @Test
    fun emiPurchaseIsOwedInFullButBilledMonthByMonth() {
        val monthly = card.copy(openingOwedMinor = 0, statementDay = 25, dueDay = 5)
        val purchase = entry("card_purchase", 10_000, "2026-12-10", cardId = card.id).copy(emiMonths = 3)

        fun billed(
            today: String,
            vararg more: Operation,
        ) = cardBilledAmount(monthly, listOf(purchase) + more, LocalDate.parse(today))

        assertEquals(10_000, cardOwed(monthly, listOf(purchase)))
        assertEquals(0, billed("2026-12-24"))
        assertEquals(3_333, billed("2026-12-25"))
        val paid = entry("card_payment", 3_333, "2027-01-05", cardId = card.id)
        assertEquals(0, billed("2027-01-05", paid))
        assertEquals(3_333, billed("2027-01-25", paid))
        // The last bill takes the remainder, and nothing is added after it.
        assertEquals(6_667, billed("2027-02-25", paid))
        assertEquals(6_667, billed("2027-06-25", paid))
        assertEquals(1, cardEmis(monthly, listOf(purchase), LocalDate.parse("2027-01-24")).single().billedMonths)
        assertEquals(emptyList<CardEmi>(), cardEmis(monthly, listOf(purchase), LocalDate.parse("2027-02-25")))
    }

    @Test
    fun spendingAndEmiUseTheLimitAndPayingGivesItBack() {
        val limited = card.copy(openingOwedMinor = 0, limitMinor = 50_000)
        val emi = entry("card_purchase", 12_000, cardId = card.id).copy(emiMonths = 6)
        val purchase = entry("card_purchase", 3_000, cardId = card.id)
        val payment = entry("card_payment", 2_000, cardId = card.id)
        assertEquals(35_000L, cardAvailable(limited, listOf(emi, purchase)))
        assertEquals(37_000L, cardAvailable(limited, listOf(emi, purchase, payment)))
        assertEquals(null, cardAvailable(card, emptyList()))
    }

    @Test
    fun cardDueDateFollowsStatementAndOpeningDate() {
        assertEquals(LocalDate.parse("2026-12-25"), cardDueDate(card, LocalDate.parse("2026-12-02")))
        assertEquals(LocalDate.parse("2026-12-25"), cardDueDate(card, LocalDate.parse("2026-12-06")))
        val monthEndCard = card.copy(statementDay = 31, dueDay = 31)
        assertEquals(LocalDate.parse("2027-01-31"), lastStatementDate(monthEndCard, LocalDate.parse("2027-02-15")))
        assertEquals(LocalDate.parse("2027-02-28"), cardDueDate(monthEndCard, LocalDate.parse("2027-02-15")))
    }
}
