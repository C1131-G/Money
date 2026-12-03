@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.accountEntries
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
    onBack: () -> Unit,
) {
    val listed = accounts.filter { !it.deleted || it.conflict }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Account?>(null) }
    var reconciling by remember { mutableStateOf<Account?>(null) }
    var deleting by remember { mutableStateOf<Account?>(null) }
    Page("Accounts", "Bank, cash and wallets.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add account") {
        if (listed.isEmpty()) {
            item { InsetGroup { NoteRow("Add a bank, cash or wallet account with its actual balance today.") } }
        }
        items(listed, key = { it.id }) { account ->
            InsetGroup {
                ValueRow(
                    account.name,
                    value = formatAmountMinor(balance(account, operations)),
                    detail =
                        account.kind.replaceFirstChar { it.uppercase() } +
                            when {
                                account.deleted -> " · Deleted"
                                account.archivedAt != null -> " · Archived"
                                else -> ""
                            },
                    chevron = true,
                    onClick = { editing = account },
                )
                if (account.archivedAt == null) {
                    CellDivider()
                    ActionCell("Reconcile balance", { reconciling = account })
                }
                SyncRows(
                    account.pending,
                    account.conflict,
                    onKeepMine = { submit { repository.resolveConflict(ownerId, "account", account.id, true) } },
                    onUseCloud = { submit { repository.resolveConflict(ownerId, "account", account.id, false) } },
                )
            }
            Spacer(Modifier.height(12.dp))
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
        }, onDelete = {
            editing = null
            deleting = account
        })
    }
    deleting?.let { account ->
        DeleteAccountDialog(
            account.name,
            balance = formatAmountMinor(balance(account, operations)),
            entries = accountEntries(account.id, operations).size,
            onDismiss = { deleting = null },
            onDelete = { withEntries -> submit { repository.deletion.account(account, withEntries) } },
        )
    }
    reconciling?.let { account ->
        ReconcileSheet(account, balance(account, operations), onDismiss = { reconciling = null }, onSave = { actual, reason ->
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
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "bank") }
    var opening by remember(existing?.id) { mutableStateOf("0.00") }
    val openingMinor = parseSignedAmountMinor(opening)
    EditSheet(
        title = if (existing == null) "Add account" else "Edit account",
        saveEnabled = name.trim().length in 1..80 && (existing != null || openingMinor != null),
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            onSave(name.trim(), kind, openingMinor ?: 0)
            onDismiss()
        },
    ) {
        SheetField(name, { name = it }, "Account name")
        if (existing == null) {
            InsetGroup {
                ChoiceField("Account type", kind, listOf("bank" to "Bank", "cash" to "Cash", "wallet" to "Wallet")) { kind = it }
            }
            SheetField(opening, { opening = it }, "Today's balance (₹)", KeyboardType.Decimal)
        } else {
            SectionFooter("The opening balance is fixed. Use Reconcile to correct the current balance.")
        }
        if (onArchive != null) {
            InsetGroup {
                ActionCell(if (existing?.archivedAt == null) "Archive account" else "Restore account", onArchive)
            }
        }
    }
}

@Composable
private fun DeleteAccountDialog(
    name: String,
    balance: String,
    entries: Int,
    onDismiss: () -> Unit,
    onDelete: (Boolean) -> Unit,
) {
    fun choose(withEntries: Boolean) {
        onDelete(withEntries)
        onDismiss()
    }
    val count = if (entries == 1) "1 entry" else "$entries entries"
    val kept = "Its balance of $balance leaves your total. Recurring items that use it are deleted too."
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $name?", style = MaterialTheme.typography.titleMedium) },
        text = {
            Text(
                if (entries == 0) {
                    kept
                } else {
                    "$kept\n\nThis account has $count. Keeping them leaves other balances as they are. " +
                        "Deleting them also changes other accounts, debts or cards they moved money to or from, " +
                        "and removes their receipts. This can't be undone."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { choose(false) }) {
                    Text(if (entries == 0) "Delete" else "Delete, keep entries", color = Apple.colors.red)
                }
                if (entries > 0) {
                    TextButton(onClick = { choose(true) }) { Text("Delete with $count", color = Apple.colors.red) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun ReconcileSheet(
    account: Account,
    current: Long,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit,
) {
    var actual by remember(account.id) { mutableStateOf("") }
    var reason by remember(account.id) { mutableStateOf("") }
    val actualMinor = parseSignedAmountMinor(actual)
    EditSheet(
        title = "Reconcile ${account.name}",
        saveEnabled = actualMinor != null,
        onDismiss = onDismiss,
        onSave = {
            onSave(requireNotNull(actualMinor), reason)
            onDismiss()
        },
    ) {
        InsetGroup { ValueRow("Recorded balance", formatAmountMinor(current)) }
        SheetField(actual, { actual = it }, "Actual balance (₹)", KeyboardType.Decimal)
        SheetField(reason, { reason = it }, "Reason (optional)", singleLine = false)
        SectionFooter("Saving records the difference as an adjustment.")
    }
}
