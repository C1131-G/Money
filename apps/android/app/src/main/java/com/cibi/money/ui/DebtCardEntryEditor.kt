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
import com.cibi.money.data.NEW_CASH_ACCOUNT
import com.cibi.money.data.Operation
import com.cibi.money.data.cardChoice
import com.cibi.money.data.chosenCardId
import com.cibi.money.data.parseAmountMinor
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Composable
fun DebtCardEntryEditor(
    ownerId: String,
    debt: Debt?,
    card: Card?,
    accounts: List<Account>,
    categories: List<Category>,
    existing: Operation?,
    onDismiss: () -> Unit,
    onSave: (Operation) -> Unit,
    onDelete: (() -> Unit)? = null,
    /** Cards that money can be lent with. */
    cards: List<Card> = emptyList(),
    extra: @Composable () -> Unit = {},
) {
    val kinds =
        when {
            debt?.kind == "lent" ->
                listOf(
                    "lend" to "Lend more",
                    "debt_collection" to "Receive repayment",
                    "debt_interest_received" to "Receive interest",
                    "debt_writeoff" to "Write off as loss",
                )
            debt != null -> listOf("borrow" to "Borrow more", "debt_payment" to "Repay", "debt_interest_charge" to "Interest charge")
            else ->
                listOf(
                    "card_purchase" to "Purchase",
                    "card_refund" to "Refund",
                    "card_payment" to "Payment",
                    "card_interest" to "Interest charge",
                )
        }
    var kind by remember(existing?.id, debt?.id, card?.id) { mutableStateOf(existing?.kind ?: kinds.first().first) }
    var amount by remember(existing?.id) {
        mutableStateOf(existing?.let { BigDecimal.valueOf(it.amountMinor, 2).toPlainString() } ?: "")
    }
    var accountId by remember(existing?.id) {
        mutableStateOf(existing?.fromAccountId ?: existing?.toAccountId ?: existing?.cardId?.takeIf { debt != null }?.let(::cardChoice))
    }
    var categoryId by remember(existing?.id) { mutableStateOf(existing?.categoryId) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    // A repayment, either way, is marked cash or bank and need not move any of your balances.
    var inCash by remember(existing?.id) {
        val account = accounts.firstOrNull { it.id == existing?.fromAccountId || it.id == existing?.toAccountId }
        mutableStateOf(existing?.paymentMethod?.let { it == "cash" } ?: account?.let { it.kind == "cash" })
    }
    var changesBalance by remember(existing?.id) {
        mutableStateOf(existing == null || existing.fromAccountId != null || existing.toAccountId != null)
    }
    val fromAccount = kind in setOf("lend", "debt_payment", "card_payment")
    val toAccount = kind in setOf("borrow", "debt_collection", "debt_interest_received")
    val repayment = kind == "debt_payment" || kind == "debt_collection"
    // Money lent or paid back with a card moves no account.
    val paidByCard = accountId?.chosenCardId().takeIf { kind == "lend" || kind == "debt_payment" }
    val usesAccount = paidByCard == null && (fromAccount || toAccount) && (!repayment || changesBalance)
    val categoryNeeded = kind in setOf("card_purchase", "card_refund", "card_interest", "debt_interest_charge", "debt_interest_received")
    val categoryKind = if (kind == "debt_interest_received") "income" else "expense"
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val amountMinor = parseAmountMinor(amount)
    val chosenAccount = accounts.firstOrNull { it.id == accountId }
    val openAccounts = accounts.filter { it.archivedAt == null || it.id == accountId }
    val cashAccounts = openAccounts.filter { it.kind == "cash" }
    val choices = if (repayment) openAccounts.filter { (it.kind == "cash") == (inCash == true) } else openAccounts
    val noCashAccount = usesAccount && repayment && inCash == true && cashAccounts.isEmpty()
    val newCash = noCashAccount && kind == "debt_collection"
    val pickAccount = (usesAccount && (!repayment || inCash == false || cashAccounts.size > 1)) || (kind == "lend")
    val startsLater = usesAccount && chosenAccount != null && chosenAccount.openedOn > date
    val openedOn = debt?.openedOn ?: card?.openedOn ?: "9999-12-31"
    val valid =
        amountMinor != null &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            // A repayment that moves no balance may be older than the record of the debt.
            (parsedDate.toString() >= openedOn || (repayment && !usesAccount)) &&
            (!usesAccount || newCash || (chosenAccount != null && !startsLater)) &&
            (!repayment || paidByCard != null || inCash != null) &&
            (!categoryNeeded || categories.any { it.id == categoryId && it.kind == categoryKind }) &&
            note.length <= 500
    EditSheet(
        title = if (existing == null) "New ${debt?.name ?: card?.name} entry" else "Edit entry",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            onSave(
                Operation(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = kind,
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = if (fromAccount && usesAccount) accountId else null,
                    toAccountId =
                        when {
                            !toAccount || !usesAccount -> null
                            newCash -> NEW_CASH_ACCOUNT
                            else -> accountId
                        },
                    categoryId = if (categoryNeeded) categoryId else null,
                    paymentMethod =
                        if (!repayment || paidByCard != null) {
                            null
                        } else if (inCash == true) {
                            "cash"
                        } else {
                            "bank_transfer"
                        },
                    note = note.trim(),
                    entryDate = date,
                    createdAt = existing?.createdAt ?: Instant.now().toString(),
                    debtId = debt?.id,
                    cardId = if (debt == null) card?.id else paidByCard,
                ),
            )
            onDismiss()
        },
    ) {
        SheetField(amount, { amount = it }, "Amount (₹)", KeyboardType.Decimal)
        if (repayment && paidByCard == null) {
            SegmentedControl(
                listOf("Cash by hand", "Bank"),
                inCash?.let { if (it) 0 else 1 },
                onSelect = { index ->
                    inCash = index == 0
                    accountId = if (index == 0) cashAccounts.singleOrNull()?.id else null
                },
            )
        }
        InsetGroup {
            ChoiceField("Type", kind, kinds) {
                kind = it
                accountId = null
                categoryId = null
                inCash = null
            }
            if (repayment && paidByCard == null) {
                CellDivider()
                ToggleRow("Change my balance", changesBalance) {
                    changesBalance = it
                    accountId = if (it && inCash == true) cashAccounts.singleOrNull()?.id else null
                }
            }
            if (pickAccount) {
                val lendingCards = cards.filter { kind == "lend" && !it.deleted }.map { cardChoice(it.id) to it.name }
                val options = choices.map { it.id to it.name } + lendingCards
                CellDivider()
                ChoiceField(if (fromAccount) "From account" else "To account", accountId, options) { accountId = it }
            }
            if (categoryNeeded) {
                val options =
                    categories
                        .filter { it.kind == categoryKind && (it.archivedAt == null || it.id == categoryId) }
                        .map { it.id to it.name }
                CellDivider()
                ChoiceField("Category", categoryId, options) { categoryId = it }
            }
            CellDivider()
            DateField("Date", date, { date = it })
        }
        SheetField(note, { note = it }, if (repayment) "Who handed it over, or a note" else "Note", singleLine = false)
        if (kind == "debt_writeoff") {
            SectionFooter("Counts as a loss on this date. No account balance changes. Delete the entry to undo.")
        }
        if (newCash) SectionFooter("A Cash account is made to hold this money.")
        if (noCashAccount && !newCash) SectionFooter("You have no Cash account. Turn off Change my balance, or choose Bank.")
        if (startsLater) {
            SectionFooter("${chosenAccount?.name} starts on ${readableDate(chosenAccount?.openedOn.orEmpty())}. Choose that date or later.")
        }
        if (parsedDate == null || parsedDate.isAfter(LocalDate.now())) {
            SectionFooter("Choose a date up to today.", color = Apple.colors.red)
        }
        extra()
    }
}
