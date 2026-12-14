package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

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
                "card_purchase", "card_interest", "card_cash", "debt_payment", "lend" -> Math.addExact(amount, operation.amountMinor)
                "card_refund", "card_payment" -> Math.subtractExact(amount, operation.amountMinor)
                else -> amount
            }
    }
    return amount
}

/** What can still be spent on the card, or null when its limit was not entered. */
fun cardAvailable(
    card: Card,
    operations: List<Operation>,
): Long? = if (card.limitMinor > 0) card.limitMinor - cardOwed(card, operations) else null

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
                "card_purchase", "card_cash", "debt_payment", "lend" -> it.amountMinor
                "card_refund" -> -it.amountMinor
                else -> 0L
            }
        }
}

const val MAX_EMI_MONTHS = 60

/** The first bill an entry made on [date] appears on. */
fun firstStatementDate(
    card: Card,
    date: LocalDate,
): LocalDate {
    val month = YearMonth.from(date)
    val thisMonth = month.atDay(card.statementDay.coerceAtMost(month.lengthOfMonth()))
    if (!date.isAfter(thisMonth)) return thisMonth
    val next = month.plusMonths(1)
    return next.atDay(card.statementDay.coerceAtMost(next.lengthOfMonth()))
}

/** One month's part of an EMI. The last bill also takes what does not divide evenly. */
fun emiInstallment(
    amountMinor: Long,
    months: Int,
): Long = amountMinor / months

/** A card purchase being paid off monthly. [billedMonths] of its parts have been on a bill. */
data class CardEmi(
    val operation: Operation,
    val billedMonths: Int,
)

private fun billsSoFar(
    card: Card,
    operation: Operation,
    today: LocalDate,
): Int {
    val first = firstStatementDate(card, LocalDate.parse(operation.entryDate))
    val last = lastStatementDate(card, today)
    if (first.isAfter(last)) return 0
    return (ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(last)) + 1)
        .toInt()
        .coerceAtMost(operation.emiMonths)
}

/** EMIs on this card that still have parts to come on later bills. */
fun cardEmis(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
): List<CardEmi> =
    operations
        .filter { !it.deleted && it.cardId == card.id && it.emiMonths > 0 }
        .map { CardEmi(it, billsSoFar(card, it, today)) }
        .filter { it.billedMonths < it.operation.emiMonths }
        .sortedBy { it.operation.entryDate }

/** What of a purchase or charge has been on a bill: all of it, or the EMI parts billed so far. */
private fun billedPart(
    card: Card,
    operation: Operation,
    today: LocalDate,
): Long {
    if (operation.emiMonths == 0) return operation.amountMinor
    val bills = billsSoFar(card, operation, today)
    if (bills == operation.emiMonths) return operation.amountMinor
    return emiInstallment(operation.amountMinor, operation.emiMonths) * bills
}

/** One month's part of an EMI: the [number]th of the purchase's months. */
data class EmiPart(
    val number: Int,
    val months: Int,
    val amountMinor: Long,
)

/** The EMI parts that first appear on the bill made on [statement]. */
fun emiParts(
    card: Card,
    operations: List<Operation>,
    statement: LocalDate,
): List<EmiPart> =
    operations
        .filter { !it.deleted && it.cardId == card.id && it.emiMonths > 0 }
        .sortedBy { it.entryDate }
        .mapNotNull {
            val amount = billedPart(card, it, statement) - billedPart(card, it, statement.minusDays(1))
            if (amount > 0) EmiPart(billsSoFar(card, it, statement), it.emiMonths, amount) else null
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
                        "card_purchase", "card_interest", "card_cash", "debt_payment", "lend" -> billedPart(card, it, today)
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
