package com.cibi.money.data

/** Marks a choice that is a credit card, not an account: "card:<id>". */
const val CARD_PREFIX = "card:"

fun cardChoice(cardId: String) = CARD_PREFIX + cardId

/** The card id inside a choice, or null when the choice is an account. */
fun String.chosenCardId(): String? = if (startsWith(CARD_PREFIX)) removePrefix(CARD_PREFIX) else null

/** What the add sheet can record. Investments have their own sheet. */
enum class EntryMode(
    val label: String,
) {
    SPEND("Spent"),
    INCOME("Income"),
    TRANSFER("Transfer"),
    LEND("Lend"),
    BORROW("Borrow"),
    ;

    val usesFrom get() = this == SPEND || this == TRANSFER || this == LEND
    val usesTo get() = this == INCOME || this == TRANSFER || this == BORROW
    val usesCategory get() = this == SPEND || this == INCOME
    val usesPerson get() = this == LEND || this == BORROW
}

fun entryMode(kind: String): EntryMode =
    when (kind) {
        "income" -> EntryMode.INCOME
        "transfer", "card_payment", "card_cash" -> EntryMode.TRANSFER
        "lend" -> EntryMode.LEND
        "borrow" -> EntryMode.BORROW
        else -> EntryMode.SPEND
    }

/**
 * Where money leaves and where it arrives, as account ids or card choices. When spending, [from]
 * is what paid, and a refund goes back to it.
 */
data class EntryChoice(
    val from: String? = null,
    val to: String? = null,
    val categoryId: String? = null,
)

fun entryChoice(operation: Operation): EntryChoice {
    val card = operation.cardId?.let(::cardChoice)
    return when (entryMode(operation.kind)) {
        EntryMode.SPEND -> EntryChoice(card ?: operation.fromAccountId ?: operation.toAccountId, null, operation.categoryId)
        EntryMode.TRANSFER ->
            if (operation.kind == "card_cash") {
                EntryChoice(card, operation.toAccountId)
            } else {
                EntryChoice(operation.fromAccountId, card ?: operation.toAccountId)
            }
        else -> EntryChoice(card ?: operation.fromAccountId, operation.toAccountId, operation.categoryId)
    }
}

/** What was chosen the last time this was recorded, so the next one starts filled in. */
fun lastChoice(
    mode: EntryMode,
    operations: List<Operation>,
): EntryChoice =
    operations
        .filter { !it.deleted && entryMode(it.kind) == mode && it.kind in startingKinds }
        .maxByOrNull { it.createdAt }
        ?.let(::entryChoice) ?: EntryChoice()

// Refunds and card interest are left out: they say little about what comes next.
private val startingKinds = setOf("expense", "card_purchase", "income", "transfer", "card_payment", "lend", "borrow")

/** [operation] with its type, accounts, card and category set from what was chosen. */
fun withChoice(
    operation: Operation,
    mode: EntryMode,
    choice: EntryChoice,
    refund: Boolean = false,
): Operation {
    val card =
        when (mode) {
            EntryMode.SPEND, EntryMode.LEND -> choice.from?.chosenCardId()
            // A card chosen to move money to is being paid; one chosen to move from gives cash.
            EntryMode.TRANSFER -> choice.to?.chosenCardId() ?: choice.from?.chosenCardId()
            else -> null
        }
    val kind =
        when (mode) {
            EntryMode.SPEND ->
                if (card != null) {
                    if (refund) "card_refund" else "card_purchase"
                } else {
                    if (refund) "refund" else "expense"
                }
            EntryMode.INCOME -> "income"
            EntryMode.TRANSFER ->
                when {
                    choice.to?.chosenCardId() != null -> "card_payment"
                    card != null -> "card_cash"
                    else -> "transfer"
                }
            EntryMode.LEND -> "lend"
            EntryMode.BORROW -> "borrow"
        }
    val from =
        when {
            !mode.usesFrom -> null
            mode == EntryMode.SPEND -> choice.from.takeIf { card == null && !refund }
            else -> choice.from?.takeIf { it.chosenCardId() == null }
        }
    val to =
        when {
            mode == EntryMode.SPEND -> choice.from.takeIf { card == null && refund }
            !mode.usesTo -> null
            else -> choice.to?.takeIf { it.chosenCardId() == null }
        }
    return operation.copy(
        kind = kind,
        fromAccountId = from,
        toAccountId = to,
        cardId = card,
        categoryId = choice.categoryId.takeIf { mode.usesCategory },
        paymentMethod = operation.paymentMethod.takeIf { mode.usesCategory && card == null },
        debtId = operation.debtId.takeIf { mode.usesPerson },
    )
}
