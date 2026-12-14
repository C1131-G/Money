package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

private val spendingKinds =
    setOf(
        "expense",
        "refund",
        "card_purchase",
        "card_refund",
        "card_interest",
        PAID_OUT,
        "debt_interest_charge",
        "debt_writeoff",
    )

/** The categories money that is not a purchase is listed under in spending. */
const val CARD_BILL_CATEGORY = "card-bill"
const val LENT_CATEGORY = "lent"
const val REPAID_CATEGORY = "repaid"
internal const val PAID_OUT = "paid_out"

/**
 * The entries to total spending from: purchases, and also money paid out by lending, paying back
 * what was borrowed, or paying off what was already owed on a card when it was added. Nothing is
 * counted twice, so later card bills, and interest or write-offs of money already counted, are left out.
 */
fun spendingOperations(
    cards: List<Card>,
    operations: List<Operation>,
): List<Operation> {
    val live = operations.filter { !it.deleted }
    // A repayment that was only recorded moved none of your money.
    val handedOver =
        live.filter { (it.kind == "lend" || it.kind == "debt_payment") && (it.fromAccountId != null || it.cardId != null) }
    val lentTo = handedOver.filter { it.kind == "lend" }.map { it.debtId }.toSet()
    val entries =
        live.filterNot { it.kind == "debt_interest_charge" || (it.kind == "debt_writeoff" && it.debtId in lentTo) }
    val paidOut =
        handedOver.map {
            val lent = it.kind == "lend"
            it.copy(
                kind = PAID_OUT,
                categoryId = if (lent) LENT_CATEGORY else REPAID_CATEGORY,
                note = it.note.ifBlank { if (lent) "Lent" else "Paid back" },
            )
        }
    return entries + paidOut + oldCardDebtPaid(cards, live)
}

/** The part of each card payment that pays off what was owed when the card was added, oldest first. */
private fun oldCardDebtPaid(
    cards: List<Card>,
    operations: List<Operation>,
): List<Operation> =
    cards.flatMap { card ->
        var unpaid = card.openingOwedMinor
        operations
            .filter { it.cardId == card.id && it.kind == "card_payment" }
            .sortedWith(compareBy<Operation> { it.entryDate }.thenBy { it.createdAt })
            .mapNotNull { payment ->
                val part = minOf(unpaid, payment.amountMinor)
                unpaid -= part
                payment
                    .copy(kind = PAID_OUT, amountMinor = part, categoryId = CARD_BILL_CATEGORY, note = "${card.name} bill")
                    .takeIf { part > 0 }
            }
    }

/** The name of a spending category that is not one of the user's own. */
fun otherSpendingName(categoryId: String?) =
    when (categoryId) {
        CARD_BILL_CATEGORY -> "Card bill"
        LENT_CATEGORY -> "Lent"
        REPAID_CATEGORY -> "Paid back"
        else -> "Written off"
    }

/** The time filter on the home dashboard. */
enum class Period(
    val label: String,
) {
    MONTH("Month"),
    LAST_MONTH("Last month"),
    YEAR("Year"),
    ALL("All"),
    ;

    fun includes(
        date: String,
        today: LocalDate,
    ): Boolean =
        when (this) {
            MONTH -> date.startsWith(YearMonth.from(today).toString())
            LAST_MONTH -> date.startsWith(YearMonth.from(today).minusMonths(1).toString())
            YEAR -> date.startsWith("${today.year}-")
            ALL -> true
        }
}

/** The entries that make up spending, including refunds that reduce it. */
fun spendingEntries(operations: List<Operation>) = operations.filter { !it.deleted && it.kind in spendingKinds }

/**
 * Spending per category, largest first. A null category is money written off as not coming
 * back. Categories whose refunds cancel the spending are left out.
 */
fun spendingByCategory(operations: List<Operation>): List<Pair<String?, Long>> =
    spendingEntries(operations)
        .groupBy { it.categoryId }
        .map { (category, entries) -> category to totalSpent(entries) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }

/** Spending in each of the last [months] months, oldest first, ending with this month. */
fun monthlySpending(
    operations: List<Operation>,
    today: LocalDate,
    months: Int = 6,
): List<Pair<YearMonth, Long>> =
    (months - 1 downTo 0).map { back ->
        val month = YearMonth.from(today).minusMonths(back.toLong())
        month to totalSpent(operations.filter { it.entryDate.startsWith(month.toString()) })
    }

/** A short rupee amount for chart labels, such as ₹12.5k or ₹3.2L. */
fun compactAmount(amountMinor: Long): String {
    val rupees = amountMinor / 100.0
    val size = kotlin.math.abs(rupees)
    val (value, unit) =
        when {
            size >= 10_000_000 -> rupees / 10_000_000 to "Cr"
            size >= 100_000 -> rupees / 100_000 to "L"
            size >= 1_000 -> rupees / 1_000 to "k"
            else -> rupees to ""
        }
    val text = String.format(java.util.Locale.US, "%.1f", value).removeSuffix(".0")
    return "₹$text$unit"
}
