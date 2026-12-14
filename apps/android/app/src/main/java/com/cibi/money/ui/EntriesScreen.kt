@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.LegacyEntry
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.investmentKinds
import com.cibi.money.data.investmentTitle

@Composable
fun EntriesScreen(
    ownerId: String,
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
    legacy: List<LegacyEntry>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    val receipts by remember(ownerId) { repository.receipts.receipts(ownerId) }.collectAsState(emptyList())
    var receiptOperationId by remember { mutableStateOf<String?>(null) }
    val pickReceipt =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val operationId = receiptOperationId
            if (uri != null && operationId != null) submit { repository.receipts.add(ownerId, operationId, uri) }
            receiptOperationId = null
        }
    var editing by remember { mutableStateOf<Operation?>(null) }
    var group by rememberSaveable { mutableStateOf(EntryGroup.DAILY) }
    var deleting by remember { mutableStateOf<Operation?>(null) }
    var search by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("all") }
    var accountId by remember { mutableStateOf("all") }
    var categoryId by remember { mutableStateOf("all") }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    var filtering by remember { mutableStateOf(false) }
    val accountNames = accounts.associate { it.id to it.name }
    val categoryNames = categories.associate { it.id to it.name }
    val debtNames = debts.associate { it.id to it.name }
    val cardNames = cards.associate { it.id to it.name }
    val names = EntryNames(accountNames, categoryNames, debtNames, cardNames)
    val filtered =
        operations.filter { operation ->
            !operation.deleted &&
                // Choosing an exact type, or searching, looks through everything.
                (kind != "all" || search.isNotBlank() || operation.conflict || group.includes(operation)) &&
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
                            operation.debtId?.let(debtNames::get),
                            operation.cardId?.let(cardNames::get),
                        ).any { it.contains(search, ignoreCase = true) }
                )
        }
    val days =
        filtered
            .sortedWith(compareByDescending<Operation> { it.entryDate }.thenByDescending { it.createdAt })
            .groupBy { it.entryDate }
            .toList()
    Page("Entries", group.subtitle) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Search") },
                    singleLine = true,
                )
                // Filled while the filters are open or narrowing the list.
                val active =
                    filtering ||
                        group != EntryGroup.DAILY ||
                        listOf(kind, accountId, categoryId).any { it != "all" } ||
                        fromDate + toDate != ""
                IconButton(
                    onClick = { filtering = !filtering },
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(Apple.controlShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else Apple.colors.fill),
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = if (filtering) "Hide filters" else "Filters",
                        tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Reveal(filtering) {
                InsetGroup(Modifier.padding(top = 8.dp)) {
                    ChoiceField("Show", group.name, EntryGroup.entries.map { it.name to it.label }) {
                        group = EntryGroup.valueOf(it)
                    }
                    CellDivider()
                    ChoiceField("Type", kind, entryKinds) { kind = it }
                    CellDivider()
                    ChoiceField(
                        "Account",
                        accountId,
                        listOf("all" to "All accounts") + accounts.filter { !it.deleted }.map { it.id to it.name },
                    ) {
                        accountId = it
                    }
                    CellDivider()
                    ChoiceField(
                        "Category",
                        categoryId,
                        listOf("all" to "All categories") + categories.filter { !it.deleted }.map { it.id to it.name },
                    ) {
                        categoryId = it
                    }
                    CellDivider()
                    DateField("From", fromDate, { fromDate = it }, clearable = true)
                    CellDivider()
                    DateField("To", toDate, { toDate = it }, clearable = true)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (filtered.isEmpty()) {
            item { InsetGroup { NoteRow("No entries here. Tap + to add one.") } }
        }
        items(days, key = { it.first }) { (date, entries) ->
            SectionHeader(dayTitle(date))
            InsetGroup {
                entries.forEachIndexed { index, operation ->
                    if (index > 0) CellDivider(start = 64.dp)
                    EntryRow(operation, names) { editing = operation }
                    if (operation.conflict) {
                        SyncRows(
                            operation.pending,
                            true,
                            onKeepMine = { submit { repository.resolveConflict(ownerId, "operation", operation.id, true) } },
                            onUseCloud = { submit { repository.resolveConflict(ownerId, "operation", operation.id, false) } },
                        )
                    }
                }
            }
        }
        if (legacy.isNotEmpty() && kind == "all" && search.isBlank()) {
            item { SectionHeader("Earlier history") }
            items(legacy, key = { "legacy-${it.id}" }) { entry ->
                InsetGroup {
                    ValueRow(
                        entry.kind.replaceFirstChar { it.uppercase() },
                        value = formatAmountMinor(entry.amountMinor),
                        detail = readableDate(entry.entryDate) + if (entry.note.isNotBlank()) " · ${entry.note}" else "",
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            item { SectionFooter("History only. These don't change your opening balances.") }
        }
    }
    editing?.let { entry ->
        val close = { editing = null }
        val delete = {
            editing = null
            deleting = entry
        }
        val save: (Operation) -> Unit = { submit { repository.saveOperation(it) } }
        val receiptList: @Composable () -> Unit = {
            ReceiptList(entry.id, receipts, repository, submit, onPick = {
                receiptOperationId = entry.id
                pickReceipt.launch(arrayOf("image/*", "application/pdf"))
            })
        }
        val debt = debts.firstOrNull { it.id == entry.debtId }
        val card = cards.firstOrNull { it.id == entry.cardId }
        when {
            entry.kind in investmentKinds ->
                InvestmentEditor(ownerId, accounts, operations, entry, close, save, onDelete = delete, extra = receiptList)
            // Lending, borrowing and card interest are changed from the person's or card's own form.
            entry.debtId != null || entry.kind == "card_interest" ->
                if (debt != null || card != null) {
                    DebtCardEntryEditor(
                        ownerId,
                        debt,
                        card,
                        accounts,
                        categories,
                        entry,
                        close,
                        save,
                        onDelete = delete,
                        cards = cards,
                        extra = receiptList,
                    )
                }
            else ->
                EntryEditor(
                    ownerId,
                    accounts,
                    categories,
                    debts,
                    cards,
                    operations,
                    entry,
                    onDismiss = close,
                    onSave = { draft -> submit { repository.save(draft) } },
                    onDelete = delete,
                    extra = receiptList,
                )
        }
    }
    deleting?.let { operation ->
        ConfirmDeleteDialog(
            "Delete entry?",
            "This removes it from balances and spending totals, and deletes its receipts.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.deleteOperation(operation) } },
        )
    }
}

/** The parts of the list. Investments are kept apart from day to day money. */
private enum class EntryGroup(
    val label: String,
    val subtitle: String,
) {
    DAILY("Spending and lending", "Spending, lending and borrowing."),
    LENDING("Lending", "Lending and borrowing."),
    INVEST("Investments", "Investments."),
    ALL("Everything", "Every movement of money."),
    ;

    fun includes(operation: Operation) =
        when (this) {
            DAILY -> operation.kind !in investmentKinds
            LENDING -> operation.debtId != null
            INVEST -> operation.kind in investmentKinds
            ALL -> true
        }
}

/** The name shown for an entry type. */
fun entryTitle(kind: String) =
    when (kind) {
        "debt_writeoff" -> "Written off"
        "card_cash" -> "Cash from card"
        in investmentKinds -> investmentTitle(kind)
        else -> kind.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

private val entryKinds =
    listOf(
        "all" to "All",
        "expense" to "Expense",
        "income" to "Income",
        "refund" to "Refund",
        "transfer" to "Transfer",
        "adjustment_in" to "Adjustment in",
        "adjustment_out" to "Adjustment out",
        "borrow" to "Borrow",
        "lend" to "Lend",
        "debt_payment" to "Debt payment",
        "debt_collection" to "Debt collection",
        "debt_interest_charge" to "Debt interest charge",
        "debt_interest_received" to "Debt interest received",
        "debt_writeoff" to "Written off",
        "card_purchase" to "Card purchase",
        "card_refund" to "Card refund",
        "card_payment" to "Card payment",
        "card_interest" to "Card interest",
        "card_cash" to "Cash from card",
    ) + investmentKinds.map { it to investmentTitle(it) }
