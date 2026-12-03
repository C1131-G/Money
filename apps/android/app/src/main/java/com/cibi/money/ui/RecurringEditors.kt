@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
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
    onDelete: (() -> Unit)? = null,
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
    val categoryKind = if (kind == "income") "income" else "expense"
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
            (!needsCategory(kind) || categories.any { it.id == categoryId && it.kind == categoryKind }) &&
            (!needsCard(kind) || cards.any { it.id == cardId && !it.deleted }) &&
            (!needsDebt(kind) || debts.any { it.id == debtId && !it.deleted && (kind != "debt_collection" || it.kind == "lent") })
    EditSheet(
        title = if (existing == null) "New recurring item" else "Edit recurring item",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            onSave(
                RecurringTemplate(
                    existing?.id ?: UUID.randomUUID().toString(),
                    ownerId,
                    name.trim(),
                    kind,
                    cadence,
                    start,
                    end.ifBlank { null },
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
        },
    ) {
        SheetField(name, { name = it }, "Name")
        SheetField(amount, { amount = it }, "Expected amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            ChoiceField("Type", kind, recurringKinds) {
                kind = it
                fromId = null
                toId = null
                categoryId = null
                debtId = null
                cardId = null
            }
            CellDivider()
            ChoiceField(
                "Repeat",
                cadence,
                listOf("daily" to "Daily", "weekly" to "Weekly", "monthly" to "Monthly", "yearly" to "Yearly"),
            ) { cadence = it }
            if (needsFrom(kind)) {
                CellDivider()
                ChoiceField("From account", fromId, activeAccounts.map { it.id to it.name }) { fromId = it }
            }
            if (needsTo(kind)) {
                CellDivider()
                ChoiceField("To account", toId, activeAccounts.map { it.id to it.name }) { toId = it }
            }
            if (needsCategory(kind)) {
                CellDivider()
                ChoiceField(
                    "Category",
                    categoryId,
                    categories.filter { it.kind == categoryKind && it.archivedAt == null }.map { it.id to it.name },
                ) { categoryId = it }
            }
            if (needsCard(kind)) {
                CellDivider()
                ChoiceField("Card", cardId, cards.filter { !it.deleted }.map { it.id to it.name }) { cardId = it }
            }
            if (needsDebt(kind)) {
                CellDivider()
                ChoiceField(
                    "Debt",
                    debtId,
                    debts.filter { !it.deleted && (kind != "debt_collection" || it.kind == "lent") }.map { it.id to it.name },
                ) { debtId = it }
            }
        }
        InsetGroup {
            DateField("First due date", start, { start = it })
            CellDivider()
            DateField("End date", end, { end = it }, clearable = true)
        }
        SheetField(note, { note = it }, "Note", singleLine = false)
        SectionFooter("Each date stays pending until you confirm or skip it. Nothing is counted in advance.")
    }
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
    val categoryKind = if (initial.kind == "income") "income" else "expense"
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
                    categories.any { it.id == categoryId && it.kind == categoryKind }
            )
    EditSheet(
        title = "Confirm entry",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onSave = {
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
        },
    ) {
        SheetField(amount, { amount = it }, "Actual amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            DateField("Actual date", date, { date = it })
            if (needsFrom(initial.kind)) {
                CellDivider()
                ChoiceField("From account", fromId, accounts.filter { it.archivedAt == null }.map { it.id to it.name }) { fromId = it }
            }
            if (needsTo(initial.kind)) {
                CellDivider()
                ChoiceField("To account", toId, accounts.filter { it.archivedAt == null }.map { it.id to it.name }) { toId = it }
            }
            if (needsCategory(initial.kind)) {
                CellDivider()
                ChoiceField(
                    "Category",
                    categoryId,
                    categories.filter { it.kind == categoryKind && !it.deleted }.map { it.id to it.name },
                ) { categoryId = it }
            }
        }
        SheetField(note, { note = it }, "Note", singleLine = false)
    }
}
