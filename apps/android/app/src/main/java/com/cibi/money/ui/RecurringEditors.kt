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
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.Operation
import com.cibi.money.data.RecurringTemplate
import com.cibi.money.data.parseAmountMinor
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

internal val recurringKinds =
    listOf(
        "expense" to "Expense / bill",
        "income" to "Income",
        "transfer" to "Transfer",
        "card_purchase" to "Card purchase",
        "card_payment" to "Card payment",
        "debt_payment" to "Debt payment",
        "debt_collection" to "Debt collection",
    )

private fun needsFrom(kind: String) = kind in setOf("expense", "transfer", "card_payment", "debt_payment")

private fun needsTo(kind: String) = kind in setOf("income", "transfer", "debt_collection")

private fun needsCategory(kind: String) = kind in setOf("income", "expense", "card_purchase")

private fun needsCard(kind: String) = kind in setOf("card_purchase", "card_payment")

private fun needsDebt(kind: String) = kind in setOf("debt_payment", "debt_collection")

@Composable
fun RecurringTemplateEditor(
    ownerId: String,
    existing: RecurringTemplate?,
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
    onDismiss: () -> Unit,
    onSave: (RecurringTemplate) -> Unit,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "expense") }
    var cadence by remember(existing?.id) { mutableStateOf(existing?.cadence ?: "monthly") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.amountMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "") }
    var start by remember(existing?.id) { mutableStateOf(existing?.startOn ?: LocalDate.now().toString()) }
    var end by remember(existing?.id) { mutableStateOf(existing?.endOn ?: "") }
    var fromId by remember(existing?.id) { mutableStateOf(existing?.fromAccountId) }
    var toId by remember(existing?.id) { mutableStateOf(existing?.toAccountId) }
    var categoryId by remember(existing?.id) { mutableStateOf(existing?.categoryId) }
    var debtId by remember(existing?.id) { mutableStateOf(existing?.debtId) }
    var cardId by remember(existing?.id) { mutableStateOf(existing?.cardId) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    val startDate = runCatching { LocalDate.parse(start) }.getOrNull()
    val endDate = if (end.isBlank()) null else runCatching { LocalDate.parse(end) }.getOrNull()
    val amountMinor = parseAmountMinor(amount)
    val activeAccounts = accounts.filter { it.archivedAt == null }
    val valid =
        name.trim().length in 1..80 &&
            amountMinor != null &&
            startDate != null &&
            (end.isBlank() || (endDate != null && !endDate.isBefore(startDate))) &&
            note.length <= 500 &&
            (!needsFrom(kind) || activeAccounts.any { it.id == fromId }) &&
            (!needsTo(kind) || activeAccounts.any { it.id == toId }) &&
            (kind != "transfer" || fromId != toId) &&
            (!needsCategory(kind) || categories.any { it.id == categoryId && it.kind == if (kind == "income") "income" else "expense" }) &&
            (!needsCard(kind) || cards.any { it.id == cardId && !it.deleted }) &&
            (!needsDebt(kind) || debts.any { it.id == debtId && !it.deleted && (kind != "debt_collection" || it.kind == "lent") })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New recurring item" else "Edit recurring item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                ChoiceField("Type", kind, recurringKinds) {
                    kind = it
                    fromId = null
                    toId = null
                    categoryId = null
                    debtId = null
                    cardId = null
                }
                ChoiceField(
                    "Repeat",
                    cadence,
                    listOf("daily" to "Daily", "weekly" to "Weekly", "monthly" to "Monthly", "yearly" to "Yearly"),
                ) {
                    cadence =
                        it
                }
                AppleTextField(amount, { amount = it }, label = { Text("Expected amount (INR)") }, singleLine = true)
                if (needsFrom(kind)) ChoiceField("From account", fromId, activeAccounts.map { it.id to it.name }) { fromId = it }
                if (needsTo(kind)) ChoiceField("To account", toId, activeAccounts.map { it.id to it.name }) { toId = it }
                if (needsCategory(kind)) {
                    ChoiceField(
                        "Category",
                        categoryId,
                        categories
                            .filter {
                                it.kind ==
                                    if (kind == "income") "income" else "expense" && it.archivedAt == null
                            }.map { it.id to it.name },
                    ) { categoryId = it }
                }
                if (needsCard(kind)) ChoiceField("Card", cardId, cards.filter { !it.deleted }.map { it.id to it.name }) { cardId = it }
                if (needsDebt(kind)) {
                    ChoiceField(
                        "Debt",
                        debtId,
                        debts
                            .filter {
                                !it.deleted &&
                                    (kind != "debt_collection" || it.kind == "lent")
                            }.map { it.id to it.name },
                    ) { debtId = it }
                }
                AppleTextField(start, { start = it }, label = { Text("First due date YYYY-MM-DD") }, singleLine = true)
                AppleTextField(end, { end = it }, label = { Text("End date (optional)") }, singleLine = true)
                AppleTextField(note, { note = it }, label = { Text("Note") })
                Text(
                    "Each occurrence stays pending until you confirm or skip it. Nothing is counted in advance.",
                    color = Apple.colors.secondaryLabel,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    RecurringTemplate(
                        existing?.id ?: UUID.randomUUID().toString(),
                        ownerId,
                        name.trim(),
                        kind,
                        cadence,
                        start,
                        end.ifBlank {
                            null
                        },
                        requireNotNull(amountMinor),
                        if (needsFrom(kind)) fromId else null,
                        if (needsTo(kind)) toId else null,
                        if (needsCategory(kind)) categoryId else null,
                        if (needsDebt(kind)) debtId else null,
                        if (needsCard(kind)) cardId else null,
                        note.trim(),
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
fun RecurringConfirmEditor(
    initial: Operation,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (Operation) -> Unit,
) {
    var amount by remember(initial.id) { mutableStateOf(BigDecimal.valueOf(initial.amountMinor, 2).toPlainString()) }
    var date by remember(initial.id) { mutableStateOf(initial.entryDate) }
    var fromId by remember(initial.id) { mutableStateOf(initial.fromAccountId) }
    var toId by remember(initial.id) { mutableStateOf(initial.toAccountId) }
    var categoryId by remember(initial.id) { mutableStateOf(initial.categoryId) }
    var note by remember(initial.id) { mutableStateOf(initial.note) }
    val dateValue = runCatching { LocalDate.parse(date) }.getOrNull()
    val amountMinor = parseAmountMinor(amount)
    val valid =
        amountMinor != null &&
            dateValue != null &&
            !dateValue.isAfter(LocalDate.now()) &&
            note.length <= 500 &&
            (!needsFrom(initial.kind) || accounts.any { it.id == fromId && it.openedOn <= date }) &&
            (!needsTo(initial.kind) || accounts.any { it.id == toId && it.openedOn <= date }) &&
            (initial.kind != "transfer" || fromId != toId) &&
            (
                !needsCategory(initial.kind) ||
                    categories.any { it.id == categoryId && it.kind == if (initial.kind == "income") "income" else "expense" }
            )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm actual entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleTextField(amount, { amount = it }, label = { Text("Actual amount (INR)") }, singleLine = true)
                if (needsFrom(initial.kind)) {
                    ChoiceField(
                        "From account",
                        fromId,
                        accounts.filter { it.archivedAt == null }.map {
                            it.id to
                                it.name
                        },
                    ) { fromId = it }
                }
                if (needsTo(initial.kind)) {
                    ChoiceField("To account", toId, accounts.filter { it.archivedAt == null }.map { it.id to it.name }) {
                        toId =
                            it
                    }
                }
                if (needsCategory(initial.kind)) {
                    ChoiceField(
                        "Category",
                        categoryId,
                        categories
                            .filter {
                                it.kind ==
                                    if (initial.kind == "income") "income" else "expense"
                            }.map { it.id to it.name },
                    ) { categoryId = it }
                }
                AppleTextField(date, { date = it }, label = { Text("Actual date YYYY-MM-DD") }, singleLine = true)
                AppleTextField(note, { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    initial.copy(
                        amountMinor = requireNotNull(amountMinor),
                        entryDate = date,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        categoryId = categoryId,
                        note = note.trim(),
                    ),
                )
            }) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
