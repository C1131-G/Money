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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Budget
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Operation
import com.cibi.money.data.budgetMonth
import com.cibi.money.data.budgetPeriod
import com.cibi.money.data.budgetSpent
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.otherSpendingName
import com.cibi.money.data.spendingByCategory
import com.cibi.money.data.spendingOperations
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** Every budget, for the pages and sheets that show what is left. */
val LocalBudgets = compositionLocalOf { emptyList<Budget>() }

/** What is left of a limit in large type, over a bar of how much is used. Red once it is passed. */
@Composable
fun BudgetMeter(
    title: String,
    limitMinor: Long,
    spentMinor: Long,
    suffix: String = "",
    onClick: (() -> Unit)? = null,
) {
    val left = limitMinor - spentMinor
    val color =
        when {
            left < 0 -> Apple.colors.red
            spentMinor >= limitMinor * 0.8 -> Apple.colors.orange
            else -> Apple.colors.green
        }
    CellRow(onClick = onClick) {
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
                "${formatAmountMinor(
                    spentMinor,
                )} of ${formatAmountMinor(limitMinor)} spent · ${(100.0 * spentMinor / maxOf(limitMinor, 1)).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = Apple.colors.secondaryLabel,
            )
        }
    }
}

/** The whole budget in white on its own colour, so it is seen first. Red once it is passed. */
@Composable
private fun BudgetTotal(
    dates: String,
    limitMinor: Long,
    spentMinor: Long,
    unplannedMinor: Long,
) {
    val left = limitMinor - spentMinor
    val colors = if (left < 0) listOf(Color(0xFFC62828), Color(0xFFAD1457)) else listOf(Color(0xFF0F766E), Color(0xFF0E7490))
    val soft = Color.White.copy(alpha = 0.85f)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Apple.cellShape)
            .background(Brush.linearGradient(colors))
            .padding(20.dp),
    ) {
        Text("Budget $dates", style = MaterialTheme.typography.bodySmall, color = soft)
        Spacer(Modifier.height(8.dp))
        Text(
            if (left <
                0
            ) {
                "Over planned budget by"
            } else {
                "Left in planned budget"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = soft,
        )
        Text(formatAmountMinor(kotlin.math.abs(left)), style = MaterialTheme.typography.displaySmall, color = Color.White)
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.White.copy(alpha = 0.3f)),
        ) {
            val used = (spentMinor.toFloat() / maxOf(limitMinor, 1)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(used).fillMaxHeight().background(Color.White))
        }
        Spacer(Modifier.height(12.dp))
        Row {
            listOf(
                "Planned spending" to spentMinor,
                "Budget limit" to limitMinor,
            ).forEach { (label, amountMinor) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = soft)
                    Text(formatAmountMinor(amountMinor), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
        }
        if (unplannedMinor > 0) {
            Spacer(Modifier.height(12.dp))
            Text("Unplanned expenses  ${formatAmountMinor(unplannedMinor)}", style = MaterialTheme.typography.bodyMedium, color = soft)
            Text(
                "Total spent  ${formatAmountMinor(spentMinor + unplannedMinor)}",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
    }
}

/** Spending in a category that has no budget, marked orange so it stands apart. */
@Composable
private fun UnplannedRow(
    name: String,
    amountMinor: Long,
    onClick: (() -> Unit)?,
) {
    CellRow(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text("No budget", style = MaterialTheme.typography.bodySmall, color = Apple.colors.orange)
        }
        Text(
            formatAmountMinor(amountMinor),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Apple.colors.orange,
        )
    }
}

/**
 * A month's budget: the total, what each category has spent and has left, then the spending in
 * categories with no budget, with a button that sends all of it as one picture.
 */
@Composable
fun BudgetSummary(
    month: YearMonth,
    startDay: Int,
    budgets: List<Budget>,
    categories: List<Category>,
    cards: List<Card>,
    operations: List<Operation>,
    onEdit: ((Category) -> Unit)? = null,
    below: @Composable (Budget) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picture = rememberGraphicsLayer()
    val page = MaterialTheme.colorScheme.background
    val period = budgetPeriod(month, startDay)
    val dates = "${readableDate(period.start.toString())} – ${readableDate(period.endInclusive.toString())}"
    val lines =
        budgets
            .map { it to budgetSpent(it, operations, startDay) }
            .sortedByDescending { (budget, spent) -> spent.toDouble() / maxOf(budget.limitMinor, 1) }
    val budgeted = budgets.filter { !it.deleted }.map { it.categoryId }.toSet()
    val unplanned =
        spendingByCategory(
            spendingOperations(cards, operations).filter {
                it.entryDate in period.start.toString()..period.endInclusive.toString()
            },
        ).filter { it.first !in budgeted }
    val unplannedMinor = unplanned.sumOf { it.second }
    Column(
        Modifier.drawWithContent {
            picture.record { this@drawWithContent.drawContent() }
            drawLayer(picture)
        },
    ) {
        BudgetTotal(dates, budgets.sumOf { it.limitMinor }, lines.sumOf { it.second }, unplannedMinor)
        val over = lines.count { (budget, spent) -> spent > budget.limitMinor }
        SectionHeader("Planned categories", trailing = if (over > 0) "$over over limit" else "By % used")
        InsetGroup {
            lines.forEachIndexed { index, (budget, spent) ->
                val category = categories.firstOrNull { it.id == budget.categoryId }
                if (index > 0) CellDivider()
                BudgetMeter(
                    category?.name ?: "Category",
                    budget.limitMinor,
                    spent,
                    onClick = if (category != null && onEdit != null) ({ onEdit(category) }) else null,
                )
                below(budget)
            }
        }
        if (unplanned.isNotEmpty()) {
            SectionHeader("Unplanned expenses", trailing = formatAmountMinor(unplannedMinor))
            InsetGroup {
                unplanned.forEachIndexed { index, (categoryId, amountMinor) ->
                    val category = categories.firstOrNull { it.id == categoryId }
                    if (index > 0) CellDivider()
                    UnplannedRow(
                        category?.name ?: otherSpendingName(categoryId),
                        amountMinor,
                        onClick = if (category != null && onEdit != null) ({ onEdit(category) }) else null,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    TintedButton(
        onClick = {
            scope.launch {
                sharePicture(context, picture.toImageBitmap().asAndroidBitmap(), "budget", "Share budget", page.toArgb())
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Share as image") }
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
