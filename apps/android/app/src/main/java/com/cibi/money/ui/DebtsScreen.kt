@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
    var lending by rememberSaveable { mutableStateOf(false) }
    var showSettled by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Debt?>(null) }
    var recording by remember { mutableStateOf<Debt?>(null) }
    // A movement opened from its own button, with the type and the full amount filled in.
    var settling by remember { mutableStateOf<Pair<Debt, String>?>(null) }
    var changing by remember { mutableStateOf<Pair<Debt, Operation>?>(null) }
    var removing by remember { mutableStateOf<Operation?>(null) }
    var deleting by remember { mutableStateOf<Debt?>(null) }
    val side = debts.filter { (it.kind == "lent") == lending }
    val live = side.filter { !it.deleted }
    // Nothing left to pay or to get back: it leaves the list, and its history is kept.
    val (settled, open) =
        side
            .filter { !it.deleted || it.pending }
            .sortedWith(compareBy<Debt> { it.kind }.thenByDescending { outstanding(it, operations) })
            .partition { !it.deleted && !it.pending && !it.conflict && outstanding(it, operations) <= 0 }

    fun total(rows: List<Debt>) = formatAmountMinor(rows.sumOf { outstanding(it, operations) })
    Page("Debts and lending", "What you owe and what is owed to you.", onBack = onBack, onAdd = {
        creating = true
    }, addDescription = "Add debt") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoicePill("Borrowed", !lending, onClick = { lending = false })
                ChoicePill("Lent", lending, onClick = { lending = true })
            }
            Spacer(Modifier.height(12.dp))
            InsetGroup {
                if (lending) {
                    ValueRow("Still out", total(live))
                    CellDivider()
                    ValueRow("Default, not coming back", total(live.filter { it.defaulted }))
                    CellDivider()
                    ValueRow("Expected back", total(live.filter { !it.defaulted }))
                } else {
                    ValueRow("From people", total(live.filter { it.kind == "borrowed" }))
                    CellDivider()
                    ValueRow("Loans", total(live.filter { it.kind == "loan" }))
                    CellDivider()
                    ValueRow("You owe in all", total(live))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (open.isEmpty()) {
            item {
                InsetGroup { NoteRow(if (lending) "No money is out with anyone." else "You owe nothing.") }
                Spacer(Modifier.height(12.dp))
            }
        }
        items(if (showSettled) open + settled else open, key = { it.id }) { debt ->
            val remaining = outstanding(debt, operations)
            val breakdown = debtBreakdown(debt, operations)
            val overdue = !debt.defaulted && debt.dueOn?.let { remaining > 0 && it < LocalDate.now().toString() } == true
            val own = operations.filter { !it.deleted && it.debtId == debt.id }
            val payments =
                own
                    .filter { it.kind == if (debt.kind == "lent") "debt_collection" else "debt_payment" }
                    .sortedBy { it.entryDate }
            InsetGroup {
                ValueRow(
                    debt.name,
                    value = formatAmountMinor(remaining),
                    detail =
                        listOfNotNull(
                            debt.kind.replaceFirstChar { it.uppercase() },
                            "Default".takeIf { debt.defaulted },
                            "Settled".takeIf { remaining <= 0 },
                            debt.dueOn?.let { "${if (overdue) "Overdue" else "Due"} ${readableDate(it)}" },
                        ).joinToString(" · "),
                    detailColor = if (overdue || debt.defaulted) Apple.colors.red else Apple.colors.secondaryLabel,
                    chevron = !debt.deleted,
                    onClick = if (debt.deleted) null else ({ editing = debt }),
                )
                if (breakdown.interestMinor != 0L) {
                    CellDivider()
                    ValueRow("Principal", formatAmountMinor(breakdown.principalMinor))
                    CellDivider()
                    ValueRow("Interest", formatAmountMinor(breakdown.interestMinor))
                }
                if (payments.isNotEmpty()) {
                    val added = own.filter { it.kind == "borrow" || it.kind == "lend" }.sumOf { it.amountMinor }
                    CellDivider()
                    ValueRow("Total", formatAmountMinor(debt.openingMinor + added))
                    CellDivider()
                    ValueRow(
                        if (debt.kind == "lent") "Returned" else "Paid",
                        formatAmountMinor(payments.sumOf { it.amountMinor }),
                    )
                    payments.forEach { payment ->
                        val account = accounts.firstOrNull { it.id == payment.fromAccountId || it.id == payment.toAccountId }
                        val method = payment.paymentMethod ?: account?.kind
                        CellDivider()
                        ValueRow(
                            readableDate(payment.entryDate),
                            value = formatAmountMinor(payment.amountMinor),
                            detail =
                                listOfNotNull(
                                    method?.let { if (it == "cash") "Cash by hand" else "Bank" },
                                    payment.note.ifBlank { null },
                                ).joinToString(" · "),
                            chevron = !debt.deleted,
                            onClick = if (debt.deleted) null else ({ changing = debt to payment }),
                        )
                    }
                }
                val lost = own.filter { it.kind == "debt_writeoff" }
                if (lost.isNotEmpty()) {
                    CellDivider()
                    ValueRow("Written off", formatAmountMinor(lost.sumOf { it.amountMinor }))
                }
                if (debt.note.isNotBlank()) {
                    CellDivider()
                    NoteRow(debt.note)
                }
                if (!debt.deleted) {
                    if (remaining > 0) {
                        CellDivider()
                        val kind = if (debt.kind == "lent") "debt_collection" else "debt_payment"
                        ActionCell(if (debt.kind == "lent") "Money returned" else "Pay back", { settling = debt to kind })
                    }
                    CellDivider()
                    ActionCell("Record movement", { recording = debt })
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
        if (settled.isNotEmpty()) {
            item {
                InsetGroup {
                    ActionCell(if (showSettled) "Hide settled" else "Show settled (${settled.size})", { showSettled = !showSettled })
                }
            }
        }
        item { SectionFooter("Opening amounts leave your bank and cash balances unchanged.") }
    }
    if (creating) {
        DebtEditor(
            null,
            startKind = if (lending) "lent" else "borrowed",
            onDismiss = { creating = false },
            onSave = { kind, name, opening, due, note, defaulted ->
                submit { repository.phaseTwo.addDebt(ownerId, kind, name, opening, due, note, defaulted) }
                lending = kind == "lent"
                creating = false
            },
        )
    }
    editing?.let { debt ->
        DebtEditor(
            debt,
            startKind = debt.kind,
            onDismiss = { editing = null },
            onSave = { _, name, opening, due, note, defaulted ->
                submit { repository.phaseTwo.updateDebt(debt, name, opening, due, note, defaulted) }
                editing = null
            },
            onDelete = {
                editing = null
                deleting = debt
            },
        )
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
    changing?.let { (debt, payment) ->
        DebtCardEntryEditor(
            ownerId,
            debt,
            null,
            accounts,
            categories,
            payment,
            onDismiss = { changing = null },
            onSave = { submit { repository.saveOperation(it) } },
            onDelete = {
                changing = null
                removing = payment
            },
        )
    }
    removing?.let { payment ->
        ConfirmDeleteDialog(
            "Delete this payment?",
            "The amount goes back to what is still owed.",
            onDismiss = { removing = null },
            onConfirm = { submit { repository.deleteOperation(payment) } },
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
    startKind: String,
    onDismiss: () -> Unit,
    onSave: (String, String, Long, String?, String, Boolean) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var kind by remember(existing?.id) { mutableStateOf(startKind) }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(existing?.openingMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "")
    }
    var due by remember(existing?.id) { mutableStateOf(existing?.dueOn ?: "") }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var defaulted by remember(existing?.id) { mutableStateOf(existing?.defaulted ?: false) }
    val openingMinor = parseSignedAmountMinor(opening)
    EditSheet(
        title = if (existing == null) "Add debt or lending" else "Edit details",
        saveEnabled =
            name.trim().length in 1..80 &&
                openingMinor != null &&
                // A new record needs an amount, or it would be settled the moment it was saved.
                openingMinor >= (if (existing == null) 1 else 0) &&
                note.length <= 1000,
        onDismiss = onDismiss,
        onSave = { onSave(kind, name.trim(), requireNotNull(openingMinor), due.ifBlank { null }, note, defaulted) },
        onDelete = onDelete,
    ) {
        SheetField(name, { name = it }, "Person or lender")
        SheetField(opening, { opening = it }, "Amount still owed (₹)", KeyboardType.Decimal)
        InsetGroup {
            if (existing == null) {
                ChoiceField("Type", kind, listOf("borrowed" to "Borrowed", "lent" to "Lent", "loan" to "Loan to repay")) { kind = it }
                CellDivider()
            }
            DateField("Due date", due, { due = it }, clearable = true)
            if (kind == "lent") {
                CellDivider()
                ToggleRow("Default, not coming back", defaulted) { defaulted = it }
            }
        }
        SheetField(note, { note = it }, "Note", singleLine = false)
        if (existing != null) SectionFooter("Change the opening amount only if setup was wrong.")
    }
}
