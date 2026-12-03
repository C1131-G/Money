@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.cibi.money.data.outstanding
import com.cibi.money.data.totalIncome
import com.cibi.money.data.totalSpent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
    var tab by remember { mutableStateOf("Home") }
    val submit: (suspend () -> Unit) -> Unit = { action -> submit(scope, onMessage, action) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "Home",
                "Entries",
                "Recurring",
                "Import",
                "Goals",
                "Reports",
                "Debts",
                "Cards",
                "Budgets",
                "Accounts",
                "Categories",
                "Settings",
            ).forEach { title ->
                FilterChip(selected = tab == title, onClick = { tab = title }, label = { Text(title) })
            }
        }
        if (message != null) Text(message, color = Apple.colors.red, modifier = Modifier.padding(horizontal = 24.dp))
        when (tab) {
            "Home" ->
                OverviewScreen(accounts, debts, cards, operations, legacy, onAdd = { tab = "Entries" }, onAccounts = {
                    tab =
                        "Accounts"
                })
            "Entries" -> EntriesScreen(ownerId, accounts, categories, debts, cards, operations, legacy, repository, submit)
            "Recurring" ->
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
                )
            "Import" -> StatementImportScreen(ownerId, accounts, cards, categories, operations, repository, submit)
            "Goals" -> SavingsScreen(ownerId, savingsGoals, savingsEvents, accounts, operations, repository, submit)
            "Reports" -> ReportsScreen(accounts, categories, budgets, debts, cards, operations, onMessage)
            "Debts" -> DebtsScreen(ownerId, debts, accounts, categories, operations, repository, submit)
            "Cards" -> CardsScreen(ownerId, cards, accounts, categories, operations, repository, submit)
            "Budgets" -> BudgetsScreen(ownerId, categories, budgets, operations, repository, submit)
            "Accounts" -> AccountsScreen(ownerId, accounts, operations, repository, submit)
            "Categories" -> CategoriesScreen(ownerId, categories, repository, submit)
            else ->
                SettingsScreen(ownerId, repository, busy, lockEnabled, onSignOut, onLockChanged, onRefresh = {
                    repository.scheduleSync(androidx.work.ExistingWorkPolicy.KEEP)
                    onMessage("Sync requested. Pending changes will upload when connected.")
                })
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
            onMessage(error.message ?: "Could not save the change.")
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
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Cmon", style = MaterialTheme.typography.headlineLarge)
        Text("Available across accounts", color = Apple.colors.secondaryLabel)
        Text(
            formatAmountMinor(
                accounts.sumOf { balance(it, operations) },
            ),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text("Income ${formatAmountMinor(totalIncome(operations))}  ·  Spent ${formatAmountMinor(totalSpent(operations))}")
        Text(
            "You owe ${formatAmountMinor(
                debts.filter { !it.deleted && it.kind != "lent" }.sumOf { outstanding(it, operations) } +
                    cards.filter { !it.deleted }.sumOf { cardOwed(it, operations) },
            )}",
        )
        Text("Owed to you ${formatAmountMinor(debts.filter { !it.deleted && it.kind == "lent" }.sumOf { outstanding(it, operations) })}")
        Spacer(Modifier.height(8.dp))
        if (accounts.isEmpty()) {
            Text("Add a bank, cash, or wallet account with its current balance to start tracking.")
            PrimaryButton(onClick = onAccounts) { Text("Add account") }
        } else {
            PrimaryButton(onClick = onAdd) { Text("Record money movement") }
            accounts.filter { it.archivedAt == null }.forEach { account ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(account.name)
                    Text(formatAmountMinor(balance(account, operations)))
                }
            }
        }
        if (legacy.isNotEmpty()) {
            Text(
                "${legacy.size} earlier entries are preserved as history. They do not change today's opening balances.",
                color = Apple.colors.secondaryLabel,
            )
        }
        if (operations.any { it.pending }) Text("Some changes are waiting to sync.", color = Apple.colors.secondaryLabel)
        if (operations.any { it.conflict } ||
            accounts.any { it.conflict } ||
            debts.any { it.conflict } ||
            cards.any { it.conflict }
        ) {
            Text("Review sync conflicts in the affected tab.", color = Apple.colors.red)
        }
    }
}

@Composable
private fun SettingsScreen(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    lockEnabled: Boolean,
    onSignOut: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("cmon-reminders", Context.MODE_PRIVATE) }
    var reminderDays by remember(ownerId) { mutableStateOf(preferences.getInt("days:$ownerId", 3).toString()) }
    var notificationsAllowed by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val requestNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsAllowed = granted
            if (granted) repository.scheduleReminders()
        }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        TintedButton(onClick = { onLockChanged(!lockEnabled) }) { Text(if (lockEnabled) "Turn off app lock" else "Turn on app lock") }
        Text("When enabled, Cmon asks for your phone lock after five minutes away.", color = Apple.colors.secondaryLabel)
        ChoiceField(
            "Due reminders",
            reminderDays,
            listOf("-1" to "Off", "1" to "1 day and due date", "3" to "3 days and due date", "7" to "7 days and due date"),
        ) { selected ->
            reminderDays = selected
            preferences.edit().putInt("days:$ownerId", selected.toInt()).apply()
            if (selected != "-1" &&
                Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                repository.scheduleReminders()
            }
        }
        if (reminderDays != "-1" && !notificationsAllowed) {
            Text("Allow notifications to receive due reminders.", color = Apple.colors.secondaryLabel)
            TintedButton(onClick = { requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow reminders") }
        }
        TintedButton(onClick = onRefresh) { Text("Sync now") }
        PrimaryButton(onClick = onSignOut, enabled = !busy) { Text("Sign out") }
    }
}
