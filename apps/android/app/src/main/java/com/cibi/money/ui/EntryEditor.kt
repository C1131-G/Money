@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.EntryChoice
import com.cibi.money.data.EntryMode
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.cardAvailable
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardChoice
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardOwed
import com.cibi.money.data.chosenCardId
import com.cibi.money.data.emiInstallment
import com.cibi.money.data.entryChoice
import com.cibi.money.data.entryMode
import com.cibi.money.data.firstStatementDate
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.lastChoice
import com.cibi.money.data.outstanding
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.withChoice
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val NEW = "new"

private val emiChoices = listOf(3, 6, 9, 12, 18, 24)

private fun emiPicks(
    amountMinor: Long?,
    current: Int,
): List<Pick> =
    listOf(Pick("0", "Full amount")) +
        (emiChoices + current).filter { it > 0 }.distinct().sorted().map { months ->
            val monthly = amountMinor?.let { "${formatAmountMinor(emiInstallment(it, months))} a month" }
            Pick(months.toString(), "$months month EMI", monthly)
        }

/**
 * How the add sheet opens. [payCardId] starts a payment of that card, of [payMinor] when given.
 * [cashCardId] starts taking cash from that card into an account.
 */
data class EntryStart(
    val mode: EntryMode = EntryMode.SPEND,
    val payCardId: String? = null,
    val payMinor: Long? = null,
    val cashCardId: String? = null,
)

/** What the sheet hands back. [newCategory] is a category to make first and give the entry. */
data class EntryDraft(
    val operation: Operation,
    val newPerson: String? = null,
    val newCategory: String? = null,
)

suspend fun MoneyRepository.save(draft: EntryDraft) {
    val name = draft.newCategory
    if (name == null) {
        saveOperation(draft.operation, draft.newPerson)
    } else {
        val kind = if (draft.operation.kind == "income") "income" else "expense"
        saveOperation(draft.operation.copy(categoryId = addCategory(draft.operation.ownerId, name, kind)))
    }
}

/**
 * One screen to add or change money spent, received, moved, lent or borrowed: the amount, then a
 * tap for each choice. A new entry starts with what was chosen last time.
 */
@Composable
fun EntryEditor(
    ownerId: String,
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
    existing: Operation?,
    onDismiss: () -> Unit,
    onSave: (EntryDraft) -> Unit,
    start: EntryStart = EntryStart(),
    onDelete: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
) {
    val payCard = cards.firstOrNull { it.id == start.payCardId }
    val bill = payCard?.let { cardBilledAmount(it, operations, LocalDate.now()) } ?: 0
    val owed = payCard?.let { cardOwed(it, operations) } ?: 0
    // A reconciliation keeps its type and account; only its amount, date and note change.
    val adjustment = existing?.kind?.startsWith("adjustment") == true
    var mode by remember(existing?.id) { mutableStateOf(existing?.let { entryMode(it.kind) } ?: start.mode) }
    var amount by remember(existing?.id) {
        val suggested = start.payMinor ?: if (bill > 0) bill else owed
        mutableStateOf(existing?.let { amountInput(it.amountMinor) } ?: if (suggested > 0) amountInput(suggested) else "")
    }
    // Only what was tapped here; everything else follows the last entry of this kind.
    var picked by remember(existing?.id) {
        mutableStateOf(
            existing?.let(::entryChoice)
                ?: EntryChoice(from = start.cashCardId?.let(::cardChoice), to = payCard?.let { cardChoice(it.id) }),
        )
    }
    var refund by remember(existing?.id) { mutableStateOf(existing?.kind?.endsWith("refund") == true) }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var emiMonths by remember(existing?.id) { mutableStateOf(existing?.emiMonths ?: 0) }
    var personId by remember(existing?.id) { mutableStateOf<String?>(null) }
    var personName by remember(existing?.id) { mutableStateOf("") }
    var categoryName by remember(existing?.id) { mutableStateOf("") }

    val used = setOfNotNull(existing?.fromAccountId, existing?.toAccountId)
    val ownAccounts = accountPicks(accounts, used)
    val creditCards = cardPicks(cards, operations)
    // Cards come first so they are not lost below several accounts.
    val fromPicks =
        when (mode) {
            EntryMode.SPEND -> creditCards + ownAccounts
            // Moving from a card takes cash from it, so it is listed after the accounts.
            EntryMode.TRANSFER, EntryMode.LEND -> ownAccounts + creditCards
            else -> ownAccounts
        }
    val toPicks = if (mode == EntryMode.TRANSFER) creditCards + ownAccounts else ownAccounts
    val categoryKind = if (mode == EntryMode.INCOME) "income" else "expense"
    val counts = operations.filter { !it.deleted }.groupingBy { it.categoryId }.eachCount()
    val categoryPicks =
        categories
            .filter { !it.deleted && it.kind == categoryKind && (it.archivedAt == null || it.id == existing?.categoryId) }
            .sortedByDescending { counts[it.id] ?: 0 }
            .map { Pick(it.id, it.name) }

    val last = lastChoice(mode, operations)

    fun first(
        options: List<Pick>,
        vararg wanted: String?,
    ) = wanted.firstOrNull { value -> options.any { it.value == value } }

    val from = first(fromPicks, picked.from, last.from, fromPicks.firstOrNull()?.value)
    // Cash taken from a card can only go to an account.
    val fromCard = from?.chosenCardId() != null
    val targets = if (mode == EntryMode.TRANSFER && fromCard) ownAccounts else toPicks
    val remembered = first(targets, picked.to, last.to.takeIf { it != from })
    val to =
        when {
            mode != EntryMode.TRANSFER -> remembered ?: targets.firstOrNull()?.value
            // A transfer starts toward another account, or toward a card when there is no other.
            remembered == null -> targets.firstOrNull { it.value != from }?.value
            else -> remembered
        }
    val categoryId =
        if (picked.categoryId == NEW) NEW else first(categoryPicks, picked.categoryId, last.categoryId)
    val newCategory = mode.usesCategory && (categoryId == NEW || categoryPicks.isEmpty())

    val people = debts.filter { !it.deleted && (it.kind == "lent") == (mode == EntryMode.LEND) }
    val newPerson = mode.usesPerson && (personId == NEW || people.isEmpty())
    val person = people.firstOrNull { it.id == personId }

    val amountMinor = parseAmountMinor(amount.removeSuffix("."))
    // Only a purchase on a card can be turned into an EMI.
    val emiCard = cards.firstOrNull { it.id == from?.chosenCardId() }.takeIf { mode == EntryMode.SPEND && !refund }
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val chosen = listOfNotNull(from.takeIf { mode.usesFrom }, to.takeIf { mode.usesTo })
    // The first account, card or person that did not exist yet on that date.
    val startsLater =
        chosen
            .mapNotNull { value ->
                val card = cards.firstOrNull { it.id == value.chosenCardId() }
                val account = accounts.firstOrNull { it.id == value }
                card?.let { it.name to it.openedOn } ?: account?.let { it.name to it.openedOn }
            }.plus(listOfNotNull(person?.let { it.name to it.openedOn }))
            .firstOrNull { it.second > date }

    val missing =
        when {
            amountMinor == null -> "Enter an amount"
            adjustment -> null
            mode.usesPerson && !newPerson && person == null -> "Choose a person"
            newPerson && personName.trim().length !in 1..80 -> "Enter their name"
            mode.usesFrom && from == null -> "Add an account first"
            mode.usesTo && to == null -> "Choose where it goes"
            mode == EntryMode.TRANSFER && from == to -> "Choose two different accounts"
            newCategory && categoryName.trim().length !in 1..60 -> "Name the category"
            mode.usesCategory && !newCategory && categoryId == null -> "Choose a category"
            else -> null
        }
    val valid =
        missing == null &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            startsLater == null &&
            note.length <= 500

    val action =
        when {
            existing != null -> "Save changes"
            mode == EntryMode.SPEND -> if (refund) "Save refund" else "Save expense"
            mode == EntryMode.INCOME -> "Save income"
            mode == EntryMode.TRANSFER ->
                when {
                    to?.chosenCardId() != null -> "Pay card"
                    from?.chosenCardId() != null -> "Take from card"
                    else -> "Transfer"
                }
            mode == EntryMode.LEND -> "Save lending"
            else -> "Save borrowing"
        }

    EditSheet(
        title = if (existing == null) "Add" else "Edit entry",
        saveEnabled = valid,
        saveLabel = missing ?: amountMinor?.let { "$action · ${formatAmountMinor(it)}" } ?: action,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            val base =
                Operation(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = existing?.kind ?: "expense",
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = existing?.fromAccountId,
                    toAccountId = existing?.toAccountId,
                    categoryId = existing?.categoryId,
                    paymentMethod = existing?.paymentMethod,
                    note = note.trim(),
                    entryDate = date,
                    createdAt = existing?.createdAt ?: Instant.now().toString(),
                    revision = existing?.revision ?: 1,
                    debtId = if (mode.usesPerson) person?.id ?: UUID.randomUUID().toString() else null,
                )
            val operation =
                if (adjustment) {
                    base
                } else {
                    val choice = EntryChoice(from, to, categoryId.takeIf { !newCategory })
                    withChoice(base, mode, choice, refund)
                }
            onSave(
                EntryDraft(
                    operation.copy(emiMonths = if (emiCard != null) emiMonths else 0),
                    newPerson = personName.takeIf { newPerson },
                    newCategory = if (newCategory) categoryName.trim() else null,
                ),
            )
            onDismiss()
        },
    ) {
        // Lending and borrowing are changed from the person's own entry, so editing offers only the rest.
        val modes = if (existing == null) EntryMode.entries else EntryMode.entries.filter { !it.usesPerson }
        if (!adjustment) {
            SegmentedControl(modes.map { it.label }, modes.indexOf(mode), {
                mode = modes[it]
                picked = EntryChoice()
                personId = null
            })
        }
        AmountField(amount, { amount = it }, autoFocus = existing == null && payCard == null)
        val category = categories.firstOrNull { it.id == categoryId }
        if (mode == EntryMode.SPEND && !adjustment && category != null) {
            BudgetPreview(
                category,
                parsedDate ?: LocalDate.now(),
                (amountMinor ?: 0) * if (refund) -1 else 1,
                // An entry being changed is counted once, at its new amount.
                operations.filter { it.id != existing?.id },
            )
        }
        // Paying a card frees its limit; taking cash or lending from it uses the limit.
        val paying = to?.chosenCardId().takeIf { mode == EntryMode.TRANSFER }
        val moved = cards.firstOrNull { it.id == (paying ?: from?.chosenCardId()) }
        moved.takeIf { (mode == EntryMode.TRANSFER || mode == EntryMode.LEND) && existing == null }?.let { card ->
            cardAvailable(card, operations)?.let { available ->
                InsetGroup {
                    ValueRow("${card.name} available now", formatAmountMinor(available))
                    CellDivider()
                    val change = (amountMinor ?: 0) * if (paying != null) 1 else -1
                    ValueRow(if (paying != null) "After this payment" else "After this", formatAmountMinor(available + change))
                }
            }
        }
        InsetGroup {
            if (!adjustment) {
                if (payCard != null && start.payMinor == null && mode == EntryMode.TRANSFER && bill > 0 && bill != owed) {
                    PickRow(
                        "How much",
                        listOf(
                            Pick(amountInput(bill), "Bill", formatAmountMinor(bill)),
                            Pick(amountInput(owed), "Everything", formatAmountMinor(owed)),
                        ),
                        amount,
                    ) { amount = it }
                    CellDivider()
                }
                if (mode.usesPerson && people.isNotEmpty()) {
                    PickRow(
                        if (mode == EntryMode.LEND) "Lend to" else "Borrow from",
                        people.map { Pick(it.id, it.name, formatAmountMinor(outstanding(it, operations))) } +
                            Pick(NEW, "New person"),
                        personId,
                    ) { personId = it }
                    CellDivider()
                }
                if (mode.usesFrom) {
                    val label =
                        when (mode) {
                            EntryMode.SPEND -> if (refund) "Refunded to" else "Paid with"
                            else -> "From"
                        }
                    PickRow(label, fromPicks, from) { picked = picked.copy(from = it) }
                    CellDivider()
                }
                if (emiCard != null) {
                    PickRow("Pay as", emiPicks(amountMinor, emiMonths), emiMonths.toString()) { emiMonths = it.toInt() }
                    CellDivider()
                }
                if (mode.usesTo) {
                    val options = if (mode == EntryMode.TRANSFER) targets.filter { it.value != from } else targets
                    PickRow(if (mode == EntryMode.TRANSFER) "To" else "Into", options, to) {
                        picked = picked.copy(from = from, to = it)
                    }
                    CellDivider()
                }
                if (mode.usesCategory && categoryPicks.isNotEmpty()) {
                    PickRow("Category", categoryPicks + Pick(NEW, "New category"), categoryId) {
                        picked = picked.copy(categoryId = it)
                    }
                    CellDivider()
                }
            }
            DateField("Date", date, { date = it }, upToToday = true)
        }
        if (emiCard != null && emiMonths > 0 && amountMinor != null && parsedDate != null) {
            val firstDue = cardDueDate(emiCard, firstStatementDate(emiCard, parsedDate))
            SectionFooter(
                "${formatAmountMinor(emiInstallment(amountMinor, emiMonths))} goes on each bill for $emiMonths months. " +
                    "First repayment by ${readableDate(firstDue.toString())}.",
            )
        }
        if (!adjustment && newPerson) SheetField(personName, { personName = it }, "Person's name")
        if (!adjustment && newCategory) SheetField(categoryName, { categoryName = it }, "New category name")
        SheetField(note, { note = it }, "Note (optional)", singleLine = false)
        if (mode == EntryMode.SPEND && !adjustment) {
            InsetGroup { ToggleRow("This is a refund", refund) { refund = it } }
        }
        startsLater?.let { (name, openedOn) ->
            SectionFooter("$name starts on ${readableDate(openedOn)}. Choose that date or later.", color = Apple.colors.red)
        }
        extra()
    }
}
