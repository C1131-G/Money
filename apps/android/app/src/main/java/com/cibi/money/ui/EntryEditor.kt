@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.cibi.money.data.Account
import com.cibi.money.data.Category
import com.cibi.money.data.Operation
import com.cibi.money.data.investmentKind
import com.cibi.money.data.investmentTypes
import com.cibi.money.data.parseAmountMinor
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Composable
fun EntryEditor(
    ownerId: String,
    accounts: List<Account>,
    categories: List<Category>,
    existing: Operation?,
    onDismiss: () -> Unit,
    onSave: (Operation) -> Unit,
) {
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "expense") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.let { BigDecimal.valueOf(it.amountMinor, 2).toPlainString() } ?: "") }
    var fromId by remember(existing?.id) { mutableStateOf(existing?.fromAccountId) }
    var toId by remember(existing?.id) { mutableStateOf(existing?.toAccountId) }
    var categoryId by remember(existing?.id) { mutableStateOf(existing?.categoryId) }
    var method by remember(existing?.id) { mutableStateOf(existing?.paymentMethod) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    var investmentType by remember(existing?.id) { mutableStateOf("equity") }
    val investing = kind == "investment"
    val needsFrom = kind == "expense" || kind == "transfer"
    val usesFrom = needsFrom || investing
    val needsTo = kind == "income" || kind == "refund" || kind == "transfer"
    val needsCategory = kind != "transfer" && !investing
    val categoryKind = if (kind == "income") "income" else "expense"
    val amountMinor = parseAmountMinor(amount)
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val accountOptions =
        accounts.filter { it.archivedAt == null || it.id == existing?.fromAccountId || it.id == existing?.toAccountId }.map {
            it.id to
                it.name
        }
    val categoryOptions =
        categories.filter { it.kind == categoryKind && (it.archivedAt == null || it.id == existing?.categoryId) }.map {
            it.id to
                it.name
        }
    val selectedAccounts =
        listOfNotNull(
            if (usesFrom) accounts.firstOrNull { it.id == fromId } else null,
            if (needsTo) {
                accounts.firstOrNull {
                    it.id ==
                        toId
                }
            } else {
                null
            },
        )
    val valid =
        amountMinor != null &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            (!usesFrom || fromId != null) &&
            (!needsTo || toId != null) &&
            (!needsCategory || categoryOptions.any { it.first == categoryId }) &&
            (kind != "transfer" || fromId != toId) &&
            selectedAccounts.all { parsedDate.toString() >= it.openedOn } &&
            note.length <= 500

    EditSheet(
        title = if (existing == null) "New entry" else "Edit entry",
        saveEnabled = valid,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                Operation(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = if (investing) investmentKind(investmentType, false) else kind,
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = if (usesFrom) fromId.takeIf { it != "none" } else null,
                    toAccountId = if (needsTo) toId else null,
                    categoryId = if (needsCategory) categoryId else null,
                    paymentMethod = if (kind == "transfer" || investing) null else method,
                    note = note.trim(),
                    entryDate = date,
                    createdAt = existing?.createdAt ?: Instant.now().toString(),
                    revision = existing?.revision ?: 1,
                ),
            )
            onDismiss()
        },
    ) {
        SheetField(amount, { amount = it }, "Amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            ChoiceField(
                "Type",
                kind,
                listOfNotNull(
                    "expense" to "Expense",
                    "income" to "Income",
                    ("investment" to "Investment").takeIf { existing == null },
                    "refund" to "Refund",
                    "transfer" to "Transfer",
                ),
            ) {
                kind = it
                categoryId = null
                if (fromId == "none") fromId = null
            }
            if (investing) {
                CellDivider()
                ChoiceField("Investment type", investmentType, investmentTypes) { investmentType = it }
                CellDivider()
                ChoiceField("From account", fromId, listOf("none" to "No account") + accountOptions) { fromId = it }
            }
            if (needsFrom) {
                CellDivider()
                ChoiceField("From account", fromId, accountOptions) { fromId = it }
            }
            if (needsTo) {
                CellDivider()
                ChoiceField("To account", toId, accountOptions) { toId = it }
            }
            if (needsCategory) {
                CellDivider()
                ChoiceField("Category", categoryId, categoryOptions) { categoryId = it }
            }
            if (kind != "transfer" && !investing) {
                CellDivider()
                ChoiceField(
                    "Payment method",
                    method ?: "none",
                    listOf(
                        "none" to "Not specified",
                        "cash" to "Cash",
                        "upi" to "UPI",
                        "debit_card" to "Debit card",
                        "bank_transfer" to "Bank transfer",
                        "wallet" to "Wallet",
                        "other" to "Other",
                    ),
                ) { method = if (it == "none") null else it }
            }
            CellDivider()
            DateField("Date", date, { date = it })
        }
        SheetField(note, { note = it }, if (investing) "Name, e.g. a company, fund or bond" else "Note", singleLine = false)
        if (parsedDate == null || parsedDate.isAfter(LocalDate.now())) {
            SectionFooter("Choose a date up to today.", color = Apple.colors.red)
        }
    }
}
