package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

fun outstanding(
    debt: Debt,
    operations: List<Operation>,
): Long {
    var amount = debt.openingMinor
    operations.filter { !it.deleted && it.debtId == debt.id }.forEach { operation ->
        amount =
            when (operation.kind) {
                "borrow", "lend", "debt_interest_charge" -> Math.addExact(amount, operation.amountMinor)
                "debt_payment", "debt_collection" -> Math.subtractExact(amount, operation.amountMinor)
                else -> amount
            }
    }
    return amount
}

fun cardOwed(
    card: Card,
    operations: List<Operation>,
): Long {
    var amount = card.openingOwedMinor
    operations.filter { !it.deleted && it.cardId == card.id }.forEach { operation ->
        amount =
            when (operation.kind) {
                "card_purchase", "card_interest" -> Math.addExact(amount, operation.amountMinor)
                "card_refund", "card_payment" -> Math.subtractExact(amount, operation.amountMinor)
                else -> amount
            }
    }
    return amount
}

fun lastStatementDate(
    card: Card,
    today: LocalDate,
): LocalDate {
    val month = YearMonth.from(today)
    val thisMonth = month.atDay(card.statementDay.coerceAtMost(month.lengthOfMonth()))
    val statementMonth = if (thisMonth.isAfter(today)) month.minusMonths(1) else month
    return statementMonth.atDay(card.statementDay.coerceAtMost(statementMonth.lengthOfMonth()))
}

fun cardDueDate(
    card: Card,
    today: LocalDate,
): LocalDate {
    val statement = lastStatementDate(card, today)
    var dueMonth = if (card.dueDay <= card.statementDay) YearMonth.from(statement).plusMonths(1) else YearMonth.from(statement)
    var dueDate = dueMonth.atDay(card.dueDay.coerceAtMost(dueMonth.lengthOfMonth()))
    while (dueDate.isBefore(LocalDate.parse(card.openedOn))) {
        dueMonth = dueMonth.plusMonths(1)
        dueDate = dueMonth.atDay(card.dueDay.coerceAtMost(dueMonth.lengthOfMonth()))
    }
    return dueDate
}

fun cardCycleSpending(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
): Long {
    val cutoff = lastStatementDate(card, today).toString()
    return operations
        .filter { !it.deleted && it.cardId == card.id && it.entryDate > cutoff && it.entryDate <= today.toString() }
        .sumOf {
            when (it.kind) {
                "card_purchase" -> it.amountMinor
                "card_refund" -> -it.amountMinor
                else -> 0L
            }
        }
}

fun cardBilledAmount(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
): Long {
    val cutoff = lastStatementDate(card, today).toString()
    val billed =
        card.openingOwedMinor +
            operations
                .filter { !it.deleted && it.cardId == card.id && it.entryDate <= cutoff }
                .sumOf {
                    when (it.kind) {
                        "card_purchase", "card_interest" -> it.amountMinor
                        "card_refund", "card_payment" -> -it.amountMinor
                        else -> 0L
                    }
                }
    val afterStatement =
        operations
            .filter {
                !it.deleted &&
                    it.cardId == card.id &&
                    it.entryDate > cutoff &&
                    it.entryDate <= today.toString()
            }.sumOf {
                when (it.kind) {
                    "card_payment", "card_refund" -> it.amountMinor
                    else -> 0L
                }
            }
    return (billed - afterStatement).coerceAtLeast(0)
}
