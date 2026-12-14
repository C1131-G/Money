@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.EntryMode
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.cardOwed
import com.cibi.money.data.debtBreakdown
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.outstanding
import com.cibi.money.data.parseSignedAmountMinor
import java.math.BigDecimal
import java.time.LocalDate

/** Lending and borrowing: who owes what, with settling up one tap away. */
@Composable
fun DebtsScreen(
    ownerId: String,
    debts: List<Debt>,
    cards: List<Card>,
    accounts: List<Account>,
    categories: List<Category>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onCards: () -> Unit,
    onStart: (EntryStart) -> Unit,
) {
    var lending by rememberSaveable { mutableStateOf(true) }
    var showSettled by rememberSaveable { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Debt?>(null) }
    var recording by remember { mutableStateOf<Debt?>(null) }
    var settling by remember { mutableStateOf<Debt?>(null) }
    var changing by remember { mutableStateOf<Pair<Debt, Operation>?>(null) }
    var removing by remember { mutableStateOf<Operation?>(null) }
    var deleting by remember { mutableStateOf<Debt?>(null) }

    // What is owed on cards is money to pay too.
    val owedOnCards = cards.filter { !it.deleted }.map { it to cardOwed(it, operations) }.filter { it.second > 0 }

    fun owed(lent: Boolean) = debts.filter { !it.deleted && (it.kind == "lent") == lent }.sumOf { outstanding(it, operations) }
    val side = debts.filter { (it.kind == "lent") == lending }
    // Still part of the total to get back; shown so it is clear how much of it is doubtful.
    val defaulted = side.filter { !it.deleted && it.defaulted }.sumOf { outstanding(it, operations) }
    // Nothing left to pay or to get back: it leaves the list, and its history is kept.
    val (settled, open) =
        side
            .filter { !it.deleted || it.pending }
            .sortedByDescending { outstanding(it, operations) }
            .partition { !it.deleted && !it.pending && !it.conflict && outstanding(it, operations) <= 0 }

    Page("Lending", "Money with others, and money you owe.", onAdd = { creating = true }, addDescription = "Add an old balance") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(onClick = {
                    lending = true
                    onStart(EntryStart(EntryMode.LEND))
                }, modifier = Modifier.weight(1f)) { Text("I lent") }
                TintedButton(onClick = {
                    lending = false
                    onStart(EntryStart(EntryMode.BORROW))
                }, modifier = Modifier.weight(1f).height(52.dp)) { Text("I borrowed") }
            }
            Spacer(Modifier.height(12.dp))
            SegmentedControl(
                listOf(
                    "Get back ${formatAmountMinor(owed(true))}",
                    "To pay ${formatAmountMinor(owed(false) + owedOnCards.sumOf { it.second })}",
                ),
                if (lending) 0 else 1,
                { lending = it == 0 },
            )
            if (lending && defaulted > 0) SectionFooter("The total includes ${formatAmountMinor(defaulted)} marked Default.")
            Spacer(Modifier.height(12.dp))
        }
        if (!lending && owedOnCards.isNotEmpty()) {
            item {
                InsetGroup {
                    owedOnCards.forEachIndexed { index, (card, amount) ->
                        if (index > 0) CellDivider()
                        ValueRow(card.name, formatAmountMinor(amount), detail = "Credit card", chevron = true, onClick = onCards)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (open.isEmpty() && (lending || owedOnCards.isEmpty())) {
            item {
                InsetGroup { NoteRow(if (lending) "No money is out with anyone." else "You owe nothing.") }
                Spacer(Modifier.height(12.dp))
            }
        }
        items(if (showSettled) open + settled else open, key = { it.id }) { debt ->
            DebtCard(
                debt,
                accounts,
                cards,
                operations,
                expanded = openId == debt.id,
                onToggle = { openId = if (openId == debt.id) null else debt.id },
                onSettle = { settling = debt },
                onPayment = { changing = debt to it },
                onMovement = { recording = debt },
                onEdit = { editing = debt },
                onDefault = {
                    submit {
                        repository.phaseTwo.updateDebt(debt, debt.name, debt.openingMinor, debt.dueOn, debt.note, !debt.defaulted)
                    }
                },
            ) {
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
        item { SectionFooter("Use + for money already owed before you started tracking. It leaves your balances unchanged.") }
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
    settling?.let { debt ->
        SettleSheet(ownerId, debt, accounts, cards, operations, onDismiss = { settling = null }, onSave = {
            submit { repository.saveOperation(it) }
        })
    }
    recording?.let { debt ->
        DebtCardEntryEditor(ownerId, debt, null, accounts, categories, null, onDismiss = { recording = null }, onSave = {
            submit { repository.saveOperation(it) }
        }, cards = cards)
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
            cards = cards,
        )
    }
    removing?.let { payment ->
        ConfirmDeleteDialog(
            "Delete this entry?",
            "What is still owed changes back.",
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

/** One person: what is left and a Settle button. Tapping the name opens the history. */
@Composable
private fun DebtCard(
    debt: Debt,
    accounts: List<Account>,
    cards: List<Card>,
    operations: List<Operation>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSettle: () -> Unit,
    onPayment: (Operation) -> Unit,
    onMovement: () -> Unit,
    onEdit: () -> Unit,
    onDefault: () -> Unit,
    footer: @Composable () -> Unit,
) {
    val lent = debt.kind == "lent"
    val remaining = outstanding(debt, operations)
    val breakdown = debtBreakdown(debt, operations)
    val overdue = !debt.defaulted && debt.dueOn?.let { remaining > 0 && it < LocalDate.now().toString() } == true
    val history = operations.filter { !it.deleted && it.debtId == debt.id }.sortedByDescending { it.entryDate }
    InsetGroup {
        CellRow(onClick = onToggle) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(debt.name, style = MaterialTheme.typography.titleMedium)
                val detail =
                    listOfNotNull(
                        "Loan".takeIf { debt.kind == "loan" },
                        "Default".takeIf { debt.defaulted },
                        "Settled".takeIf { remaining <= 0 },
                        debt.dueOn?.let { "${if (overdue) "Overdue" else "Due"} ${readableDate(it)}" },
                        if (expanded) "Hide history" else "History",
                    ).joinToString(" · ")
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overdue || debt.defaulted) Apple.colors.red else Apple.colors.secondaryLabel,
                )
            }
            Text(formatAmountMinor(remaining), style = MaterialTheme.typography.titleMedium)
        }

        // Which of your accounts and cards the money left, and where it came in.
        fun names(vararg kinds: String) =
            history
                .filter { it.kind in kinds }
                .mapNotNull { entry ->
                    accounts.firstOrNull { it.id == entry.fromAccountId || it.id == entry.toAccountId }?.name
                        ?: cards.firstOrNull { it.id == entry.cardId }?.name
                }.distinct()
                .joinToString()
        val used =
            listOf(
                (if (lent) "Given from " else "Received in ") to names(if (lent) "lend" else "borrow"),
                (if (lent) "Got back in " else "Paid from ") to names(if (lent) "debt_collection" else "debt_payment"),
            ).filter { it.second.isNotEmpty() }
        if (used.isNotEmpty()) {
            Text(
                used.joinToString(" · ") { it.first + it.second },
                style = MaterialTheme.typography.bodySmall,
                color = Apple.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
            )
        }
        if (!debt.deleted && remaining > 0) {
            TintedButton(onClick = onSettle, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Text(if (lent) "Got money back" else "Pay back")
            }
        }
        Reveal(expanded && !debt.deleted) {
            Column {
                if (breakdown.interestMinor != 0L) {
                    CellDivider()
                    ValueRow("Principal", formatAmountMinor(breakdown.principalMinor))
                    CellDivider()
                    ValueRow("Interest", formatAmountMinor(breakdown.interestMinor))
                }
                if (debt.openingMinor > 0) {
                    CellDivider()
                    ValueRow("Opening amount", formatAmountMinor(debt.openingMinor))
                }
                history.forEach { entry ->
                    val account = accounts.firstOrNull { it.id == entry.fromAccountId || it.id == entry.toAccountId }
                    val repayment = entry.kind == "debt_collection" || entry.kind == "debt_payment"
                    val method = entry.paymentMethod ?: account?.kind
                    CellDivider()
                    ValueRow(
                        debtEntryTitle(entry.kind),
                        value = formatAmountMinor(entry.amountMinor),
                        detail =
                            listOfNotNull(
                                readableDate(entry.entryDate),
                                (account?.name ?: cards.firstOrNull { it.id == entry.cardId }?.name)?.let {
                                    if (entry.toAccountId == null) "From $it" else "Into $it"
                                }
                                    ?: method?.takeIf { repayment }?.let { if (it == "cash") "Cash by hand" else "Bank" },
                                entry.note.ifBlank { null },
                            ).joinToString(" · "),
                        chevron = true,
                        onClick = { onPayment(entry) },
                    )
                }
                if (debt.note.isNotBlank()) {
                    CellDivider()
                    NoteRow(debt.note)
                }
                CellDivider()
                ActionCell(if (lent) "Lend more, interest or write off" else "Borrow more or interest", onMovement)
                if (lent) {
                    CellDivider()
                    ActionCell(if (debt.defaulted) "Remove default mark" else "Mark as default", onDefault)
                }
                CellDivider()
                ActionCell("Edit name, due date or note", onEdit)
            }
        }
        footer()
    }
}

private fun debtEntryTitle(kind: String) =
    when (kind) {
        "lend" -> "Lent"
        "borrow" -> "Borrowed"
        "debt_collection" -> "Got back"
        "debt_payment" -> "Paid back"
        "debt_interest_received" -> "Interest received"
        "debt_interest_charge" -> "Interest charged"
        else -> entryTitle(kind)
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
        title = if (existing == null) "Add an old balance" else "Edit details",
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
