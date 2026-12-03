package com.cibi.money.data

import java.time.Instant
import java.util.UUID

data class ImportChoice(
    val kind: String,
    val source: String,
    val otherAccountId: String? = null,
    val categoryId: String? = null,
    val selected: Boolean = false,
    val overrideDuplicate: Boolean = false,
    val dateText: String? = null,
    val descriptionText: String? = null,
    val amountText: String? = null,
)

fun reviewedLine(
    line: StatementLine,
    choice: ImportChoice,
): StatementLine {
    val date =
        if (choice.dateText ==
            null
        ) {
            line.date
        } else {
            runCatching {
                java.time.LocalDate
                    .parse(choice.dateText.trim())
                    .toString()
            }.getOrNull()
        }
    val description = choice.descriptionText ?: line.description
    val amount = if (choice.amountText == null) line.amountMinor else parseSignedAmountMinor(choice.amountText)
    val error =
        when {
            date == null -> "Invalid date"
            date >
                java.time.LocalDate
                    .now()
                    .toString()
            -> "Future date"
            description.isBlank() -> "Missing description"
            description.length > 500 -> "Description too long"
            amount == null || amount == 0L -> "Invalid amount"
            else -> null
        }
    return line.copy(date = date, description = description, amountMinor = amount, error = error)
}

fun operationForImport(
    ownerId: String,
    line: StatementLine,
    choice: ImportChoice,
): Operation? {
    val reviewed = reviewedLine(line, choice)
    val amount = reviewed.amountMinor ?: return null
    val date = reviewed.date ?: return null
    if (reviewed.error != null || amount == 0L) return null
    val account = choice.source.removePrefix("account:").takeIf { choice.source.startsWith("account:") }
    val card = choice.source.removePrefix("card:").takeIf { choice.source.startsWith("card:") }
    val kind = choice.kind
    if (kind in setOf("expense", "income", "refund", "transfer") && account == null) return null
    if (kind in setOf("card_purchase", "card_refund") && card == null) return null
    if (kind == "transfer" && (choice.otherAccountId == null || choice.otherAccountId == account)) return null
    if (kind != "transfer" && choice.categoryId == null) return null
    if ((kind in setOf("expense", "card_purchase") && amount >= 0) ||
        (kind in setOf("income", "refund", "card_refund") && amount <= 0)
    ) {
        return null
    }
    val from =
        when (kind) {
            "expense" -> account
            "transfer" -> if (amount < 0) account else choice.otherAccountId
            else -> null
        }
    val to =
        when (kind) {
            "income", "refund" -> account
            "transfer" -> if (amount < 0) choice.otherAccountId else account
            else -> null
        }
    return Operation(
        id = UUID.randomUUID().toString(),
        ownerId = ownerId,
        kind = kind,
        amountMinor = kotlin.math.abs(amount),
        fromAccountId = from,
        toAccountId = to,
        categoryId = if (kind == "transfer") null else choice.categoryId,
        paymentMethod = null,
        note = reviewed.description,
        entryDate = date,
        createdAt = Instant.now().toString(),
        cardId = card,
    )
}

fun importFingerprint(operation: Operation): String =
    listOf(
        operation.entryDate,
        operation.amountMinor.toString(),
        operation.fromAccountId.orEmpty(),
        operation.toAccountId.orEmpty(),
        operation.cardId.orEmpty(),
        normalizedDescription(operation.note),
    ).joinToString("|")
