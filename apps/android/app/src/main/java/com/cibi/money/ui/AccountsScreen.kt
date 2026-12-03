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
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Account?>(null) }
    var reconciling by remember { mutableStateOf<Account?>(null) }
    Page("Accounts", "Bank, cash and wallets.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add account") {
        if (accounts.isEmpty()) {
            item { InsetGroup { NoteRow("Add a bank, cash or wallet account with its actual balance today.") } }
        }
        items(accounts, key = { it.id }) { account ->
            InsetGroup {
                ValueRow(
                    account.name,
                    value = formatAmountMinor(balance(account, operations)),
                    detail =
                        account.kind.replaceFirstChar { it.uppercase() } +
                            if (account.archivedAt != null) " · Archived" else "",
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
        })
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
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "bank") }
    var opening by remember(existing?.id) { mutableStateOf("0.00") }
    val openingMinor = parseSignedAmountMinor(opening)
    EditSheet(
        title = if (existing == null) "Add account" else "Edit account",
        saveEnabled = name.trim().length in 1..80 && (existing != null || openingMinor != null),
        onDismiss = onDismiss,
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
