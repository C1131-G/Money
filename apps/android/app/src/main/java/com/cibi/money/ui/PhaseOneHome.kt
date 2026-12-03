@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Debt
import com.cibi.money.data.LegacyEntry
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.balance
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.invested
import com.cibi.money.data.outstanding
import com.cibi.money.data.totalIncome
import com.cibi.money.data.totalSpent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pages reached from the Money tab, in the groups they are listed under. */
private val moneySections =
    listOf(
        "Where it is" to listOf("Accounts", "Investments", "Credit cards", "Debts and lending"),
        "Plan ahead" to listOf("Budgets", "Savings goals", "Recurring bills"),
        "Records" to listOf("Reports", "Import statement", "Categories"),
    )

@Composable
fun PhaseOneHome(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    message: String?,
    lockEnabled: Boolean,
    onSignOut: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onMessage: (String?) -> Unit,
) {
    val accounts by remember(ownerId) { repository.accounts(ownerId) }.collectAsState(emptyList())
    val categories by remember(ownerId) { repository.categories(ownerId) }.collectAsState(emptyList())
    val budgets by remember(ownerId) { repository.budgets(ownerId) }.collectAsState(emptyList())
    val debts by remember(ownerId) { repository.phaseTwo.debts(ownerId) }.collectAsState(emptyList())
    val cards by remember(ownerId) { repository.phaseTwo.cards(ownerId) }.collectAsState(emptyList())
    val operations by remember(ownerId) { repository.operations(ownerId) }.collectAsState(emptyList())
    val legacy by remember(ownerId) { repository.legacyEntries(ownerId) }.collectAsState(emptyList())
    val recurringTemplates by remember(ownerId) { repository.phaseFour.templates(ownerId) }.collectAsState(emptyList())
    val recurringDecisions by remember(ownerId) { repository.phaseFour.decisions(ownerId) }.collectAsState(emptyList())
    val savingsGoals by remember(ownerId) { repository.phaseFour.goals(ownerId) }.collectAsState(emptyList())
    val savingsEvents by remember(ownerId) { repository.phaseFour.events(ownerId) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    val stateHolder = rememberSaveableStateHolder()
    val submit: (suspend () -> Unit) -> Unit = { action -> submit(scope, onMessage, action) }
    val tabs = listOf("Home", "Entries", "Money", "Settings")
    val icons =
        listOf(
            Icons.Rounded.Home,
            Icons.AutoMirrored.Rounded.ReceiptLong,
            Icons.Rounded.AccountBalanceWallet,
            Icons.Rounded.Settings,
        )
    val back = { section = null }
    BackHandler(enabled = tab != 0 || section != null) {
        if (tab == 2 && section != null) section = null else tab = 0
    }
    Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            CompositionLocalProvider(LocalBottomBarInset provides 84.dp, LocalPageMessage provides message) {
                stateHolder.SaveableStateProvider("$tab:${if (tab == 2) section else null}") {
                    when (tab) {
                        0 ->
                            OverviewScreen(accounts, debts, cards, operations, legacy, onAdd = { tab = 1 }, onAccounts = {
                                tab = 2
                                section = "Accounts"
                            }, onInvestments = {
                                tab = 2
                                section = "Investments"
                            })
                        1 -> EntriesScreen(ownerId, accounts, categories, debts, cards, operations, legacy, repository, submit)
                        2 ->
                            when (section) {
                                "Accounts" -> AccountsScreen(ownerId, accounts, operations, repository, submit, back)
                                "Credit cards" -> CardsScreen(ownerId, cards, accounts, categories, operations, repository, submit, back)
                                "Debts and lending" ->
                                    DebtsScreen(ownerId, debts, accounts, categories, operations, repository, submit, back)
                                "Investments" -> InvestmentsScreen(ownerId, accounts, operations, repository, submit, back)
                                "Budgets" -> BudgetsScreen(ownerId, categories, budgets, operations, repository, submit, back)
                                "Savings goals" ->
                                    SavingsScreen(
                                        ownerId,
                                        savingsGoals,
                                        savingsEvents,
                                        accounts,
                                        operations,
                                        repository,
                                        submit,
                                        back,
                                    )
                                "Recurring bills" ->
                                    RecurringScreen(
                                        ownerId,
                                        recurringTemplates,
                                        recurringDecisions,
                                        accounts,
                                        categories,
                                        debts,
                                        cards,
                                        repository,
                                        submit,
                                        back,
                                    )
                                "Reports" ->
                                    ReportsScreen(accounts, categories, budgets, debts, cards, operations, onMessage, back)
                                "Import statement" ->
                                    StatementImportScreen(ownerId, accounts, cards, categories, operations, repository, submit, back)
                                "Categories" -> CategoriesScreen(ownerId, categories, repository, submit, back)
                                else -> MoneyHub(onOpen = { section = it })
                            }
                        else -> SettingsScreen(ownerId, repository, busy, lockEnabled, onSignOut, onLockChanged, onMessage)
                    }
                }
            }
            GlassTabBar(
                titles = tabs,
                icons = icons,
                selected = tab,
                onSelect = {
                    // Tapping the open Money tab again returns to its list.
                    if (it == tab) section = null
                    tab = it
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth(),
            )
        }
    }
}

private fun submit(
    scope: CoroutineScope,
    onMessage: (String?) -> Unit,
    action: suspend () -> Unit,
) {
    scope.launch {
        try {
            action()
            onMessage(null)
        } catch (error: Exception) {
            onMessage(error.message ?: "Couldn't save the change. Try again.")
        }
    }
}

@Composable
private fun MoneyHub(onOpen: (String) -> Unit) {
    Page("Money", "Accounts, plans and records.") {
        moneySections.forEach { (title, pages) ->
            item {
                SectionHeader(title)
                InsetGroup {
                    pages.forEachIndexed { index, page ->
                        if (index > 0) CellDivider()
                        ValueRow(page, chevron = true, onClick = { onOpen(page) })
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewScreen(
    accounts: List<Account>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
    legacy: List<LegacyEntry>,
    onAdd: () -> Unit,
    onAccounts: () -> Unit,
    onInvestments: () -> Unit,
) {
    val youOwe =
        debts.filter { !it.deleted && it.kind != "lent" }.sumOf { outstanding(it, operations) } +
            cards.filter { !it.deleted }.sumOf { cardOwed(it, operations) }
    val owedToYou = debts.filter { !it.deleted && it.kind == "lent" }.sumOf { outstanding(it, operations) }
    val open = accounts.filter { it.archivedAt == null }
    val noAccounts = accounts.all { it.deleted }
    val conflicts =
        operations.any { it.conflict } || accounts.any { it.conflict } || debts.any { it.conflict } || cards.any { it.conflict }
    Page("Cmon", "Your money today.") {
        item {
            InsetGroup {
                Column(Modifier.padding(16.dp)) {
                    Text("Available across accounts", style = MaterialTheme.typography.bodyMedium, color = Apple.colors.secondaryLabel)
                    Text(
                        formatAmountMinor(accounts.filter { !it.deleted }.sumOf { balance(it, operations) }),
                        style = MaterialTheme.typography.displaySmall,
                    )
                }
                CellDivider()
                ValueRow("Income", formatAmountMinor(totalIncome(operations)))
                CellDivider()
                ValueRow("Spent", formatAmountMinor(totalSpent(operations)))
                CellDivider()
                ValueRow("You owe", formatAmountMinor(youOwe))
                CellDivider()
                ValueRow("Owed to you", formatAmountMinor(owedToYou))
                CellDivider()
                ValueRow("Invested", formatAmountMinor(invested(operations)), chevron = true, onClick = onInvestments)
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            PrimaryButton(onClick = if (noAccounts) onAccounts else onAdd, modifier = Modifier.fillMaxWidth()) {
                Text(if (noAccounts) "Add account" else "Record money movement")
            }
            if (noAccounts) {
                SectionFooter("Add a bank, cash or wallet account with its current balance to start tracking.")
            }
        }
        if (open.isNotEmpty()) {
            item {
                SectionHeader("Accounts")
                InsetGroup {
                    open.forEachIndexed { index, account ->
                        if (index > 0) CellDivider()
                        ValueRow(account.name, formatAmountMinor(balance(account, operations)))
                    }
                }
            }
        }
        item {
            if (conflicts) SectionFooter("Some changes conflict. Open the affected page to choose a version.", color = Apple.colors.red)
            if (operations.any { it.pending }) SectionFooter("Some changes are waiting to sync.")
            if (legacy.isNotEmpty()) {
                SectionFooter("${legacy.size} earlier entries are kept as history. They don't change today's opening balances.")
            }
        }
    }
}
