package com.cibi.money.data

import java.math.BigDecimal
import java.time.YearMonth

data class ReportLine(
    val label: String,
    val amountMinor: Long,
    val entries: List<Operation>,
)

data class MonthlyReport(
    val month: YearMonth,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val budgetLimitMinor: Long,
    val budgetSpentMinor: Long,
    val accountBalances: List<ReportLine>,
    val debtBalances: List<ReportLine>,
    val cardBalances: List<ReportLine>,
    val categories: List<ReportLine>,
    val entries: List<Operation>,
)

fun monthlyReport(
    month: YearMonth,
    accounts: List<Account>,
    categories: List<Category>,
    budgets: List<Budget>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
): MonthlyReport {
    val end = month.atEndOfMonth().toString()
    val throughEnd = operations.filter { !it.deleted && it.entryDate <= end }
    val entries = throughEnd.filter { it.entryDate.startsWith(month.toString()) }
    val categoryLines =
        categories.mapNotNull { category ->
            val matching = entries.filter { it.categoryId == category.id }
            if (matching.isEmpty()) null else ReportLine(category.name, if (category.kind == "income") totalIncome(matching) else totalSpent(matching), matching)
        }
    return MonthlyReport(
        month = month,
        incomeMinor = totalIncome(entries),
        expenseMinor = totalSpent(entries),
        budgetLimitMinor = budgets.filter { it.month == month.toString() }.sumOf { it.limitMinor },
        budgetSpentMinor = budgets.filter { it.month == month.toString() }.sumOf { budgetSpent(it, entries) },
        accountBalances = accounts.filter { it.openedOn <= end }.map { account ->
            ReportLine(account.name, balance(account, throughEnd), entries.filter { it.fromAccountId == account.id || it.toAccountId == account.id })
        },
        debtBalances = debts.filter { it.openedOn <= end }.map { debt ->
            ReportLine(debt.name, outstanding(debt, throughEnd), entries.filter { it.debtId == debt.id })
        },
        cardBalances = cards.filter { it.openedOn <= end }.map { card ->
            ReportLine(card.name, cardOwed(card, throughEnd), entries.filter { it.cardId == card.id })
        },
        categories = categoryLines,
        entries = entries,
    )
}

fun reportCsv(
    report: MonthlyReport,
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
): String {
    val accountNames = accounts.associate { it.id to it.name }
    val categoryNames = categories.associate { it.id to it.name }
    val debtNames = debts.associate { it.id to it.name }
    val cardNames = cards.associate { it.id to it.name }
    val rows = mutableListOf("Date,Type,Category,From account,To account,Amount INR,Note,Debt,Card")
    report.entries.sortedWith(compareBy<Operation> { it.entryDate }.thenBy { it.createdAt }).forEach { operation ->
        rows +=
            listOf(
                operation.entryDate,
                operation.kind,
                categoryNames[operation.categoryId].orEmpty(),
                accountNames[operation.fromAccountId].orEmpty(),
                accountNames[operation.toAccountId].orEmpty(),
                BigDecimal.valueOf(operation.amountMinor, 2).toPlainString(),
                operation.note,
                debtNames[operation.debtId].orEmpty(),
                cardNames[operation.cardId].orEmpty(),
            ).joinToString(",", transform = ::csvCell)
    }
    return "\uFEFF" + rows.joinToString("\r\n", postfix = "\r\n")
}

private fun csvCell(value: String): String {
    val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
    return "\"${safe.replace("\"", "\"\"")}\""
}
