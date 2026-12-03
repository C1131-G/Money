@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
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
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavingsGoal?>(null) }
    var deleting by remember { mutableStateOf<SavingsGoal?>(null) }
    val listed = goals.filter { !it.deleted || it.conflict }
    var moving by remember { mutableStateOf<SavingsGoal?>(null) }
    Page("Savings goals", "Money set aside inside your accounts.", onBack = onBack, onAdd = { creating = true }) {
        if (listed.isEmpty()) {
            item { InsetGroup { NoteRow("Create a goal, then set money aside from one or more accounts.") } }
        }
        items(listed, key = { it.id }) { goal ->
            InsetGroup {
                ValueRow(
                    goal.name,
                    value = "${formatAmountMinor(savedForGoal(goal.id, events))} of ${formatAmountMinor(goal.targetMinor)}",
                    detail =
                        goalStatus(goal, events, LocalDate.now()) +
                            (goal.targetOn?.let { " · Target ${readableDate(it)}" } ?: "") +
                            when {
                                goal.deleted -> " · Deleted"
                                goal.archived -> " · Archived"
                                else -> ""
                            },
                    chevron = !goal.deleted,
                    onClick = if (goal.deleted) null else ({ editing = goal }),
                )
                CellDivider()
                ActionCell(if (goal.archived) "Release money" else "Set aside or release", { moving = goal })
                CellDivider()
                ActionCell(if (goal.archived) "Restore goal" else "Archive goal", {
                    submit { repository.phaseFour.saveGoal(goal.copy(archived = !goal.archived)) }
                })
                SyncRows(
                    goal.pending,
                    goal.conflict,
                    onKeepMine = { submit { repository.resolveConflict(ownerId, "savings_goal", goal.id, true) } },
                    onUseCloud = { submit { repository.resolveConflict(ownerId, "savings_goal", goal.id, false) } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        val open = accounts.filter { !it.deleted }
        if (open.isNotEmpty()) {
            item {
                SectionHeader("Set aside by account")
                InsetGroup {
                    open.forEachIndexed { index, account ->
                        val available = unearmarked(account, operations, events)
                        if (index > 0) CellDivider()
                        ValueRow(
                            account.name,
                            value = formatAmountMinor(earmarkedInAccount(account.id, events)),
                            detail =
                                if (available < 0) {
                                    "Over by ${formatAmountMinor(-available)}. Release some from a goal."
                                } else {
                                    "${formatAmountMinor(available)} free"
                                },
                            detailColor = if (available < 0) Apple.colors.red else Apple.colors.secondaryLabel,
                        )
                    }
                }
            }
        }
        if (events.isNotEmpty()) {
            item { SectionHeader("History") }
            items(events, key = { it.id }) { event ->
                val goal = goals.firstOrNull { it.id == event.goalId }?.name ?: "Goal"
                val account = accounts.firstOrNull { it.id == event.accountId }?.name ?: "Account"
                InsetGroup {
                    ValueRow(
                        "$goal · $account",
                        value = formatAmountMinor(event.amountMinor),
                        detail = readableDate(event.entryDate) + if (event.note.isNotBlank()) " · ${event.note}" else "",
                    )
                    SyncRows(
                        event.pending,
                        event.conflict,
                        onKeepMine = null,
                        onUseCloud = { submit { repository.resolveConflict(ownerId, "savings_event", event.id, false) } },
                        useCloudLabel = "Use cloud, then correct",
                    )
                }
                Spacer(Modifier.height(8.dp))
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
        }, onDelete = {
            editing = null
            deleting = goal
        })
    }
    deleting?.let { goal ->
        ConfirmDeleteDialog(
            "Delete ${goal.name}?",
            "Release any money set aside first. Account balances don't change, and history stays.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.deletion.goal(goal) } },
        )
    }
    moving?.let { goal ->
        SavingsMovementEditor(goal, accounts, operations, events, onDismiss = { moving = null }, onSave = { account, amount, date, note ->
            submit { repository.phaseFour.recordSavings(goal, account, amount, date, note) }
            moving = null
        })
    }
}
