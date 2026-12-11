@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Budget
import com.cibi.money.data.Category
import com.cibi.money.data.Operation
import com.cibi.money.data.budgetMonth
import com.cibi.money.data.budgetPeriod
import com.cibi.money.data.budgetSpent
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate

/** Every budget, for the pages and sheets that show what is left. */
val LocalBudgets = compositionLocalOf { emptyList<Budget>() }

/** What is left of a limit in large type, over a bar of how much is used. Red once it is passed. */
@Composable
fun BudgetMeter(
    title: String,
    limitMinor: Long,
    spentMinor: Long,
    suffix: String = "",
) {
    val left = limitMinor - spentMinor
    val color = if (left < 0) Apple.colors.red else Apple.colors.green
    CellRow {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    (if (left < 0) "Over by ${formatAmountMinor(-left)}" else "${formatAmountMinor(left)} left") + suffix,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Apple.colors.fill),
            ) {
                val used = (spentMinor.toFloat() / maxOf(limitMinor, 1)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(used).fillMaxHeight().background(color))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatAmountMinor(spentMinor)} of ${formatAmountMinor(limitMinor)} spent",
                style = MaterialTheme.typography.bodySmall,
                color = Apple.colors.secondaryLabel,
            )
        }
    }
}

/** This period's budgets on the home page: the total, then each category. */
@Composable
fun HomeBudgets(
    categories: List<Category>,
    operations: List<Operation>,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val startDay = remember { context.budgetStartDay() }
    val month = budgetMonth(LocalDate.now(), startDay)
    val current = LocalBudgets.current.filter { !it.deleted && it.month == month.toString() }
    val lines = current.map { it to budgetSpent(it, operations, startDay) }
    val end = budgetPeriod(month, startDay).endInclusive
    SectionHeader("Budget until ${readableDate(end.toString())}")
    InsetGroup {
        if (lines.isNotEmpty()) {
            BudgetMeter("Total", current.sumOf { it.limitMinor }, lines.sumOf { it.second })
            lines.forEach { (budget, spent) ->
                CellDivider()
                BudgetMeter(categories.firstOrNull { it.id == budget.categoryId }?.name ?: "Category", budget.limitMinor, spent)
            }
            CellDivider()
        }
        ActionCell(if (lines.isEmpty()) "Set a budget" else "Change budgets", onOpen)
    }
}

/** What paying [amountMinor] leaves in the category's budget, shown before it is saved. */
@Composable
fun BudgetPreview(
    category: Category,
    date: LocalDate,
    amountMinor: Long,
    operations: List<Operation>,
) {
    val context = LocalContext.current
    val startDay = remember { context.budgetStartDay() }
    val month = budgetMonth(date, startDay).toString()
    val budget = LocalBudgets.current.firstOrNull { !it.deleted && it.categoryId == category.id && it.month == month }
    if (budget == null) {
        SectionFooter("No budget set for ${category.name}.")
    } else {
        InsetGroup {
            BudgetMeter(
                "${category.name} budget",
                budget.limitMinor,
                budgetSpent(budget, operations, startDay) + amountMinor,
                suffix = if (amountMinor != 0L) " after this" else "",
            )
        }
    }
}
