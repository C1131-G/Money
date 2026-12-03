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
    var writingOff by remember { mutableStateOf<Debt?>(null) }
    var deleting by remember { mutableStateOf<Debt?>(null) }
    val shown = debts.filter { !it.deleted || it.pending }
    Page("Debts and lending", "Borrowed, lent and loans.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add debt") {
        if (debts.isEmpty()) item { InsetGroup { NoteRow("Add money you borrowed, lent or owe on a loan.") } }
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
                        ActionCell("Not coming back", { writingOff = debt })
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
        DebtEditor(null, onDismiss = { creating = false }, onSave = { kind, name, opening, due ->
            submit { repository.phaseTwo.addDebt(ownerId, kind, name, opening, due) }
            creating = false
        })
    }
    editing?.let { debt ->
        DebtEditor(debt, onDismiss = { editing = null }, onSave = { _, name, opening, due ->
            submit { repository.phaseTwo.updateDebt(debt, name, opening, due) }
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
    writingOff?.let { debt ->
        DebtCardEntryEditor(
            ownerId,
            debt,
            null,
            accounts,
            categories,
            null,
            onDismiss = { writingOff = null },
            onSave = { submit { repository.saveOperation(it) } },
            startKind = "debt_writeoff",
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
    onSave: (String, String, Long, String?) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "borrowed") }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(existing?.openingMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "0.00")
    }
    var due by remember(existing?.id) { mutableStateOf(existing?.dueOn ?: "") }
    val openingMinor = parseSignedAmountMinor(opening)
    EditSheet(
        title = if (existing == null) "Add debt or lending" else "Edit details",
        saveEnabled = name.trim().length in 1..80 && openingMinor != null && openingMinor >= 0,
        onDismiss = onDismiss,
        onSave = { onSave(kind, name.trim(), requireNotNull(openingMinor), due.ifBlank { null }) },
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
        if (existing != null) SectionFooter("Change the opening amount only if setup was wrong.")
    }
}
