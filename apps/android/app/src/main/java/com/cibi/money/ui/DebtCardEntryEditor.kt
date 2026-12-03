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
    startKind: String? = null,
    startAmountMinor: Long? = null,
) {
    val kinds =
        when {
            card != null ->
                listOf(
                    "card_purchase" to "Purchase",
                    "card_refund" to "Refund",
                    "card_payment" to "Payment",
                    "card_interest" to "Interest charge",
                )
            debt?.kind == "lent" ->
                listOf(
                    "lend" to "Lend more",
                    "debt_collection" to "Receive repayment",
                    "debt_interest_received" to "Receive interest",
                    "debt_writeoff" to "Not coming back",
                )
            else -> listOf("borrow" to "Borrow more", "debt_payment" to "Repay", "debt_interest_charge" to "Interest charge")
        }
    var kind by remember(existing?.id, debt?.id, card?.id) { mutableStateOf(existing?.kind ?: startKind ?: kinds.first().first) }
    var amount by remember(existing?.id) {
        val minor = existing?.amountMinor ?: startAmountMinor
        mutableStateOf(minor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "")
    }
    var accountId by remember(existing?.id) { mutableStateOf(existing?.fromAccountId ?: existing?.toAccountId) }
    var categoryId by remember(existing?.id) { mutableStateOf(existing?.categoryId) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    val fromAccount = kind in setOf("lend", "debt_payment", "card_payment")
    val toAccount = kind in setOf("borrow", "debt_collection", "debt_interest_received")
    val accountNeeded = fromAccount || toAccount
    val categoryNeeded = kind in setOf("card_purchase", "card_refund", "card_interest", "debt_interest_charge", "debt_interest_received")
    val categoryKind = if (kind == "debt_interest_received") "income" else "expense"
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val amountMinor = parseAmountMinor(amount)
    val chosenAccount = accounts.firstOrNull { it.id == accountId }
    val valid =
        amountMinor != null &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            parsedDate.toString() >= (debt?.openedOn ?: card?.openedOn ?: "9999-12-31") &&
            (!accountNeeded || (chosenAccount != null && chosenAccount.openedOn <= date)) &&
            (!categoryNeeded || categories.any { it.id == categoryId && it.kind == categoryKind }) &&
            note.length <= 500
    EditSheet(
        title = if (existing == null) "New ${debt?.name ?: card?.name} entry" else "Edit entry",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                Operation(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = kind,
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = if (fromAccount) accountId else null,
                    toAccountId = if (toAccount) accountId else null,
                    categoryId = if (categoryNeeded) categoryId else null,
                    paymentMethod = null,
                    note = note.trim(),
                    entryDate = date,
                    createdAt = existing?.createdAt ?: Instant.now().toString(),
                    debtId = debt?.id,
                    cardId = card?.id,
                ),
            )
            onDismiss()
        },
    ) {
        SheetField(amount, { amount = it }, "Amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            ChoiceField("Type", kind, kinds) {
                kind = it
                accountId = null
                categoryId = null
            }
            if (accountNeeded) {
                val options = accounts.filter { it.archivedAt == null || it.id == accountId }.map { it.id to it.name }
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
        SheetField(note, { note = it }, "Note", singleLine = false)
        if (kind == "debt_writeoff") {
            SectionFooter("Counts as a loss on this date. No account balance changes. Delete the entry to undo.")
        }
        if (parsedDate == null || parsedDate.isAfter(LocalDate.now())) {
            SectionFooter("Choose a date up to today.", color = Apple.colors.red)
        }
    }
}
