@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cibi.money.data.Account
import com.cibi.money.data.Budget
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.Operation
import com.cibi.money.data.ReportLine
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.monthlyReport
import com.cibi.money.data.reportCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

@Composable
fun ReportsScreen(
    accounts: List<Account>,
    categories: List<Category>,
    budgets: List<Budget>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
    onMessage: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selected by remember { mutableStateOf<Pair<String, Set<String>>?>(null) }
    val month = YearMonth.parse(monthText)
    val startDay = remember { context.budgetStartDay() }
    val report = monthlyReport(month, accounts, categories, budgets, debts, cards, operations, budgetStartDay = startDay)
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val stream = requireNotNull(context.contentResolver.openOutputStream(uri))
                            stream.use { it.write(reportCsv(report, accounts, categories, debts, cards).toByteArray(Charsets.UTF_8)) }
                        }
                        onMessage(null)
                    } catch (_: Exception) {
                        onMessage("Couldn't export the CSV. Try another folder.")
                    }
                }
            }
        }
    val select: (String, List<Operation>) -> Unit = { title, entries ->
        selected = title to entries.map(Operation::id).toSet()
    }
    val income = report.entries.filter { it.kind in setOf("income", "debt_interest_received") }
    val spending =
        report.entries.filter {
            it.kind in
                setOf("expense", "refund", "card_purchase", "card_refund", "card_interest", "debt_interest_charge", "debt_writeoff")
        }
    Page("Reports", "One month at a time.", onBack = onBack) {
        item {
            MonthStepper(month) {
                monthText = it.toString()
                selected = null
            }
        }
        item {
            SectionHeader("Overview")
            InsetGroup {
                ValueRow("Income", formatAmountMinor(report.incomeMinor), chevron = true, onClick = { select("Income", income) })
                CellDivider()
                ValueRow("Spending", formatAmountMinor(report.expenseMinor), chevron = true, onClick = { select("Spending", spending) })
                CellDivider()
                ValueRow("Budget", formatAmountMinor(report.budgetLimitMinor))
                CellDivider()
                ValueRow("Budget used", formatAmountMinor(report.budgetSpentMinor))
                CellDivider()
                ValueRow("Budget remaining", formatAmountMinor(report.budgetLimitMinor - report.budgetSpentMinor))
                CellDivider()
                ActionCell("Export CSV", { export.launch("cmon-${report.month}.csv") })
            }
            SectionFooter("Tap a line with an arrow to see its entries at the bottom.")
        }
        if (report.budgetLines.isNotEmpty()) {
            item {
                SectionHeader("Budgets")
                InsetGroup {
                    report.budgetLines.forEachIndexed { index, line ->
                        if (index > 0) CellDivider()
                        ValueRow(
                            line.label,
                            "${formatAmountMinor(line.spentMinor)} / ${formatAmountMinor(line.limitMinor)}",
                            chevron = true,
                            onClick = { select(line.label, line.entries) },
                        )
                    }
                }
            }
        }
        item { ReportSection("Categories", report.categories, select) }
        item { ReportSection("Accounts at month end", report.accountBalances, select) }
        item { ReportSection("Debts at month end", report.debtBalances, select) }
        item { ReportSection("Cards owed at month end", report.cardBalances, select) }
        selected?.let { (title, ids) ->
            val entries = report.entries.filter { it.id in ids }
            item {
                SectionHeader("Entries: $title")
                InsetGroup {
                    if (entries.isEmpty()) NoteRow("No entries in this month.")
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) CellDivider()
                        ValueRow(
                            entryTitle(entry.kind),
                            value = formatAmountMinor(entry.amountMinor),
                            detail = readableDate(entry.entryDate) + if (entry.note.isNotBlank()) " · ${entry.note}" else "",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportSection(
    title: String,
    lines: List<ReportLine>,
    onSelect: (String, List<Operation>) -> Unit,
) {
    if (lines.isEmpty()) return
    SectionHeader(title)
    InsetGroup {
        lines.forEachIndexed { index, line ->
            if (index > 0) CellDivider()
            ValueRow(
                line.label,
                formatAmountMinor(line.amountMinor),
                chevron = true,
                onClick = { onSelect(line.label, line.entries) },
            )
        }
    }
}
