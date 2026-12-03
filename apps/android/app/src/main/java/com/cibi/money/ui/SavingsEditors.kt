@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.cibi.money.data.Operation
import com.cibi.money.data.SavingsEvent
import com.cibi.money.data.SavingsGoal
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.unearmarked
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@Composable
fun SavingsGoalEditor(
    existing: SavingsGoal?,
    ownerId: String,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.targetMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.targetOn ?: "") }
    val target = parseAmountMinor(amount)
    val validDate =
        date.isBlank() ||
            runCatching {
                !LocalDate
                    .parse(
                        date,
                    ).isBefore(LocalDate.parse(existing?.createdOn ?: LocalDate.now().toString()))
            }.getOrDefault(false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New savings goal" else "Edit savings goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleTextField(name, { name = it }, label = { Text("Goal name") }, singleLine = true)
                AppleTextField(amount, { amount = it }, label = { Text("Target (INR)") }, singleLine = true)
                AppleTextField(date, { date = it }, label = { Text("Target date YYYY-MM-DD (optional)") }, singleLine = true)
                Text("Earmarks show money set aside inside your accounts; they do not transfer it.", color = Apple.colors.secondaryLabel)
            }
        },
        confirmButton = {
            TextButton(enabled = name.trim().length in 1..80 && target != null && validDate, onClick = {
                onSave(
                    SavingsGoal(
                        existing?.id ?: UUID.randomUUID().toString(),
                        ownerId,
                        name.trim(),
                        requireNotNull(target),
                        existing?.createdOn ?: LocalDate.now().toString(),
                        date.ifBlank { null },
                        existing?.archived ?: false,
                        existing?.revision ?: 1,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SavingsMovementEditor(
    goal: SavingsGoal,
    accounts: List<Account>,
    operations: List<Operation>,
    events: List<SavingsEvent>,
    onDismiss: () -> Unit,
    onSave: (Account, Long, String, String) -> Unit,
) {
    var kind by remember(goal.id) { mutableStateOf(if (goal.archived) "withdraw" else "add") }
    var accountId by remember(goal.id) { mutableStateOf<String?>(null) }
    var amount by remember(goal.id) { mutableStateOf("") }
    var date by remember(goal.id) { mutableStateOf(LocalDate.now().toString()) }
    var note by remember(goal.id) { mutableStateOf("") }
    val selected = accounts.firstOrNull { it.id == accountId }
    val minor = parseAmountMinor(amount)
    val available = selected?.let { unearmarked(it, operations, events) } ?: 0L
    val savedHere = events.filter { it.goalId == goal.id && it.accountId == accountId }.sumOf { it.amountMinor }
    val day = runCatching { LocalDate.parse(date) }.getOrNull()
    val valid =
        selected != null &&
            minor != null &&
            day != null &&
            !day.isAfter(LocalDate.now()) &&
            date >= selected.openedOn &&
            note.length <= 500 &&
            (if (kind == "add") minor <= available else minor <= savedHere)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update ${goal.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceField(
                    "Action",
                    kind,
                    if (goal.archived) {
                        listOf("withdraw" to "Release earmark")
                    } else {
                        listOf(
                            "add" to "Set aside",
                            "withdraw" to "Release earmark",
                        )
                    },
                ) { kind = it }
                ChoiceField("Account", accountId, accounts.filter { it.archivedAt == null }.map { it.id to it.name }) { accountId = it }
                AppleTextField(amount, { amount = it }, label = { Text("Amount (INR)") }, singleLine = true)
                Text(
                    if (kind ==
                        "add"
                    ) {
                        "Available to earmark: ${com.cibi.money.data.formatAmountMinor(available)}"
                    } else {
                        "Set aside here: ${com.cibi.money.data.formatAmountMinor(savedHere)}"
                    },
                )
                AppleTextField(date, { date = it }, label = { Text("Date YYYY-MM-DD") }, singleLine = true)
                AppleTextField(note, { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    requireNotNull(selected),
                    if (kind ==
                        "add"
                    ) {
                        requireNotNull(minor)
                    } else {
                        -requireNotNull(minor)
                    },
                    date,
                    note.trim(),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
