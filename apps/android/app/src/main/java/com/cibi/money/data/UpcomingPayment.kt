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
    /** What it is paid to: a card for an EMI part or the rest of a bill, a debt for a loan. */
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

/** One month's payment rows and the cash needed to cover the unpaid ones. */
internal data class PaymentMonth(
    val month: YearMonth,
    val payments: List<UpcomingPayment>,
) {
    val unpaidMinor = payments.filterNot { it.paid }.sumOf { it.amountMinor }

    fun balanceAfter(availableMinor: Long) = availableMinor - unpaidMinor
}

/** Overdue payments count in the current month; future installments stay in their own months. */
internal fun paymentMonths(
    payments: List<UpcomingPayment>,
    today: LocalDate,
): List<PaymentMonth> {
    val currentMonth = YearMonth.from(today)
    return payments
        .sortedBy { it.dueOn }
        .groupBy { maxOf(YearMonth.from(it.dueOn), currentMonth) }
        .map { (month, rows) -> PaymentMonth(month, rows) }
}

internal fun List<PaymentMonth>.nextUnpaidMonth() = firstOrNull { it.unpaidMinor > 0 }

/** What the cards want next: everything unpaid up to the first due date still to come, and that date. */
fun nextCardBill(
    payments: List<UpcomingPayment>,
    today: LocalDate,
): Pair<LocalDate, Long>? {
    val unpaid = payments.filter { it.card != null && !it.paid }
    val due = unpaid.firstOrNull { !it.dueOn.isBefore(today) }?.dueOn ?: unpaid.lastOrNull()?.dueOn ?: return null
    return due to unpaid.filter { !it.dueOn.isAfter(due) }.sumOf { it.amountMinor }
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
        val other = (added - parts.sumOf { it.amountMinor }).coerceAtLeast(0)
        // Money paid toward this bill goes to its EMI parts first, unless it is exactly the rest of the bill.
        var covered = (added - unpaid).coerceAtLeast(0)
        val otherPaidAlone = other > 0 && covered == other
        if (otherPaidAlone) covered = 0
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
        if (!due.isAfter(end)) {
            val detail = if (parts.isEmpty()) "Card bill" else "Other card spending"
            if (rest > 0) {
                payments += UpcomingPayment(card.name, due, rest, detail, card = card)
            } else if (parts.isNotEmpty() && other > 0) {
                payments += UpcomingPayment(card.name, due, other, detail, paid = true)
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
