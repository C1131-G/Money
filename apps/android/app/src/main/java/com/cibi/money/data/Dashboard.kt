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
        CARD_OLD_DEBT,
        "debt_interest_charge",
        "debt_writeoff",
    )

/** The category spending on [cardDebtPaid] is listed under. */
const val CARD_BILL_CATEGORY = "card-bill"
internal const val CARD_OLD_DEBT = "card_old_debt"

/**
 * Debt already on a card when it was added has no purchases here, so paying it is the only time it
 * can count as spending. Returns that part of each card payment, oldest payments first, to be
 * summed along with the entries. Later payments only pay for purchases already counted.
 */
fun cardDebtPaid(
    cards: List<Card>,
    operations: List<Operation>,
): List<Operation> =
    cards.flatMap { card ->
        var unpaid = card.openingOwedMinor
        operations
            .filter { !it.deleted && it.cardId == card.id && it.kind == "card_payment" }
            .sortedWith(compareBy<Operation> { it.entryDate }.thenBy { it.createdAt })
            .mapNotNull { payment ->
                val part = minOf(unpaid, payment.amountMinor)
                unpaid -= part
                payment
                    .copy(kind = CARD_OLD_DEBT, amountMinor = part, categoryId = CARD_BILL_CATEGORY, note = "${card.name} bill")
                    .takeIf { part > 0 }
            }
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
