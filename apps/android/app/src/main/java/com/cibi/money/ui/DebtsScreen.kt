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
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Debt?>(null) }
    var recording by remember { mutableStateOf<Debt?>(null) }
    var deleting by remember { mutableStateOf<Debt?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Debts and lending", style = MaterialTheme.typography.headlineMedium)
            TintedButton(onClick = { creating = true }) { Text("Add") }
        }
        Text("Opening amounts leave your bank and cash balances unchanged.", color = Apple.colors.secondaryLabel)
        if (debts.isEmpty()) Text("Add money you borrowed, lent, or owe on a loan.")
        debts.filter { !it.deleted || it.pending }.forEach { debt ->
            val remaining = outstanding(debt, operations)
            val breakdown = debtBreakdown(debt, operations)
            Text(debt.name + " · " + debt.kind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
            Text("Outstanding ${formatAmountMinor(remaining)}")
            if (debt.kind != "lent") {
                Text("Principal ${formatAmountMinor(breakdown.principalMinor)} · Interest ${formatAmountMinor(breakdown.interestMinor)}")
            }
            debt.dueOn?.let { due ->
                val label = if (remaining > 0 && due < LocalDate.now().toString()) "Overdue" else "Due"
                Text("$label $due", color = if (label == "Overdue") Apple.colors.red else Apple.colors.secondaryLabel)
            }
            if (debt.pending) Text(if (debt.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
            if (!debt.deleted) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { recording = debt }) { Text("Record movement") }
                    TextButton(onClick = { editing = debt }) { Text("Edit details") }
                    TextButton(onClick = { deleting = debt }) { Text("Delete") }
                }
            }
            if (debt.conflict) {
                Row {
                    TextButton(onClick = { submit { repository.resolveConflict(ownerId, "debt", debt.id, true) } }) { Text("Keep mine") }
                    TextButton(onClick = { submit { repository.resolveConflict(ownerId, "debt", debt.id, false) } }) { Text("Use cloud") }
                }
            }
            HorizontalDivider()
        }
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
        })
    }
    recording?.let { debt ->
        DebtCardEntryEditor(ownerId, debt, null, accounts, categories, null, onDismiss = { recording = null }, onSave = {
            submit { repository.saveOperation(it) }
        })
    }
    deleting?.let { debt ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${debt.name}?") },
            text = { Text("Delete its entries first. This does not change account balances.") },
            confirmButton = {
                TextButton(onClick = {
                    submit { repository.phaseTwo.deleteDebt(debt) }
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DebtEditor(
    existing: Debt?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long, String?) -> Unit,
) {
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "borrowed") }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var opening by remember(existing?.id) {
        mutableStateOf(
            existing?.openingMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "0.00",
        )
    }
    var due by remember(existing?.id) { mutableStateOf(existing?.dueOn ?: "") }
    val openingMinor = parseSignedAmountMinor(opening)
    val validDue = due.isBlank() || runCatching { LocalDate.parse(due) }.isSuccess
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add debt or lending" else "Edit details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existing ==
                    null
                ) {
                    ChoiceField("Type", kind, listOf("borrowed" to "Borrowed", "lent" to "Lent", "loan" to "Loan to repay")) {
                        kind =
                            it
                    }
                }
                AppleTextField(name, { name = it }, label = { Text("Person or lender") }, singleLine = true)
                AppleTextField(opening, { opening = it }, label = { Text("Opening outstanding (INR)") }, singleLine = true)
                AppleTextField(due, { due = it }, label = { Text("Due date YYYY-MM-DD (optional)") }, singleLine = true)
                if (existing != null) Text("Correct the opening amount only if setup was wrong.", color = Apple.colors.secondaryLabel)
            }
        },
        confirmButton = {
            TextButton(
                enabled =
                    name.trim().length in 1..80 && validDue && openingMinor != null && openingMinor >= 0,
                onClick = {
                    onSave(kind, name.trim(), requireNotNull(openingMinor), due.ifBlank { null })
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
