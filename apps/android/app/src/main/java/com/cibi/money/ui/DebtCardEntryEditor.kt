@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
                )
            else -> listOf("borrow" to "Borrow more", "debt_payment" to "Repay", "debt_interest_charge" to "Interest charge")
        }
    var kind by remember(existing?.id, debt?.id, card?.id) { mutableStateOf(existing?.kind ?: kinds.first().first) }
    var amount by remember(existing?.id) { mutableStateOf(existing?.let { BigDecimal.valueOf(it.amountMinor, 2).toPlainString() } ?: "") }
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New ${debt?.name ?: card?.name} entry" else "Edit entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceField("Type", kind, kinds) {
                    kind = it
                    accountId = null
                    categoryId = null
                }
                AppleTextField(
                    amount,
                    { amount = it },
                    label = { Text("Amount (INR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (accountNeeded) {
                    val options = accounts.filter { it.archivedAt == null || it.id == accountId }.map { it.id to it.name }
                    ChoiceField(if (fromAccount) "From account" else "To account", accountId, options) { accountId = it }
                }
                if (categoryNeeded) {
                    val options =
                        categories.filter { it.kind == categoryKind && (it.archivedAt == null || it.id == categoryId) }.map {
                            it.id to
                                it.name
                        }
                    ChoiceField("Category", categoryId, options) { categoryId = it }
                }
                AppleTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                AppleTextField(note, { note = it }, label = { Text("Note") })
                if (parsedDate == null ||
                    parsedDate.isAfter(LocalDate.now())
                ) {
                    Text("Enter a valid date up to today.", color = Apple.colors.red)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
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
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
