package com.cibi.money.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class DueReminder(
    val key: String,
    val title: String,
    val detail: String,
)

fun dueReminders(
    today: LocalDate,
    advanceDays: Int,
    debts: List<Debt>,
    cards: List<Card>,
    operations: List<Operation>,
): List<DueReminder> {
    if (advanceDays < 0) return emptyList()
    val due = mutableListOf<DueReminder>()
    val currentOperations = operations.filter { it.entryDate <= today.toString() }
    debts.filter { !it.deleted && !it.defaulted && it.dueOn != null }.forEach { debt ->
        val date = LocalDate.parse(requireNotNull(debt.dueOn))
        val days = ChronoUnit.DAYS.between(today, date).toInt()
        if (days in setOf(0, advanceDays) && outstanding(debt, currentOperations) > 0) {
            due +=
                DueReminder(
                    "debt:${debt.id}:$date:$days",
                    if (debt.kind == "lent") "Collection due from ${debt.name}" else "${debt.name} payment due",
                    "${formatAmountMinor(outstanding(debt, currentOperations))} due $date",
                )
        }
    }
    cards.filter { !it.deleted }.forEach { card ->
        val date = cardDueDate(card, today)
        val days = ChronoUnit.DAYS.between(today, date).toInt()
        val billed = cardBilledAmount(card, currentOperations, today)
        if (days in setOf(0, advanceDays) && billed > 0) {
            due += DueReminder("card:${card.id}:$date:$days", "${card.name} card payment due", "${formatAmountMinor(billed)} due $date")
        }
    }
    return due
}

fun recurringReminders(
    today: LocalDate,
    advanceDays: Int,
    templates: List<RecurringTemplate>,
    decisions: List<RecurringDecision>,
): List<DueReminder> {
    if (advanceDays < 0) return emptyList()
    val decided = decisions.map { it.id }.toSet()
    return templates.filter { !it.archived }.flatMap { template ->
        occurrences(template, today.plusDays(advanceDays.toLong()))
            .filter { it == today || it == today.plusDays(advanceDays.toLong()) }
            .filter { occurrenceId(template.id, it.toString()) !in decided }
            .map { due ->
                DueReminder(
                    "recurring:${template.id}:$due:${if (due == today) 0 else advanceDays}",
                    "${template.name} needs confirmation",
                    "Expected ${formatAmountMinor(template.amountMinor)} on $due",
                )
            }
    }
}
