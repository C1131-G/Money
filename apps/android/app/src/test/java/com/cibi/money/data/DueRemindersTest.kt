package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DueRemindersTest {
    private val debt = Debt("debt", "owner", "borrowed", "Friend", 5_000, "2026-01-01", "2026-02-10")
    private val card = Card("card", "owner", "Visa", 2_000, "2026-01-01", 20, 10)

    @Test
    fun remindersFireOnChosenAdvanceAndDueDate() {
        assertEquals(2, dueReminders(LocalDate.of(2026, 2, 7), 3, listOf(debt), listOf(card), emptyList()).size)
        assertEquals(2, dueReminders(LocalDate.of(2026, 2, 10), 3, listOf(debt), listOf(card), emptyList()).size)
        assertTrue(dueReminders(LocalDate.of(2026, 2, 8), 3, listOf(debt), listOf(card), emptyList()).isEmpty())
    }

    @Test
    fun paidBalancesDoNotRemind() {
        val payment =
            Operation(
                "pay",
                "owner",
                "debt_payment",
                5_000,
                "bank",
                null,
                null,
                null,
                "",
                "2026-02-06",
                "2026-02-06T00:00:00Z",
                debtId = "debt",
            )
        assertTrue(dueReminders(LocalDate.of(2026, 2, 7), 3, listOf(debt), emptyList(), listOf(payment)).isEmpty())
        assertTrue(dueReminders(LocalDate.of(2026, 2, 7), -1, listOf(debt), listOf(card), emptyList()).isEmpty())
    }

    @Test
    fun cardPaymentStopsTheUpcomingAlert() {
        val payment =
            Operation(
                "card-payment",
                "owner",
                "card_payment",
                2_000,
                "bank",
                null,
                null,
                null,
                "",
                "2026-02-06",
                "2026-02-06T00:00:00Z",
                cardId = "card",
            )
        assertTrue(dueReminders(LocalDate.of(2026, 2, 7), 3, emptyList(), listOf(card), listOf(payment)).isEmpty())
    }
}
