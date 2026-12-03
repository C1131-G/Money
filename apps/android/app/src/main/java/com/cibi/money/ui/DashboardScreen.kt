@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.LegacyEntry
import com.cibi.money.data.Operation
import com.cibi.money.data.Period
import com.cibi.money.data.balance
import com.cibi.money.data.cardOwed
import com.cibi.money.data.compactAmount
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.invested
import com.cibi.money.data.investmentTypes
import com.cibi.money.data.monthlySpending
import com.cibi.money.data.outstanding
import com.cibi.money.data.spendingByCategory
import com.cibi.money.data.spendingEntries
import com.cibi.money.data.totalIncome
import com.cibi.money.data.totalSpent
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val monthName = DateTimeFormatter.ofPattern("MMM")
private const val SHOWN_ENTRIES = 10

/** The home page: what you have, this month, and what is owed. Everything else is under More details. */
@Composable
fun DashboardScreen(
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
    legacy: List<LegacyEntry>,
    onAdd: () -> Unit,
    onAccounts: () -> Unit,
    onInvestments: () -> Unit,
) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var accountId by rememberSaveable { mutableStateOf("all") }
    var openCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val live = accounts.filter { !it.deleted }
    val open = live.filter { it.archivedAt == null }
    val available = live.sumOf { balance(it, operations) }
    val filtered =
        operations.filter {
            !it.deleted && (accountId == "all" || it.fromAccountId == accountId || it.toAccountId == accountId)
        }
    val inPeriod = filtered.filter { period.includes(it.entryDate, today) }
    val income = totalIncome(inPeriod)
    val spent = totalSpent(inPeriod)
    val byCategory = spendingByCategory(inPeriod)
    val trend = monthlySpending(filtered, today)
    val thisMonth = operations.filter { !it.deleted && Period.MONTH.includes(it.entryDate, today) }
    val youOwe =
        debts.filter { !it.deleted && it.kind != "lent" }.sumOf { outstanding(it, operations) } +
            cards.filter { !it.deleted }.sumOf { cardOwed(it, operations) }
    val owedToYou = debts.filter { !it.deleted && it.kind == "lent" }.sumOf { outstanding(it, operations) }
    val conflicts =
        operations.any { it.conflict } || accounts.any { it.conflict } || debts.any { it.conflict } || cards.any { it.conflict }

    Page("Cmon", "Your money today.") {
        item {
            InsetGroup {
                Column(Modifier.padding(16.dp)) {
                    Text("Available across accounts", style = MaterialTheme.typography.bodyMedium, color = Apple.colors.secondaryLabel)
                    Text(
                        formatAmountMinor(available),
                        style = MaterialTheme.typography.displaySmall,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(onClick = if (live.isEmpty()) onAccounts else onAdd, modifier = Modifier.fillMaxWidth()) {
                Text(if (live.isEmpty()) "Add account" else "Record money movement")
            }
            if (live.isEmpty()) {
                SectionFooter("Add a bank, cash or wallet account with its current balance to start tracking.")
            }
        }
        item {
            SectionHeader("This month")
            InsetGroup {
                ValueRow("Income", formatAmountMinor(totalIncome(thisMonth)))
                CellDivider()
                ValueRow("Spent", formatAmountMinor(totalSpent(thisMonth)))
            }
        }
        item {
            SectionHeader("Overall")
            InsetGroup {
                ValueRow("You owe", formatAmountMinor(youOwe))
                CellDivider()
                ValueRow("Owed to you", formatAmountMinor(owedToYou))
                CellDivider()
                ValueRow("Invested", formatAmountMinor(invested(operations)), chevron = true, onClick = onInvestments)
            }
            Spacer(Modifier.height(16.dp))
            InsetGroup { ActionCell(if (details) "Hide details" else "More details", { details = !details }) }
        }
        if (conflicts || operations.any { it.pending }) {
            item {
                if (conflicts) SectionFooter("Some changes conflict. Open the affected page to choose a version.", color = Apple.colors.red)
                if (operations.any { it.pending }) SectionFooter("Some changes are waiting to sync.")
            }
        }
        if (details) {
            item {
                Spacer(Modifier.height(20.dp))
                SegmentedControl(Period.entries.map { it.label }, period.ordinal, { period = Period.entries[it] })
                Spacer(Modifier.height(8.dp))
                InsetGroup {
                    ChoiceField("Account", accountId, listOf("all" to "All accounts") + live.map { it.id to it.name }) {
                        accountId = it
                    }
                }
            }
            item {
                SectionHeader("In and out")
                InsetGroup {
                    val largest = maxOf(income, spent, 1)
                    BarRow("Income", income, income.toFloat() / largest)
                    BarRow("Spent", spent, spent.toFloat() / largest)
                    CellDivider()
                    ValueRow(if (income >= spent) "Left over" else "Over by", formatAmountMinor(kotlin.math.abs(income - spent)))
                }
            }
            item {
                SectionHeader("Spending by category", trailing = formatAmountMinor(spent))
                InsetGroup {
                    if (byCategory.isEmpty()) NoteRow("No spending in this period.")
                    val largest = byCategory.firstOrNull()?.second ?: 1
                    val total = byCategory.sumOf { it.second }
                    byCategory.forEach { (categoryId, amount) ->
                        val key = categoryId ?: "writeoff"
                        val name = categories.firstOrNull { it.id == categoryId }?.name ?: "Written off"
                        BarRow(
                            name,
                            amount,
                            amount.toFloat() / largest,
                            detail = "${amount * 100 / total}%",
                            onClick = { openCategory = if (openCategory == key) null else key },
                        )
                        Reveal(openCategory == key) {
                            Column {
                                val entries = spendingEntries(inPeriod).filter { it.categoryId == categoryId }
                                entries.take(SHOWN_ENTRIES).forEach { entry ->
                                    CellDivider(start = 32.dp)
                                    ValueRow(
                                        entry.note.ifBlank { entryTitle(entry.kind) },
                                        value = formatAmountMinor(entry.amountMinor),
                                        detail =
                                            readableDate(entry.entryDate) +
                                                if (entry.kind.endsWith("refund")) " · Refund" else "",
                                    )
                                }
                                if (entries.size > SHOWN_ENTRIES) {
                                    NoteRow("${entries.size - SHOWN_ENTRIES} more under Entries.")
                                }
                            }
                        }
                    }
                }
                if (byCategory.isNotEmpty()) SectionFooter("Tap a category to see its entries.")
            }
            item {
                SectionHeader("Last 6 months")
                InsetGroup { MonthColumns(trend.map { it.first.format(monthName) to it.second }) }
            }
            if (open.isNotEmpty()) {
                item {
                    SectionHeader("Accounts")
                    InsetGroup {
                        val largest = maxOf(open.maxOf { balance(it, operations) }, 1)
                        open.forEach { account ->
                            val amount = balance(account, operations)
                            BarRow(account.name, amount, amount.toFloat() / largest)
                        }
                    }
                }
            }
            item {
                val total = invested(operations)
                SectionHeader("Investments by type")
                InsetGroup {
                    investmentTypes.forEach { (type, title) ->
                        val amount = invested(operations, type)
                        BarRow(title, amount, amount.toFloat() / maxOf(total, 1), onClick = onInvestments)
                    }
                }
            }
            if (legacy.isNotEmpty()) {
                item { SectionFooter("${legacy.size} earlier entries are kept as history. They don't change today's opening balances.") }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            NetWorthCard(
                balanceMinor = available,
                investedMinor = invested(operations),
                // Money marked Default is not counted: it is not expected back.
                lentMinor = debts.filter { !it.deleted && it.kind == "lent" && !it.defaulted }.sumOf { outstanding(it, operations) },
                owedMinor = youOwe,
            )
        }
    }
}

/** A labelled amount over a bar showing its size next to the others. */
@Composable
private fun BarRow(
    label: String,
    amountMinor: Long,
    fraction: Float,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val width by animateFloatAsState(fraction.coerceIn(0f, 1f), Apple.settle(), label = "bar")
    CellRow(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel)
                    Spacer(Modifier.width(8.dp))
                }
                Text(formatAmountMinor(amountMinor), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Apple.colors.fill),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(width)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/** One column per month; this month is solid, and it and the highest month show their amount. */
@Composable
private fun MonthColumns(months: List<Pair<String, Long>>) {
    val largest = maxOf(months.maxOf { it.second }, 1)
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        months.forEachIndexed { index, (month, amount) ->
            val current = index == months.lastIndex
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$month ${formatAmountMinor(amount)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (current || amount == largest) compactAmount(amount) else " ",
                    style = MaterialTheme.typography.labelSmall,
                    color = Apple.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.height(96.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .width(24.dp)
                            .height(maxOf(96.dp * (amount.coerceAtLeast(0).toFloat() / largest), 2.dp))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (current) 1f else 0.4f)),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(month, style = MaterialTheme.typography.labelSmall, color = Apple.colors.secondaryLabel)
            }
        }
    }
}
