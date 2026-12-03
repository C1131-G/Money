package com.cibi.money.data

import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

fun recurringDate(
    start: LocalDate,
    cadence: String,
    index: Long,
): LocalDate {
    require(index >= 0)
    return when (cadence) {
        "daily" -> start.plusDays(index)
        "weekly" -> start.plusWeeks(index)
        "monthly" -> {
            val month = YearMonth.from(start).plusMonths(index)
            month.atDay(start.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
        }
        "yearly" -> {
            val year = start.year + index.toInt()
            val month = YearMonth.of(year, start.month)
            month.atDay(start.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
        }
        else -> error("Unknown schedule")
    }
}

fun occurrences(
    template: RecurringTemplate,
    through: LocalDate,
): List<LocalDate> {
    val start = LocalDate.parse(template.startOn)
    val end = template.endOn?.let(LocalDate::parse)?.coerceAtMost(through) ?: through
    if (template.archived || start.isAfter(end)) return emptyList()
    return generateSequence(0L) { it + 1 }
        .map { recurringDate(start, template.cadence, it) }
        .takeWhile { !it.isAfter(end) }
        .toList()
}

fun occurrenceId(
    templateId: String,
    scheduledOn: String,
): String = UUID.nameUUIDFromBytes("recurring:$templateId:$scheduledOn".toByteArray(StandardCharsets.UTF_8)).toString()

fun occurrenceOperationId(
    templateId: String,
    scheduledOn: String,
): String = UUID.nameUUIDFromBytes("recurring-operation:$templateId:$scheduledOn".toByteArray(StandardCharsets.UTF_8)).toString()
