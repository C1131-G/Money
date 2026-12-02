@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardCycleSpending
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.parseSignedAmountMinor
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun CardsScreen(
    ownerId: String,
    cards: List<Card>,
    accounts: List<Account>,
    categories: List<Category>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Card?>(null) }
    var recording by remember { mutableStateOf<Card?>(null) }
    var deleting by remember { mutableStateOf<Card?>(null) }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Credit cards", style = MaterialTheme.typography.headlineMedium)
            TintedButton(onClick = { creating = true }) { Text("Add") }
        }
        Text("Card purchases count as spending now. Paying the card only reduces what you owe.", color = Apple.colors.secondaryLabel)
        if (cards.isEmpty()) Text("Add a card with the amount already owed today.")
        cards.filter { !it.deleted || it.pending }.forEach { card ->
            val owed = cardOwed(card, operations)
            val billed = cardBilledAmount(card, operations, today)
            val due = cardDueDate(card, today)
            Text(card.name, style = MaterialTheme.typography.titleMedium)
            Text("Owed ${formatAmountMinor(owed)} · Billed ${formatAmountMinor(billed)}")
            Text("This cycle ${formatAmountMinor(cardCycleSpending(card, operations, today))}")
            if (billed >
                0
            ) {
                Text(
                    "${if (due.isBefore(today)) "Overdue" else "Due"} $due",
                    color = if (due.isBefore(today)) Apple.colors.red else Apple.colors.secondaryLabel,
                )
            }
            Text("Statement day ${card.statementDay} · Payment day ${card.dueDay}", color = Apple.colors.secondaryLabel)
            if (card.pending) Text(if (card.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
            if (!card.deleted) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { recording = card }) { Text("Record movement") }
                    TextButton(onClick = { editing = card }) { Text("Edit details") }
                    TextButton(onClick = { deleting = card }) { Text("Delete") }
                }
            }
            if (card.conflict) {
                Row {
                    TextButton(onClick = { submit { repository.resolveConflict(ownerId, "card", card.id, true) } }) { Text("Keep mine") }
                    TextButton(onClick = { submit { repository.resolveConflict(ownerId, "card", card.id, false) } }) { Text("Use cloud") }
                }
            }
            HorizontalDivider()
        }
    }
    if (creating) {
        CardEditor(null, onDismiss = { creating = false }, onSave = { name, opening, statement, due ->
            submit { repository.phaseTwo.addCard(ownerId, name, opening, statement, due) }
            creating = false
        })
    }
    editing?.let { card ->
        CardEditor(card, onDismiss = { editing = null }, onSave = { name, opening, statement, due ->
            submit { repository.phaseTwo.updateCard(card, name, opening, statement, due) }
            editing = null
        })
    }
    recording?.let { card ->
        DebtCardEntryEditor(ownerId, null, card, accounts, categories, null, onDismiss = { recording = null }, onSave = {
            submit { repository.saveOperation(it) }
        })
    }
    deleting?.let { card ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${card.name}?") },
            text = { Text("Delete its entries first. This does not change account balances.") },
            confirmButton = {
                TextButton(onClick = {
                    submit { repository.phaseTwo.deleteCard(card) }
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CardEditor(
    existing: Card?,
    onDismiss: () -> Unit,
    onSave: (String, Long, Int, Int) -> Unit,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(
            existing?.openingOwedMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "0.00",
        )
    }
    var statement by remember(existing?.id) { mutableStateOf((existing?.statementDay ?: 5).toString()) }
    var due by remember(existing?.id) { mutableStateOf((existing?.dueDay ?: 25).toString()) }
    val openingMinor = parseSignedAmountMinor(opening)
    val statementDay = statement.toIntOrNull()
    val dueDay = due.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add credit card" else "Edit card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleTextField(name, { name = it }, label = { Text("Card name") }, singleLine = true)
                AppleTextField(opening, { opening = it }, label = { Text("Opening owed (INR)") }, singleLine = true)
                AppleTextField(statement, { statement = it }, label = { Text("Statement day (1–31)") }, singleLine = true)
                AppleTextField(due, { due = it }, label = { Text("Payment due day (1–31)") }, singleLine = true)
                if (existing !=
                    null
                ) {
                    Text("Correct the opening amount only if setup was wrong.", color = Apple.colors.secondaryLabel)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled =
                    name.trim().length in 1..80 &&
                        statementDay in 1..31 &&
                        dueDay in 1..31 &&
                        openingMinor != null &&
                        openingMinor >= 0,
                onClick = { onSave(name.trim(), requireNotNull(openingMinor), requireNotNull(statementDay), requireNotNull(dueDay)) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
