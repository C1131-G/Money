@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Debt
import com.cibi.money.data.NEW_CASH_ACCOUNT
import com.cibi.money.data.Operation
import com.cibi.money.data.chosenCardId
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.outstanding
import com.cibi.money.data.parseAmountMinor
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val OUTSIDE = "outside"

/**
 * Settling up with one person. The whole amount and the account used last time are already
 * filled in, so settling in full is a single tap; a smaller amount records a part payment.
 */
@Composable
fun SettleSheet(
    ownerId: String,
    debt: Debt,
    accounts: List<Account>,
    cards: List<Card>,
    operations: List<Operation>,
    onDismiss: () -> Unit,
    onSave: (Operation) -> Unit,
) {
    val lent = debt.kind == "lent"
    val kind = if (lent) "debt_collection" else "debt_payment"
    val left = outstanding(debt, operations)
    var amount by remember(debt.id) { mutableStateOf(amountInput(left.coerceAtLeast(0))) }
    var picked by remember(debt.id) { mutableStateOf<String?>(null) }
    var date by remember(debt.id) { mutableStateOf(LocalDate.now().toString()) }
    var note by remember(debt.id) { mutableStateOf("") }

    val own = accountPicks(accounts)
    // Money handed back in cash needs somewhere to go even before there is a Cash account.
    val newCash = lent && accounts.none { !it.deleted && it.archivedAt == null && it.kind == "cash" }
    val options =
        own +
            listOfNotNull(Pick(NEW_CASH_ACCOUNT, "Cash", "New account").takeIf { newCash }) +
            // Money owed can be paid with a card; it is then owed on the card instead.
            (if (lent) emptyList() else cardPicks(cards, operations)) +
            Pick(OUTSIDE, "Don't change balance", "Only record it")
    val last =
        operations
            .filter { !it.deleted && it.kind == kind }
            .maxByOrNull { it.createdAt }
            ?.let { it.fromAccountId ?: it.toAccountId }
    val accountId =
        picked ?: last?.takeIf { value -> own.any { it.value == value } } ?: own.firstOrNull()?.value ?: OUTSIDE
    val account = accounts.firstOrNull { it.id == accountId }
    val card = cards.firstOrNull { it.id == accountId.chosenCardId() }
    val moves = accountId != OUTSIDE && card == null
    val amountMinor = parseAmountMinor(amount.removeSuffix("."))
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    // A payment that moves no balance may be older than the record of the debt.
    val earliest = listOfNotNull(debt.openedOn.takeIf { moves || card != null }, account?.openedOn, card?.openedOn).maxOrNull()
    val tooEarly = earliest != null && date < earliest
    val tooMuch = amountMinor != null && amountMinor > left
    val valid = amountMinor != null && !tooMuch && parsedDate != null && !parsedDate.isAfter(LocalDate.now()) && !tooEarly

    EditSheet(
        title = if (lent) "${debt.name} paid you" else "Pay ${debt.name}",
        saveEnabled = valid,
        saveLabel =
            when {
                amountMinor == null -> "Enter an amount"
                tooMuch -> "Only ${formatAmountMinor(left)} is left"
                amountMinor == left -> "Settle ${formatAmountMinor(left)}"
                else -> "Save · ${formatAmountMinor(left - amountMinor)} still left"
            },
        onDismiss = onDismiss,
        onSave = {
            onSave(
                Operation(
                    id = UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = kind,
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = accountId.takeIf { moves && !lent },
                    toAccountId = accountId.takeIf { moves && lent },
                    categoryId = null,
                    paymentMethod =
                        when {
                            card != null -> null
                            !moves || account?.kind == "cash" || accountId == NEW_CASH_ACCOUNT -> "cash"
                            else -> "bank_transfer"
                        },
                    note = note.trim(),
                    entryDate = date,
                    createdAt = Instant.now().toString(),
                    debtId = debt.id,
                    cardId = card?.id,
                ),
            )
            onDismiss()
        },
    ) {
        AmountField(amount, { amount = it })
        InsetGroup {
            PickRow(if (lent) "Received in" else "Paid from", options, accountId) { picked = it }
            CellDivider()
            DateField("Date", date, { date = it }, upToToday = true)
        }
        SheetField(note, { note = it }, "Note (optional)", singleLine = false)
        card?.let { SectionFooter("This is added to what you owe on ${it.name}. It isn't counted as spending.") }
        if (tooEarly) SectionFooter("Choose ${readableDate(earliest.orEmpty())} or later.", color = Apple.colors.red)
    }
}
