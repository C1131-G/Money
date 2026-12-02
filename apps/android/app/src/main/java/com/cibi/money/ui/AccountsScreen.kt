@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.balance
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.parseSignedAmountMinor

@Composable
fun AccountsScreen(
    ownerId: String,
    accounts: List<Account>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Account?>(null) }
    var reconciling by remember { mutableStateOf<Account?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Accounts", style = MaterialTheme.typography.headlineMedium)
            TintedButton(onClick = { creating = true }) { Text("Add") }
        }
        if (accounts.isEmpty()) Text("Create a bank, cash, or wallet account. Enter its actual balance today.")
        accounts.forEach { account ->
            Text(account.name + " · " + account.kind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
            Text(formatAmountMinor(balance(account, operations)))
            if (account.archivedAt != null) Text("Archived", color = Apple.colors.secondaryLabel)
            if (account.pending) {
                Text(
                    if (account.conflict) "Sync conflict" else "Pending sync",
                    color = if (account.conflict) Apple.colors.red else Apple.colors.secondaryLabel,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { editing = account }) { Text("Edit") }
                if (account.archivedAt == null) TextButton(onClick = { reconciling = account }) { Text("Reconcile") }
            }
            if (account.conflict) {
                Row {
                    TextButton(
                        onClick = { submit { repository.resolveConflict(ownerId, "account", account.id, true) } },
                    ) { Text("Keep mine") }
                    TextButton(
                        onClick = { submit { repository.resolveConflict(ownerId, "account", account.id, false) } },
                    ) { Text("Use cloud") }
                }
            }
        }
    }
    if (creating) {
        AccountEditor(null, onDismiss = { creating = false }, onSave = { name, kind, amount ->
            submit { repository.addAccount(ownerId, name, kind, amount) }
        })
    }
    editing?.let { account ->
        AccountEditor(account, onDismiss = { editing = null }, onSave = { name, _, _ ->
            submit { repository.updateAccount(account, name, account.archivedAt != null) }
        }, onArchive = {
            submit { repository.updateAccount(account, account.name, account.archivedAt == null) }
            editing = null
        })
    }
    reconciling?.let { account ->
        ReconcileDialog(account, balance(account, operations), onDismiss = { reconciling = null }, onSave = { actual, reason ->
            submit { repository.reconcile(ownerId, account.id, actual, reason) }
        })
    }
}

@Composable
private fun AccountEditor(
    existing: Account?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit,
    onArchive: (() -> Unit)? = null,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "bank") }
    var opening by remember(existing?.id) { mutableStateOf("0.00") }
    val openingMinor = parseSignedAmountMinor(opening)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add account" else "Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppleTextField(name, { name = it }, label = { Text("Account name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (existing == null) {
                    ChoiceField("Account type", kind, listOf("bank" to "Bank", "cash" to "Cash", "wallet" to "Wallet")) { kind = it }
                    AppleTextField(
                        opening,
                        {
                            opening = it
                        },
                        label = {
                            Text("Today's balance (INR)")
                        },
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                            ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text("Opening balance is fixed. Use Reconcile to correct the current balance.", color = Apple.colors.secondaryLabel)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.trim().length in 1..80 && (existing != null || openingMinor != null), onClick = {
                onSave(name.trim(), kind, openingMinor ?: 0)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            if (onArchive != null) TextButton(onClick = onArchive) { Text(if (existing?.archivedAt == null) "Archive" else "Restore") }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ReconcileDialog(
    account: Account,
    current: Long,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit,
) {
    var actual by remember(account.id) { mutableStateOf("") }
    var reason by remember(account.id) { mutableStateOf("") }
    val actualMinor = parseSignedAmountMinor(actual)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile ${account.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Recorded balance: ${formatAmountMinor(current)}")
                AppleTextField(
                    actual,
                    {
                        actual = it
                    },
                    label = {
                        Text("Actual balance (INR)")
                    },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                        ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppleTextField(reason, { reason = it }, label = { Text("Reason (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = actualMinor != null, onClick = {
                onSave(requireNotNull(actualMinor), reason)
                onDismiss()
            }) { Text("Save adjustment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
