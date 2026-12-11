package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

/** One thing to pay by a date: an EMI part, the rest of a card bill, or a loan that is due. */
data class UpcomingPayment(
    val name: String,
    val dueOn: LocalDate,
    /** What is still to pay, or what was paid when [paid]. */
    val amountMinor: Long,
    val detail: String,
    val paid: Boolean = false,
    /** Set when it can be paid by itself: an EMI part or a whole card bill has its card, a loan its debt. */
    val card: Card? = null,
    val debt: Debt? = null,
)

/**
 * Every EMI part still to come, and everything else due up to the end of next month, anything
 * overdue included, soonest first. Bills still to come hold what is on the card now.
 */
fun upcomingPayments(
    cards: List<Card>,
    debts: List<Debt>,
    operations: List<Operation>,
    today: LocalDate,
): List<UpcomingPayment> {
    val end = YearMonth.from(today).plusMonths(1).atEndOfMonth()
    val bills = cards.filter { !it.deleted }.flatMap { cardPayments(it, operations, today, end) }
    val loans =
        debts
            .filter { !it.deleted && it.kind != "lent" }
            .mapNotNull { debt ->
                val dueOn = debt.dueOn?.let(LocalDate::parse) ?: return@mapNotNull null
                val amount = outstanding(debt, operations)
                if (amount <= 0 || dueOn.isAfter(end)) return@mapNotNull null
                UpcomingPayment(debt.name, dueOn, amount, if (debt.kind == "loan") "Loan" else "Borrowed", debt = debt)
            }
    return (bills + loans).sortedBy { it.dueOn }
}

/** The unpaid bill, then what each coming bill adds to it, split into its EMI parts and the rest. */
private fun cardPayments(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
    end: LocalDate,
): List<UpcomingPayment> {
    val charges = operations.filter { it.kind != "card_payment" }
    val payments = mutableListOf<UpcomingPayment>()
    var statement = lastStatementDate(card, today)
    var billed = cardBilledAmount(card, operations, today)
    var unpaid = billed
    var due = cardDueDate(card, today)
    while (!due.isAfter(end) || cardEmis(card, operations, statement.minusDays(1)).isNotEmpty()) {
        val parts = emiParts(card, operations, statement)
        val added =
            cardBilledAmount(card, charges, statement) -
                cardBilledAmount(card, charges, lastStatementDate(card, statement.minusDays(1)))
        // Money paid toward this bill goes to its EMI parts first.
        var covered = (added - unpaid).coerceAtLeast(0)
        var rest = unpaid
        parts.forEach { part ->
            val paidNow = minOf(covered, part.amountMinor)
            covered -= paidNow
            val left = minOf(part.amountMinor - paidNow, rest)
            rest -= left
            val detail = "EMI ${part.number} of ${part.months}"
            payments +=
                if (left > 0) {
                    UpcomingPayment(card.name, due, left, detail, card = card)
                } else {
                    UpcomingPayment(card.name, due, part.amountMinor, detail, paid = true)
                }
        }
        if (rest > 0 && !due.isAfter(end)) {
            payments +=
                if (parts.isEmpty()) {
                    UpcomingPayment(card.name, due, rest, "Card bill", card = card)
                } else {
                    UpcomingPayment(card.name, due, rest, "Other card spending")
                }
        }
        statement = firstStatementDate(card, statement.plusDays(1))
        val total = cardBilledAmount(card, operations, statement)
        unpaid = total - billed
        billed = total
        due = cardDueDate(card, statement)
    }
    return payments
}
