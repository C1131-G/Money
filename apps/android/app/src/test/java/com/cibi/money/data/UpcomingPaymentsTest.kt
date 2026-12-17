package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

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

    private fun lines(payments: List<UpcomingPayment>) = payments.map { listOf(it.dueOn.toString(), it.amountMinor, it.detail, it.paid) }

    @Test
    fun everyEmiPartAndLoanIsListedByItselfSoonestFirst() {
        val debts =
            listOf(
                loan("Snapmint", 114_700, "2027-01-03"),
                loan("Gold", 12_000_000, "2027-02-01"),
                loan("Friend", 5_000, null),
                loan("Lent", 5_000, "2027-01-02", kind = "lent"),
            )

        assertEquals(
            listOf(
                listOf("2027-01-03", 114_700L, "Loan", false),
                listOf("2027-01-05", 86_988L, "EMI 1 of 2", false),
                listOf("2027-01-05", 24_800L, "Other card spending", false),
                listOf("2027-02-05", 86_988L, "EMI 2 of 2", false),
            ),
            lines(upcomingPayments(listOf(card), debts, operations, today)),
        )
    }

    @Test
    fun payingOneEmiEarlyMarksItPaidAndLeavesTheRest() {
        val paid = operations + entry("card_payment", 86_988, "2026-12-11")

        assertEquals(
            listOf(
                listOf("2027-01-05", 86_988L, "EMI 1 of 2", true),
                listOf("2027-01-05", 24_800L, "Other card spending", false),
                listOf("2027-02-05", 86_988L, "EMI 2 of 2", false),
            ),
            lines(upcomingPayments(listOf(card), emptyList(), paid, today)),
        )
    }

    @Test
    fun payingAnEmiAfterItsBillMarksItPaid() {
        val paid = operations + entry("card_payment", 86_988, "2027-01-01")

        assertEquals(
            listOf(
                listOf("2027-01-05", 86_988L, "EMI 1 of 2", true),
                listOf("2027-01-05", 24_800L, "Other card spending", false),
                listOf("2027-02-05", 86_988L, "EMI 2 of 2", false),
            ),
            lines(upcomingPayments(listOf(card), emptyList(), paid, LocalDate.parse("2027-01-01"))),
        )
    }

    @Test
    fun payingTheRestOfTheBillLeavesTheEmiToPay() {
        val paid = operations + entry("card_payment", 24_800, "2026-12-11")

        assertEquals(
            listOf(
                listOf("2027-01-05", 86_988L, "EMI 1 of 2", false),
                listOf("2027-01-05", 24_800L, "Other card spending", true),
                listOf("2027-02-05", 86_988L, "EMI 2 of 2", false),
            ),
            lines(upcomingPayments(listOf(card), emptyList(), paid, today)),
        )
    }

    @Test
    fun aLoanPaidWithTheCardIsOwedOnItsNextBillAndIsNotSpending() {
        val debt = loan("Snapmint", 54_900, "2027-01-03")
        val paid = operations + entry("debt_payment", 54_900, "2026-12-11").copy(debtId = debt.id)

        assertEquals(cardOwed(card, operations) + 54_900, cardOwed(card, paid))
        assertEquals(totalSpent(operations), totalSpent(paid))
        assertEquals(
            listOf(
                listOf("2027-01-05", 86_988L, "EMI 1 of 2", false),
                listOf("2027-01-05", 79_700L, "Other card spending", false),
                listOf("2027-02-05", 86_988L, "EMI 2 of 2", false),
            ),
            lines(upcomingPayments(listOf(card), listOf(debt), paid, today)),
        )
    }

    @Test
    fun theNextCardBillIsOneEmiPartAndTheSpending() {
        val payments = upcomingPayments(listOf(card), emptyList(), operations, today)

        assertEquals(LocalDate.parse("2027-01-05") to 111_788L, nextCardBill(payments, today))
    }

    @Test
    fun homeShowsShortfallAfterTheCardBillAndSeparateDues() {
        val december = LocalDate.parse("2026-12-17")
        val debt = loan("Separate installment", 108_000, "2027-01-12")
        val zeroed = card.copy(openingOwedMinor = 0)
        val charges =
            listOf(
                entry("card_purchase", 200_000, "2026-12-11", emiMonths = 2),
                entry("card_purchase", 493_000, "2026-12-11"),
            )
        val payments = upcomingPayments(listOf(zeroed), listOf(debt), charges, december)
        val january = paymentMonths(payments, december).nextUnpaidMonth()

        assertEquals(LocalDate.parse("2027-01-05") to 593_000L, nextCardBill(payments, december))
        assertEquals(YearMonth.parse("2027-01"), january?.month)
        assertEquals(701_000L, january?.unpaidMinor)
        assertEquals(-53_000L, january?.balanceAfter(648_000))
    }

    @Test
    fun homeCountsOverdueNowAndSkipsPaidOrLaterInstallments() {
        val rows =
            listOf(
                UpcomingPayment("Next month", LocalDate.parse("2027-01-05"), 900, "EMI"),
                UpcomingPayment("Paid", LocalDate.parse("2026-12-03"), 600, "EMI", paid = true),
                UpcomingPayment("Overdue", LocalDate.parse("2026-11-28"), 450, "Loan"),
                UpcomingPayment("Partially paid", LocalDate.parse("2026-12-19"), 200, "EMI"),
            )
        val december = paymentMonths(rows, today).nextUnpaidMonth()

        assertEquals(YearMonth.parse("2026-12"), december?.month)
        assertEquals(650L, december?.unpaidMinor)
        assertEquals(350L, december?.balanceAfter(1_000))
        assertNull(paymentMonths(rows.map { it.copy(paid = true) }, today).nextUnpaidMonth())
    }

    @Test
    fun onlyPayingWhatWasAlreadyOwedAddsToSpending() {
        val owing = card.copy(openingOwedMinor = 1_621_000)
        val later = operations + entry("card_payment", 24_800, "2027-01-04")

        assertEquals(totalSpent(later) + 1_621_000, totalSpent(spendingOperations(listOf(owing), later)))
    }

    @Test
    fun lendingAndPartRepaymentsAreSpentUnlessOnlyRecorded() {
        val moved =
            listOf(
                entry("lend", 5_000, "2026-12-11").copy(cardId = null, fromAccountId = "bank", debtId = "a"),
                entry("debt_payment", 3_000, "2026-12-11").copy(cardId = null, fromAccountId = "bank", debtId = "b"),
                entry("debt_writeoff", 5_000, "2026-12-12").copy(cardId = null, debtId = "a"),
                entry("debt_payment", 900, "2026-12-11").copy(cardId = null, debtId = "b"),
            )

        assertEquals(8_000L, totalSpent(spendingOperations(emptyList(), moved)))
    }

    @Test
    fun cashFromACardBilledOnThe20thIsDueThe5thAndIsNotSpending() {
        val billed = card.copy(openingOwedMinor = 0, statementDay = 20)
        val choice = EntryChoice(from = cardChoice(card.id), to = "bank")
        val taken =
            listOf("2026-12-20" to 100_000L, "2026-12-21" to 50_000L).map { (date, amount) ->
                withChoice(entry("transfer", amount, date).copy(cardId = null), EntryMode.TRANSFER, choice)
            }

        assertEquals(listOf("card_cash", "bank"), listOf(taken[0].kind, taken[0].toAccountId))
        assertEquals(0L, totalSpent(spendingOperations(listOf(billed), taken)))
        assertEquals(
            listOf(
                listOf("2027-01-05", 100_000L, "Card bill", false),
                listOf("2027-02-05", 50_000L, "Card bill", false),
            ),
            lines(upcomingPayments(listOf(billed), emptyList(), taken, LocalDate.parse("2027-01-01"))),
        )
    }

    @Test
    fun moneyLentWithACardIsOwedOnTheCardAndLeavesNoAccount() {
        val choice = EntryChoice(from = cardChoice(card.id), to = "bank")
        val lent = withChoice(entry("lend", 5_000, "2026-12-11").copy(cardId = null, debtId = "a"), EntryMode.LEND, choice)

        assertEquals(listOf("lend", card.id, null, null), listOf(lent.kind, lent.cardId, lent.fromAccountId, lent.toAccountId))
        assertEquals(cardOwed(card, operations) + 5_000, cardOwed(card, operations + lent))
        val before = totalSpent(spendingOperations(listOf(card), operations))
        assertEquals(before + 5_000, totalSpent(spendingOperations(listOf(card), operations + lent)))
    }

    @Test
    fun anUnpaidBillPastItsDateStaysListed() {
        val unpaid = card.copy(openingOwedMinor = 5_000)

        assertEquals(
            listOf(listOf("2026-12-05", 5_000L, "Card bill", false)),
            lines(upcomingPayments(listOf(unpaid), emptyList(), emptyList(), today)),
        )
    }
}
