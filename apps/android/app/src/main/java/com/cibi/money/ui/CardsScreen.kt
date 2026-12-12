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
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.cardAvailable
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardCycleSpending
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardEmis
import com.cibi.money.data.cardOwed
import com.cibi.money.data.emiInstallment
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.parseSignedAmountMinor
import com.cibi.money.data.upcomingPayments
import java.math.BigDecimal
import java.time.LocalDate

private const val DEFAULT_BILL_DAY = 25
private const val DEFAULT_REPAY_DAY = 5

@Composable
fun CardsScreen(
    ownerId: String,
    cards: List<Card>,
    accounts: List<Account>,
    categories: List<Category>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onPay: (Card, Long?) -> Unit,
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Card?>(null) }
    var recording by remember { mutableStateOf<Card?>(null) }
    var deleting by remember { mutableStateOf<Card?>(null) }
    val today = LocalDate.now()
    val shown = cards.filter { !it.deleted || it.pending }
    Page("Credit cards", "What you owe on each card.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add card") {
        if (cards.isEmpty()) item { InsetGroup { NoteRow("Add a card with the amount you owe on it today.") } }
        items(shown, key = { it.id }) { card ->
            val billed = cardBilledAmount(card, operations, today)
            val due = cardDueDate(card, today)
            val overdue = due.isBefore(today)
            InsetGroup {
                ValueRow(
                    card.name,
                    value = formatAmountMinor(cardOwed(card, operations)),
                    detail = "Bill on day ${card.statementDay} · Repay by day ${card.dueDay}",
                    chevron = !card.deleted,
                    onClick = if (card.deleted) null else ({ editing = card }),
                )
                cardAvailable(card, operations)?.let {
                    CellDivider()
                    ValueRow("Available", formatAmountMinor(it), detail = "Limit ${formatAmountMinor(card.limitMinor)}")
                }
                CellDivider()
                ValueRow(
                    "Billed",
                    value = formatAmountMinor(billed),
                    detail = if (billed > 0) "${if (overdue) "Overdue" else "Due"} ${readableDate(due.toString())}" else null,
                    detailColor = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
                )
                CellDivider()
                ValueRow("This cycle", formatAmountMinor(cardCycleSpending(card, operations, today)))
                cardEmis(card, operations, today).forEach { (purchase, billedMonths) ->
                    CellDivider()
                    val name =
                        purchase.note.ifBlank { categories.firstOrNull { it.id == purchase.categoryId }?.name ?: "Purchase" }
                    ValueRow(
                        "EMI · $name",
                        value = "${formatAmountMinor(emiInstallment(purchase.amountMinor, purchase.emiMonths))} a month",
                        detail = "$billedMonths of ${purchase.emiMonths} billed · ${formatAmountMinor(purchase.amountMinor)} total",
                    )
                }
                if (!card.deleted) {
                    // Each EMI and the rest of each bill is paid by itself.
                    upcomingPayments(listOf(card), emptyList(), operations, today).forEach { payment ->
                        CellDivider()
                        PaymentRow(payment, today, onPay = { onPay(card, payment.amountMinor) })
                    }
                    CellDivider()
                    ActionCell("Pay another amount", { onPay(card, null) })
                    CellDivider()
                    ActionCell("Refund or interest", { recording = card })
                }
                SyncRows(
                    card.pending,
                    card.conflict,
                    onKeepMine = { submit { repository.resolveConflict(ownerId, "card", card.id, true) } },
                    onUseCloud = { submit { repository.resolveConflict(ownerId, "card", card.id, false) } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        item { SectionFooter("Card purchases count as spending right away. Paying the card only reduces what you owe.") }
    }
    if (creating) {
        CardEditor(null, onDismiss = { creating = false }, onSave = { name, opening, statement, due, limit ->
            submit { repository.phaseTwo.addCard(ownerId, name, opening, statement, due, limit) }
            creating = false
        })
    }
    editing?.let { card ->
        CardEditor(card, onDismiss = { editing = null }, onSave = { name, opening, statement, due, limit ->
            submit { repository.phaseTwo.updateCard(card, name, opening, statement, due, limit) }
            editing = null
        }, onDelete = {
            editing = null
            deleting = card
        })
    }
    recording?.let { card ->
        DebtCardEntryEditor(ownerId, null, card, accounts, categories, null, onDismiss = { recording = null }, onSave = {
            submit { repository.saveOperation(it) }
        })
    }
    deleting?.let { card ->
        ConfirmDeleteDialog(
            "Delete ${card.name}?",
            "Delete its entries first. Account balances don't change.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.phaseTwo.deleteCard(card) } },
        )
    }
}

@Composable
private fun CardEditor(
    existing: Card?,
    onDismiss: () -> Unit,
    onSave: (String, Long, Int, Int, Long) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(existing?.openingOwedMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "0.00")
    }
    var limit by remember(existing?.id) {
        mutableStateOf(existing?.limitMinor?.takeIf { it > 0 }?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "")
    }
    var statement by remember(existing?.id) { mutableStateOf((existing?.statementDay ?: DEFAULT_BILL_DAY).toString()) }
    var due by remember(existing?.id) { mutableStateOf((existing?.dueDay ?: DEFAULT_REPAY_DAY).toString()) }
    val openingMinor = parseSignedAmountMinor(opening)
    val limitMinor = if (limit.isBlank()) 0L else parseSignedAmountMinor(limit)
    val statementDay = statement.toIntOrNull()
    val dueDay = due.toIntOrNull()
    EditSheet(
        title = if (existing == null) "Add credit card" else "Edit card",
        saveEnabled =
            name.trim().length in 1..80 &&
                statementDay in 1..31 &&
                dueDay in 1..31 &&
                openingMinor != null &&
                openingMinor >= 0 &&
                limitMinor != null &&
                limitMinor >= 0,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                name.trim(),
                requireNotNull(openingMinor),
                requireNotNull(statementDay),
                requireNotNull(dueDay),
                requireNotNull(limitMinor),
            )
        },
        onDelete = onDelete,
    ) {
        SheetField(name, { name = it }, "Card name")
        SheetField(limit, { limit = it }, "Card limit (₹)", KeyboardType.Decimal)
        SheetField(opening, { opening = it }, "Already owed (₹)", KeyboardType.Decimal)
        SheetField(statement, { statement = it }, "Bill day (1–31)", KeyboardType.Number)
        SheetField(due, { due = it }, "Repay by day (1–31)", KeyboardType.Number)
        if (existing != null) SectionFooter("Change the amount already owed only if setup was wrong.")
    }
}
