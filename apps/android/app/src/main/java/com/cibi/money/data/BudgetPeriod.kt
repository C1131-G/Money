package com.cibi.money.data

import java.time.LocalDate
import java.time.YearMonth

const val DEFAULT_BUDGET_START_DAY = 11

/** The days [month]'s budget covers: from [startDay] up to the day before it comes round again. */
fun budgetPeriod(
    month: YearMonth,
    startDay: Int,
): ClosedRange<LocalDate> {
    fun start(of: YearMonth) = of.atDay(startDay.coerceAtMost(of.lengthOfMonth()))
    return start(month)..start(month.plusMonths(1)).minusDays(1)
}

/** The month whose budget [date] falls in. */
fun budgetMonth(
    date: LocalDate,
    startDay: Int,
): YearMonth {
    val month = YearMonth.from(date)
    return if (date < budgetPeriod(month, startDay).start) month.minusMonths(1) else month
}
