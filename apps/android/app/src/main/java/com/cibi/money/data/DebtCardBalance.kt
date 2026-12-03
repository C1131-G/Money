package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

data class DebtBreakdown(
    val principalMinor: Long,
    val interestMinor: Long,
) {
    val totalMinor get() = Math.addExact(principalMinor, interestMinor)
}

fun debtBreakdown(
    debt: Debt,
    operations: List<Operation>,
): DebtBreakdown {
    var principal = debt.openingMinor
    var interest = 0L
    operations
        .filter { !it.deleted && it.debtId == debt.id }
        .sortedWith(compareBy<Operation> { it.entryDate }.thenBy { it.createdAt }.thenBy { it.id })
        .forEach { operation ->
            when (operation.kind) {
                "borrow", "lend" -> principal = Math.addExact(principal, operation.amountMinor)
                "debt_interest_charge" -> interest = Math.addExact(interest, operation.amountMinor)
                "debt_collection", "debt_writeoff" -> principal = Math.subtractExact(principal, operation.amountMinor)
                "debt_payment" -> {
                    val interestPayment = minOf(interest.coerceAtLeast(0), operation.amountMinor)
                    interest = Math.subtractExact(interest, interestPayment)
                    principal = Math.subtractExact(principal, operation.amountMinor - interestPayment)
                }
            }
        }
    return DebtBreakdown(principal, interest)
}

fun outstanding(
    debt: Debt,
    operations: List<Operation>,
): Long = debtBreakdown(debt, operations).totalMinor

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
