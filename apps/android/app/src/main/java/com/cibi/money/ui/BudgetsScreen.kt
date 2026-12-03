@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.cibi.money.data.Budget
import com.cibi.money.data.Category
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.budgetSpent
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.parseSignedAmountMinor
import java.math.BigDecimal
import java.time.YearMonth

@Composable
fun BudgetsScreen(
    ownerId: String,
    categories: List<Category>,
    budgets: List<Budget>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var editing by remember { mutableStateOf<Category?>(null) }
    val current = budgets.filter { it.month == month && (!it.deleted || it.conflict) }
    val planned = current.sumOf { it.limitMinor }
    val spent = current.sumOf { budgetSpent(it, operations) }
    val listed =
        categories.filter {
            it.kind == "expense" &&
                !it.deleted &&
                (it.archivedAt == null || current.any { budget -> budget.categoryId == it.id })
        }
    Page("Budgets", "Monthly limits by category.", onBack = onBack) {
        item { MonthStepper(YearMonth.parse(month)) { month = it.toString() } }
        item {
            SectionHeader("This month")
            InsetGroup {
                ValueRow("Planned", formatAmountMinor(planned))
                CellDivider()
                ValueRow("Spent", formatAmountMinor(spent))
                CellDivider()
                ValueRow("Remaining", formatAmountMinor(planned - spent))
            }
            SectionFooter("Spending is expenses minus refunds in the same category and month.")
        }
        item {
            SectionHeader("Categories")
            InsetGroup {
                if (listed.isEmpty()) NoteRow("Add an expense category first.")
                listed.forEachIndexed { index, category ->
                    val budget = current.firstOrNull { it.categoryId == category.id }
                    val used = budget?.let { budgetSpent(it, operations) } ?: 0L
                    if (index > 0) CellDivider()
                    ValueRow(
                        category.name,
                        value = budget?.let { formatAmountMinor(it.limitMinor) } ?: "Set",
                        detail = budget?.let { "${formatAmountMinor(used)} spent" },
                        detailColor = if (budget != null && used > budget.limitMinor) Apple.colors.red else Apple.colors.secondaryLabel,
                        chevron = true,
                        onClick = { editing = category },
                    )
                    if (budget != null) {
                        SyncRows(
                            budget.pending,
                            budget.conflict,
                            onKeepMine = { submit { repository.resolveConflict(ownerId, "budget", budget.id, true) } },
                            onUseCloud = { submit { repository.resolveConflict(ownerId, "budget", budget.id, false) } },
                        )
                    }
                }
            }
        }
    }
    editing?.let { category ->
        val existing = current.firstOrNull { it.categoryId == category.id }
        BudgetEditor(
            category.name,
            existing,
            onDismiss = { editing = null },
            onSave = { limit ->
                submit { repository.setBudget(ownerId, category.id, month, limit) }
                editing = null
            },
            onDelete =
                existing?.let { budget ->
                    {
                        submit { repository.deletion.budget(budget) }
                        editing = null
                    }
                },
        )
    }
}

@Composable
private fun BudgetEditor(
    categoryName: String,
    existing: Budget?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var amount by remember(existing?.id) { mutableStateOf(existing?.limitMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "") }
    val limit = parseSignedAmountMinor(amount)
    EditSheet(
        title = "$categoryName budget",
        saveEnabled = limit != null && limit >= 0,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = { onSave(requireNotNull(limit)) },
    ) {
        SheetField(amount, { amount = it }, "Monthly limit (₹)", KeyboardType.Decimal)
    }
}
