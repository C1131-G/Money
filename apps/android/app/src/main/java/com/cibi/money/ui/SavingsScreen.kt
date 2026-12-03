@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.SavingsEvent
import com.cibi.money.data.SavingsGoal
import com.cibi.money.data.earmarkedInAccount
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.goalStatus
import com.cibi.money.data.savedForGoal
import com.cibi.money.data.unearmarked
import java.time.LocalDate

@Composable
fun SavingsScreen(
    ownerId: String,
    goals: List<SavingsGoal>,
    events: List<SavingsEvent>,
    accounts: List<Account>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavingsGoal?>(null) }
    var moving by remember { mutableStateOf<SavingsGoal?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Savings goals", style = MaterialTheme.typography.headlineMedium)
                TintedButton(onClick = { creating = true }) { Text("Add") }
            }
            Text(
                "Set money aside within bank, cash, or wallet accounts without changing their balances.",
                color = Apple.colors.secondaryLabel,
            )
        }
        if (goals.isEmpty()) item { Text("Create a goal, then set aside money from one or more accounts.") }
        items(goals, key = { it.id }) { goal ->
            Column {
                val saved = savedForGoal(goal.id, events)
                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                Text("${formatAmountMinor(saved)} of ${formatAmountMinor(goal.targetMinor)}")
                Text(
                    "${goalStatus(
                        goal,
                        events,
                        LocalDate.now(),
                    )}${goal.targetOn?.let { " · Target $it" } ?: ""}${if (goal.archived) " · Archived" else ""}",
                    color = Apple.colors.secondaryLabel,
                )
                if (goal.pending) Text(if (goal.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
                if (!goal.archived) {
                    Row {
                        TextButton(onClick = { moving = goal }) { Text("Set aside / release") }
                        TextButton(onClick = { editing = goal }) { Text("Edit") }
                        TextButton(onClick = { submit { repository.phaseFour.saveGoal(goal.copy(archived = true)) } }) { Text("Archive") }
                    }
                } else {
                    Row {
                        TextButton(onClick = { moving = goal }) { Text("Release earmark") }
                        TextButton(onClick = { submit { repository.phaseFour.saveGoal(goal.copy(archived = false)) } }) { Text("Restore") }
                    }
                }
                if (goal.conflict) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "savings_goal", goal.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "savings_goal", goal.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
                HorizontalDivider()
            }
        }
        item { Text("Account earmarks", style = MaterialTheme.typography.titleMedium) }
        items(accounts, key = { it.id }) { account ->
            val earmarked = earmarkedInAccount(account.id, events)
            val available = unearmarked(account, operations, events)
            Column {
                Text("${account.name} · Set aside ${formatAmountMinor(earmarked)}")
                Text(
                    if (available <
                        0
                    ) {
                        "Over-allocated by ${formatAmountMinor(-available)} — adjust your goals"
                    } else {
                        "Unearmarked ${formatAmountMinor(available)}"
                    },
                    color =
                        if (available <
                            0
                        ) {
                            Apple.colors.red
                        } else {
                            Apple.colors.secondaryLabel
                        },
                )
            }
        }
        item { Text("History", style = MaterialTheme.typography.titleMedium) }
        items(events, key = { it.id }) { event ->
            val goal = goals.firstOrNull { it.id == event.goalId }?.name ?: "Goal"
            val account = accounts.firstOrNull { it.id == event.accountId }?.name ?: "Account"
            Column {
                Text("${event.entryDate} · $goal · $account · ${formatAmountMinor(event.amountMinor)}")
                if (event.note.isNotBlank()) Text(event.note, color = Apple.colors.secondaryLabel)
                if (event.pending) Text(if (event.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
                if (event.conflict) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "savings_event", event.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "savings_event", event.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
            }
        }
    }
    if (creating) {
        SavingsGoalEditor(null, ownerId, onDismiss = { creating = false }, onSave = {
            submit { repository.phaseFour.saveGoal(it) }
            creating = false
        })
    }
    editing?.let { goal ->
        SavingsGoalEditor(goal, ownerId, onDismiss = { editing = null }, onSave = {
            submit { repository.phaseFour.saveGoal(it) }
            editing = null
        })
    }
    moving?.let { goal ->
        SavingsMovementEditor(goal, accounts, operations, events, onDismiss = { moving = null }, onSave = { account, amount, date, note ->
            submit { repository.phaseFour.recordSavings(goal, account, amount, date, note) }
            moving = null
        })
    }
}
