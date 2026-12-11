package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class UpcomingPaymentsTest {
    private val today = LocalDate.parse("2026-12-11")
    private val card = Card("card", "owner", "Slice", 1_621_000, "2026-11-26", 25, 5)

    private fun entry(
        kind: String,
        amount: Long,
        date: String,
        emiMonths: Int = 0,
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
        "2026-12-11T00:00:00Z",
        cardId = card.id,
        emiMonths = emiMonths,
    )

    private val operations =
        listOf(
            entry("card_purchase", 173_976, "2026-11-26", emiMonths = 2),
            entry("card_payment", 1_621_000, "2026-12-11"),
            entry("card_purchase", 24_800, "2026-12-11"),
        )

    private fun loan(
        name: String,
        amount: Long,
        dueOn: String?,
        kind: String = "loan",
    ) = Debt(name, "owner", kind, name, amount, "2026-12-11", dueOn)

    @Test
    fun nextMonthHoldsTheCardBillWithItsEmiAndLoansDueSoonestFirst() {
        val debts =
            listOf(
                loan("Snapmint", 114_700, "2027-01-03"),
                loan("Gold", 12_000_000, "2027-02-01"),
                loan("Friend", 5_000, null),
                loan("Lent", 5_000, "2027-01-02", kind = "lent"),
            )

        assertEquals(
            listOf(
                UpcomingPayment("Snapmint", LocalDate.parse("2027-01-03"), 114_700),
                UpcomingPayment("Slice", LocalDate.parse("2027-01-05"), 111_788, 86_988, card),
            ),
            upcomingPayments(listOf(card), debts, operations, today),
        )
    }

    @Test
    fun theFollowingBillHoldsOnlyWhatItAdds() {
        val payments = upcomingPayments(listOf(card), emptyList(), operations, LocalDate.parse("2027-01-01"))

        assertEquals(listOf(111_788L, 86_988L), payments.map { it.amountMinor })
        assertEquals(LocalDate.parse("2027-02-05"), payments.last().dueOn)
    }

    @Test
    fun anUnpaidBillPastItsDateStaysListed() {
        val unpaid = card.copy(openingOwedMinor = 5_000)

        val payments = upcomingPayments(listOf(unpaid), emptyList(), emptyList(), today)

        assertEquals(listOf(UpcomingPayment("Slice", LocalDate.parse("2026-12-05"), 5_000, card = unpaid)), payments)
    }
}
