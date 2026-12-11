package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

/** One thing to pay by a date: a card bill, or a loan or borrowing that is due. */
data class UpcomingPayment(
    val name: String,
    val dueOn: LocalDate,
    val amountMinor: Long,
    /** How much of a card bill is EMI. */
    val emiMinor: Long = 0,
    val card: Card? = null,
)

/**
 * Everything due up to the end of next month, anything overdue included, soonest first.
 * Bills still to come hold what is on the card now.
 */
fun upcomingPayments(
    cards: List<Card>,
    debts: List<Debt>,
    operations: List<Operation>,
    today: LocalDate,
): List<UpcomingPayment> {
    val end = YearMonth.from(today).plusMonths(1).atEndOfMonth()
    val bills = cards.filter { !it.deleted }.flatMap { cardPayments(it, operations, today, end) }
    val due =
        debts
            .filter { !it.deleted && it.kind != "lent" }
            .mapNotNull { debt ->
                val dueOn = debt.dueOn?.let(LocalDate::parse) ?: return@mapNotNull null
                val amount = outstanding(debt, operations)
                if (amount > 0 && !dueOn.isAfter(end)) UpcomingPayment(debt.name, dueOn, amount) else null
            }
    return (bills + due).sortedBy { it.dueOn }
}

/** The unpaid bill, then what each coming bill adds to it, while they fall due by [end]. */
private fun cardPayments(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
    end: LocalDate,
): List<UpcomingPayment> {
    val payments = mutableListOf<UpcomingPayment>()
    var statement = lastStatementDate(card, today)
    var billed = cardBilledAmount(card, operations, today)
    var due = cardDueDate(card, today)
    var amount = billed
    while (!due.isAfter(end)) {
        if (amount > 0) {
            val emi = minOf(emiOnStatement(card, operations, statement), amount)
            payments += UpcomingPayment(card.name, due, amount, emi, card)
        }
        statement = firstStatementDate(card, statement.plusDays(1))
        val total = cardBilledAmount(card, operations, statement)
        amount = total - billed
        billed = total
        due = cardDueDate(card, statement)
    }
    return payments
}
