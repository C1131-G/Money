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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.debtBreakdown
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.outstanding
import com.cibi.money.data.parseSignedAmountMinor
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun DebtsScreen(
    ownerId: String,
    debts: List<Debt>,
    accounts: List<Account>,
    categories: List<Category>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Debt?>(null) }
    var recording by remember { mutableStateOf<Debt?>(null) }
    // A movement opened from its own button, with the type and the full amount filled in.
    var settling by remember { mutableStateOf<Pair<Debt, String>?>(null) }
    var deleting by remember { mutableStateOf<Debt?>(null) }
    val order = listOf("borrowed", "loan", "lent")
    val shown =
        debts
            .filter { !it.deleted || it.pending }
            .sortedWith(compareBy<Debt> { order.indexOf(it.kind) }.thenByDescending { outstanding(it, operations) })
    val totals = order.associateWith { kind -> debts.filter { !it.deleted && it.kind == kind }.sumOf { outstanding(it, operations) } }
    Page("Debts and lending", "Borrowed, lent and loans.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add debt") {
        if (debts.isEmpty()) {
            item { InsetGroup { NoteRow("Add money you borrowed, lent or owe on a loan.") } }
        } else {
            item {
                InsetGroup {
                    ValueRow("Borrowed", formatAmountMinor(totals.getValue("borrowed")))
                    CellDivider()
                    ValueRow("Loans", formatAmountMinor(totals.getValue("loan")))
                    CellDivider()
                    ValueRow("Owed to you", formatAmountMinor(totals.getValue("lent")))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        items(shown, key = { it.id }) { debt ->
            val remaining = outstanding(debt, operations)
            val breakdown = debtBreakdown(debt, operations)
            val overdue = debt.dueOn?.let { remaining > 0 && it < LocalDate.now().toString() } == true
            val due = debt.dueOn?.let { " · ${if (overdue) "Overdue" else "Due"} ${readableDate(it)}" }.orEmpty()
            InsetGroup {
                ValueRow(
                    debt.name,
                    value = formatAmountMinor(remaining),
                    detail = debt.kind.replaceFirstChar { it.uppercase() } + due,
                    detailColor = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
                    chevron = !debt.deleted,
                    onClick = if (debt.deleted) null else ({ editing = debt }),
                )
                if (debt.kind != "lent") {
                    CellDivider()
                    ValueRow("Principal", formatAmountMinor(breakdown.principalMinor))
                    CellDivider()
                    ValueRow("Interest", formatAmountMinor(breakdown.interestMinor))
                }
                if (debt.note.isNotBlank()) {
                    CellDivider()
                    NoteRow(debt.note)
                }
                val returns = operations.filter { !it.deleted && it.debtId == debt.id && it.kind == "debt_collection" }
                if (returns.isNotEmpty()) {
                    val (cash, bank) = returns.partition { entry -> accounts.any { it.id == entry.toAccountId && it.kind == "cash" } }
                    CellDivider()
                    ValueRow(
                        "Returned",
                        formatAmountMinor(returns.sumOf { it.amountMinor }),
                        detail =
                            listOf("Cash" to cash, "Bank" to bank)
                                .filter { it.second.isNotEmpty() }
                                .joinToString(" · ") { (label, rows) -> "$label ${formatAmountMinor(rows.sumOf { it.amountMinor })}" },
                    )
                }
                val lost = operations.filter { !it.deleted && it.debtId == debt.id && it.kind == "debt_writeoff" }
                if (lost.isNotEmpty()) {
                    CellDivider()
                    ValueRow(
                        "Not coming back",
                        formatAmountMinor(lost.sumOf { it.amountMinor }),
                        detail =
                            lost
                                .map { it.note }
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                                .ifBlank { null },
                    )
                }
                if (!debt.deleted) {
                    CellDivider()
                    ActionCell("Record movement", { recording = debt })
                    if (debt.kind == "lent" && remaining > 0) {
                        CellDivider()
                        ActionCell("Money returned", { settling = debt to "debt_collection" })
                        CellDivider()
                        ActionCell("Not coming back", { settling = debt to "debt_writeoff" })
                    }
                }
                SyncRows(
                    debt.pending,
                    debt.conflict,
                    onKeepMine = { submit { repository.resolveConflict(ownerId, "debt", debt.id, true) } },
                    onUseCloud = { submit { repository.resolveConflict(ownerId, "debt", debt.id, false) } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        item { SectionFooter("Opening amounts leave your bank and cash balances unchanged.") }
    }
    if (creating) {
        DebtEditor(null, onDismiss = { creating = false }, onSave = { kind, name, opening, due, note ->
            submit { repository.phaseTwo.addDebt(ownerId, kind, name, opening, due, note) }
            creating = false
        })
    }
    editing?.let { debt ->
        DebtEditor(debt, onDismiss = { editing = null }, onSave = { _, name, opening, due, note ->
            submit { repository.phaseTwo.updateDebt(debt, name, opening, due, note) }
            editing = null
        }, onDelete = {
            editing = null
            deleting = debt
        })
    }
    recording?.let { debt ->
        DebtCardEntryEditor(ownerId, debt, null, accounts, categories, null, onDismiss = { recording = null }, onSave = {
            submit { repository.saveOperation(it) }
        })
    }
    settling?.let { (debt, kind) ->
        DebtCardEntryEditor(
            ownerId,
            debt,
            null,
            accounts,
            categories,
            null,
            onDismiss = { settling = null },
            onSave = { submit { repository.saveOperation(it) } },
            startKind = kind,
            startAmountMinor = outstanding(debt, operations),
        )
    }
    deleting?.let { debt ->
        ConfirmDeleteDialog(
            "Delete ${debt.name}?",
            "Delete its entries first. Account balances don't change.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.phaseTwo.deleteDebt(debt) } },
        )
    }
}

@Composable
private fun DebtEditor(
    existing: Debt?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long, String?, String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "borrowed") }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(existing?.openingMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "0.00")
    }
    var due by remember(existing?.id) { mutableStateOf(existing?.dueOn ?: "") }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    val openingMinor = parseSignedAmountMinor(opening)
    EditSheet(
        title = if (existing == null) "Add debt or lending" else "Edit details",
        saveEnabled = name.trim().length in 1..80 && openingMinor != null && openingMinor >= 0 && note.length <= 1000,
        onDismiss = onDismiss,
        onSave = { onSave(kind, name.trim(), requireNotNull(openingMinor), due.ifBlank { null }, note) },
        onDelete = onDelete,
    ) {
        SheetField(name, { name = it }, "Person or lender")
        SheetField(opening, { opening = it }, "Opening outstanding (₹)", KeyboardType.Decimal)
        InsetGroup {
            if (existing == null) {
                ChoiceField("Type", kind, listOf("borrowed" to "Borrowed", "lent" to "Lent", "loan" to "Loan to repay")) { kind = it }
                CellDivider()
            }
            DateField("Due date", due, { due = it }, clearable = true)
        }
        SheetField(note, { note = it }, "Note", singleLine = false)
        if (existing != null) SectionFooter("Change the opening amount only if setup was wrong.")
    }
}
