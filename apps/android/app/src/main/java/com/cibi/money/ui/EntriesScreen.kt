@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.cibi.money.data.LegacyEntry
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.formatAmountMinor

@Composable
fun EntriesScreen(
    ownerId: String,
    accounts: List<Account>,
    categories: List<Category>,
    operations: List<Operation>,
    legacy: List<LegacyEntry>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var editing by remember { mutableStateOf<Operation?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Operation?>(null) }
    var search by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("all") }
    var accountId by remember { mutableStateOf("all") }
    var categoryId by remember { mutableStateOf("all") }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    val accountNames = accounts.associate { it.id to it.name }
    val categoryNames = categories.associate { it.id to it.name }
    val filtered =
        operations.filter { operation ->
            !operation.deleted &&
                (kind == "all" || operation.kind == kind) &&
                (accountId == "all" || operation.fromAccountId == accountId || operation.toAccountId == accountId) &&
                (categoryId == "all" || operation.categoryId == categoryId) &&
                (fromDate.isBlank() || operation.entryDate >= fromDate) &&
                (toDate.isBlank() || operation.entryDate <= toDate) &&
                (
                    search.isBlank() ||
                        listOfNotNull(
                            operation.note,
                            operation.fromAccountId?.let(accountNames::get),
                            operation.toAccountId?.let(accountNames::get),
                            operation.categoryId?.let(categoryNames::get),
                        ).any { it.contains(search, ignoreCase = true) }
                )
        }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Entries", style = MaterialTheme.typography.headlineMedium)
                    TintedButton(
                        onClick = { adding = true },
                        enabled = accounts.any { it.archivedAt == null } && categories.any { it.archivedAt == null },
                    ) { Text("Add") }
                }
                AppleTextField(search, {
                    search = it
                }, label = { Text("Search note, account, category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChoiceField(
                    "Type",
                    kind,
                    listOf(
                        "all" to "All",
                        "expense" to "Expense",
                        "income" to "Income",
                        "refund" to "Refund",
                        "transfer" to "Transfer",
                        "adjustment_in" to "Adjustment in",
                        "adjustment_out" to "Adjustment out",
                    ),
                ) { kind = it }
                ChoiceField("Account", accountId, listOf("all" to "All accounts") + accounts.map { it.id to it.name }) { accountId = it }
                ChoiceField("Category", categoryId, listOf("all" to "All categories") + categories.map { it.id to it.name }) {
                    categoryId =
                        it
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppleTextField(
                        fromDate,
                        { fromDate = it },
                        label = { Text("From YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    AppleTextField(
                        toDate,
                        { toDate = it },
                        label = { Text("To YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        items(filtered, key = { it.id }) { operation ->
            Column(Modifier.fillMaxWidth().clickable { editing = operation }.padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        operation.kind.replace('_', ' ').replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(formatAmountMinor(operation.amountMinor))
                }
                Text(
                    operation.entryDate + " · " +
                        listOfNotNull(
                            operation.fromAccountId?.let(accountNames::get),
                            operation.toAccountId?.let(accountNames::get),
                        ).joinToString(" → "),
                )
                operation.categoryId?.let(categoryNames::get)?.let { Text(it, color = Apple.colors.secondaryLabel) }
                if (operation.note.isNotBlank()) Text(operation.note)
                if (operation.pending) {
                    Text(
                        if (operation.conflict) "Sync conflict" else "Pending sync",
                        color = if (operation.conflict) Apple.colors.red else Apple.colors.secondaryLabel,
                    )
                }
                if (operation.conflict) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "operation", operation.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "operation", operation.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
                TextButton(onClick = { deleting = operation }) { Text("Delete") }
                HorizontalDivider()
            }
        }
        if (legacy.isNotEmpty() && kind == "all" && search.isBlank()) {
            item { Text("Earlier history", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp)) }
            items(legacy, key = { "legacy-${it.id}" }) { entry ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("${entry.entryDate} · ${entry.kind} · ${formatAmountMinor(entry.amountMinor)}")
                    if (entry.note.isNotBlank()) Text(entry.note)
                    Text("History only · outside opening balances", color = Apple.colors.secondaryLabel)
                }
            }
        }
    }
    if (adding || editing != null) {
        EntryEditor(ownerId, accounts, categories, editing, onDismiss = {
            adding = false
            editing = null
        }, onSave = { submit { repository.saveOperation(it) } })
    }
    deleting?.let { operation ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete entry?") },
            text = { Text("This removes it from balances and spending totals.") },
            confirmButton = {
                TextButton(onClick = {
                    submit { repository.deleteOperation(operation) }
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
