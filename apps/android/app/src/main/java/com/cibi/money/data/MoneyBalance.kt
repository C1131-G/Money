package com.cibi.money.data

fun balance(
    account: Account,
    operations: List<Operation>,
): Long {
    var result = account.openingBalanceMinor
    operations.filter { !it.deleted }.forEach { operation ->
        if (operation.fromAccountId == account.id) result = Math.subtractExact(result, operation.amountMinor)
        if (operation.toAccountId == account.id) result = Math.addExact(result, operation.amountMinor)
    }
    return result
}

fun totalIncome(operations: List<Operation>) =
    operations.filter { !it.deleted && it.kind in setOf("income", "debt_interest_received") }.sumOf { it.amountMinor }

fun totalSpent(operations: List<Operation>) =
    operations
        .filter { !it.deleted && it.kind in setOf("expense", "card_purchase", "card_interest", "debt_interest_charge", "debt_writeoff") }
        .sumOf { it.amountMinor } -
        operations.filter { !it.deleted && it.kind in setOf("refund", "card_refund") }.sumOf { it.amountMinor }

fun budgetSpent(
    budget: Budget,
    operations: List<Operation>,
): Long =
    operations
        .filter { !it.deleted && it.categoryId == budget.categoryId && it.entryDate.startsWith(budget.month) }
        .sumOf {
            when (it.kind) {
                "expense", "card_purchase", "card_interest", "debt_interest_charge" -> it.amountMinor
                "refund", "card_refund" -> -it.amountMinor
                else -> 0L
            }
        }
