package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickEntryTest {
    private val blank = Operation("id", "me", "expense", 100, null, null, null, null, "", "2026-03-04", "2026-03-04T10:00:00Z")

    @Test
    fun spendingFromAnAccountIsAnExpense() {
        val result = withChoice(blank, EntryMode.SPEND, EntryChoice(from = "bank", categoryId = "food"))

        assertEquals("expense", result.kind)
        assertEquals("bank", result.fromAccountId)
        assertNull(result.toAccountId)
        assertNull(result.cardId)
        assertEquals("food", result.categoryId)
    }

    @Test
    fun spendingOnACardIsACardPurchaseThatMovesNoAccount() {
        val result = withChoice(blank, EntryMode.SPEND, EntryChoice(from = cardChoice("visa"), categoryId = "food"))

        assertEquals("card_purchase", result.kind)
        assertEquals("visa", result.cardId)
        assertNull(result.fromAccountId)
        assertNull(result.toAccountId)
    }

    @Test
    fun aRefundGoesBackToWhatPaid() {
        val account = withChoice(blank, EntryMode.SPEND, EntryChoice(from = "bank", categoryId = "food"), refund = true)
        val card = withChoice(blank, EntryMode.SPEND, EntryChoice(from = cardChoice("visa"), categoryId = "food"), refund = true)

        assertEquals("refund", account.kind)
        assertEquals("bank", account.toAccountId)
        assertNull(account.fromAccountId)
        assertEquals("card_refund", card.kind)
        assertEquals("visa", card.cardId)
    }

    @Test
    fun transferringToACardPaysIt() {
        val result = withChoice(blank, EntryMode.TRANSFER, EntryChoice("bank", cardChoice("visa"), "food"))

        assertEquals("card_payment", result.kind)
        assertEquals("bank", result.fromAccountId)
        assertEquals("visa", result.cardId)
        assertNull(result.toAccountId)
        assertNull(result.categoryId)
    }

    @Test
    fun lendingKeepsThePersonAndNoCategory() {
        val result = withChoice(blank.copy(debtId = "raj"), EntryMode.LEND, EntryChoice("bank", "wallet", "food"))

        assertEquals("lend", result.kind)
        assertEquals("bank", result.fromAccountId)
        assertNull(result.toAccountId)
        assertNull(result.categoryId)
        assertEquals("raj", result.debtId)
    }

    @Test
    fun theLastChoiceComesFromTheNewestEntryOfThatMode() {
        val operations =
            listOf(
                blank.copy(id = "old", kind = "transfer", fromAccountId = "bank", toAccountId = "cash"),
                blank.copy(
                    id = "new",
                    kind = "card_payment",
                    fromAccountId = "bank",
                    cardId = "visa",
                    createdAt = "2026-03-05T10:00:00Z",
                ),
                blank.copy(id = "gone", kind = "transfer", fromAccountId = "x", createdAt = "2026-03-06T10:00:00Z", deleted = true),
            )

        assertEquals(EntryChoice("bank", cardChoice("visa")), lastChoice(EntryMode.TRANSFER, operations))
        assertEquals(EntryChoice(), lastChoice(EntryMode.INCOME, operations))
    }

    @Test
    fun editingAnEntryAndSavingItUnchangedKeepsIt() {
        val refund = blank.copy(kind = "card_refund", cardId = "visa", categoryId = "food")

        assertEquals(refund, withChoice(refund, entryMode(refund.kind), entryChoice(refund), refund = true))
    }
}
