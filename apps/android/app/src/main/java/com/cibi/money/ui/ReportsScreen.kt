@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var monthText by remember { mutableStateOf(YearMonth.now().toString()) }
    var selected by remember { mutableStateOf<Set<String>?>(null) }
    val month = runCatching { YearMonth.parse(monthText) }.getOrNull()
    val report = month?.let { monthlyReport(it, accounts, categories, budgets, debts, cards, operations) }
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null && report != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val stream = requireNotNull(context.contentResolver.openOutputStream(uri))
                            stream.use { it.write(reportCsv(report, accounts, categories, debts, cards).toByteArray(Charsets.UTF_8)) }
                        }
                        onMessage(null)
                    } catch (_: Exception) {
                        onMessage("Could not export CSV.")
                    }
                }
            }
        }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Reports", style = MaterialTheme.typography.headlineMedium)
        AppleTextField(monthText, {
            monthText = it
            selected = null
        }, label = { Text("Month YYYY-MM") }, singleLine = true)
        if (report == null) {
            Text("Enter a valid calendar month.", color = Apple.colors.red)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Monthly overview", style = MaterialTheme.typography.titleLarge)
            TintedButton(onClick = { export.launch("cmon-${report.month}.csv") }) { Text("Export CSV") }
        }
        ReportRow("Income", report.incomeMinor, report.entries.filter { it.kind in setOf("income", "debt_interest_received") }) {
            selected = it.map(Operation::id).toSet()
        }
        ReportRow(
            "Spending",
            report.expenseMinor,
            report.entries.filter {
                it.kind in setOf("expense", "refund", "card_purchase", "card_refund", "card_interest", "debt_interest_charge")
            },
        ) { selected = it.map(Operation::id).toSet() }
        Text("Budget ${formatAmountMinor(report.budgetLimitMinor)} · Used ${formatAmountMinor(report.budgetSpentMinor)}")
        Text("Budget remaining ${formatAmountMinor(report.budgetLimitMinor - report.budgetSpentMinor)}")
        report.budgetLines.forEach { line ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        selected = line.entries.map(Operation::id).toSet()
                    }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(line.label)
                Text("${formatAmountMinor(line.spentMinor)} / ${formatAmountMinor(line.limitMinor)}")
            }
        }
        ReportSection("Categories", report.categories) { selected = it.map(Operation::id).toSet() }
        ReportSection("Accounts at month end", report.accountBalances) { selected = it.map(Operation::id).toSet() }
        ReportSection("Debts at month end", report.debtBalances) { selected = it.map(Operation::id).toSet() }
        ReportSection("Cards owed at month end", report.cardBalances) { selected = it.map(Operation::id).toSet() }
        selected?.let { ids ->
            val entries = report.entries.filter { it.id in ids }
            HorizontalDivider()
            Text("Matching entries", style = MaterialTheme.typography.titleLarge)
            if (entries.isEmpty()) Text("No entries in this month.")
            entries.forEach { entry ->
                Text("${entry.entryDate} · ${entry.kind.replace('_', ' ')} · ${formatAmountMinor(entry.amountMinor)}")
                if (entry.note.isNotBlank()) Text(entry.note, color = Apple.colors.secondaryLabel)
            }
        }
    }
}

@Composable
private fun ReportSection(
    title: String,
    lines: List<ReportLine>,
    onSelect: (List<Operation>) -> Unit,
) {
    if (lines.isEmpty()) return
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.titleMedium)
    lines.forEach { line -> ReportRow(line.label, line.amountMinor, line.entries, onSelect) }
}

@Composable
private fun ReportRow(
    title: String,
    amountMinor: Long,
    entries: List<Operation>,
    onSelect: (List<Operation>) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onSelect(entries) }.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title)
        Text(formatAmountMinor(amountMinor))
    }
}
