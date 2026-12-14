package com.cibi.money.data

import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

data class ReportLine(
    val label: String,
    val amountMinor: Long,
    val entries: List<Operation>,
)

data class BudgetReportLine(
    val label: String,
    val limitMinor: Long,
    val spentMinor: Long,
    val entries: List<Operation>,
)

data class MonthlyReport(
    val month: YearMonth,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val budgetLimitMinor: Long,
    val budgetSpentMinor: Long,
    val budgetLines: List<BudgetReportLine>,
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
    asOf: LocalDate = LocalDate.now(),
    budgetStartDay: Int = 1,
): MonthlyReport {
    val end = minOf(month.atEndOfMonth(), asOf).toString()
    val throughEnd = operations.filter { !it.deleted && it.entryDate <= end }
    val entries = throughEnd.filter { it.entryDate.startsWith(month.toString()) }
    val spending = spendingOperations(cards, throughEnd).filter { it.entryDate.startsWith(month.toString()) }
    val categoryLines =
        categories.mapNotNull { category ->
            val counted = if (category.kind == "income") entries else spending
            val matching = counted.filter { it.categoryId == category.id }
            if (matching.isEmpty()) {
                null
            } else {
                ReportLine(
                    category.name,
                    if (category.kind ==
                        "income"
                    ) {
                        totalIncome(matching)
                    } else {
                        totalSpent(matching)
                    },
                    matching,
                )
            }
        }
    // A budget period can run into the next month, past the report's own end.
    val upToToday = operations.filter { it.entryDate <= asOf.toString() }
    val monthBudgets = budgets.filter { !it.deleted && it.month == month.toString() }
    val budgetLines =
        monthBudgets.map { budget ->
            BudgetReportLine(
                categories.firstOrNull { it.id == budget.categoryId }?.name ?: "Category",
                budget.limitMinor,
                budgetSpent(budget, upToToday, budgetStartDay),
                budgetEntries(budget, upToToday, budgetStartDay),
            )
        }
    return MonthlyReport(
        month = month,
        incomeMinor = totalIncome(entries),
        expenseMinor = totalSpent(spending),
        budgetLimitMinor = monthBudgets.sumOf { it.limitMinor },
        budgetSpentMinor = budgetLines.sumOf { it.spentMinor },
        budgetLines = budgetLines,
        accountBalances =
            accounts.filter { !it.deleted && it.openedOn <= end }.map { account ->
                ReportLine(
                    account.name,
                    balance(account, throughEnd),
                    entries.filter {
                        it.fromAccountId == account.id ||
                            it.toAccountId == account.id
                    },
                )
            },
        debtBalances =
            debts.filter { it.openedOn <= end && (it.deletedAt == null || it.deletedAt.take(10) > end) }.map { debt ->
                ReportLine(
                    "${debt.kind.replaceFirstChar { it.uppercase() }} · ${debt.name}",
                    outstanding(debt, throughEnd),
                    entries.filter {
                        it.debtId ==
                            debt.id
                    },
                )
            },
        cardBalances =
            cards.filter { it.openedOn <= end && (it.deletedAt == null || it.deletedAt.take(10) > end) }.map { card ->
                ReportLine(card.name, cardOwed(card, throughEnd), entries.filter { it.cardId == card.id })
            },
        categories =
            categoryLines +
                spending.filter { it.kind == PAID_OUT }.groupBy { it.categoryId }.map { (category, paid) ->
                    ReportLine(otherSpendingName(category), totalSpent(paid), paid)
                },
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
