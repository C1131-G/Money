@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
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
    onDelete: (() -> Unit)? = null,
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
    EditSheet(
        title = if (existing == null) "New savings goal" else "Edit savings goal",
        saveEnabled = name.trim().length in 1..80 && target != null && validDate,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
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
        },
    ) {
        SheetField(name, { name = it }, "Goal name")
        SheetField(amount, { amount = it }, "Target (₹)", KeyboardType.Decimal)
        InsetGroup { DateField("Target date", date, { date = it }, clearable = true) }
        if (!validDate) SectionFooter("Choose a date on or after the goal's start.", color = Apple.colors.red)
        SectionFooter("Money set aside stays in your accounts; nothing is transferred.")
    }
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
    EditSheet(
        title = "Update ${goal.name}",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                requireNotNull(selected),
                if (kind == "add") requireNotNull(minor) else -requireNotNull(minor),
                date,
                note.trim(),
            )
        },
    ) {
        SheetField(amount, { amount = it }, "Amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            ChoiceField(
                "Action",
                kind,
                if (goal.archived) {
                    listOf("withdraw" to "Release")
                } else {
                    listOf("add" to "Set aside", "withdraw" to "Release")
                },
            ) { kind = it }
            CellDivider()
            ChoiceField("Account", accountId, accounts.filter { it.archivedAt == null }.map { it.id to it.name }) { accountId = it }
            CellDivider()
            DateField("Date", date, { date = it })
        }
        SectionFooter(
            if (kind == "add") {
                "Available to set aside: ${com.cibi.money.data.formatAmountMinor(available)}"
            } else {
                "Set aside here: ${com.cibi.money.data.formatAmountMinor(savedHere)}"
            },
        )
        SheetField(note, { note = it }, "Note", singleLine = false)
    }
}
