@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
) {
    var month by remember { mutableStateOf(YearMonth.now().toString()) }
    var editing by remember { mutableStateOf<Category?>(null) }
    val validMonth = runCatching { YearMonth.parse(month) }.isSuccess
    val current = budgets.filter { it.month == month }
    val planned = current.sumOf { it.limitMinor }
    val spent = current.sumOf { budgetSpent(it, operations) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Budgets", style = MaterialTheme.typography.headlineMedium)
        AppleTextField(month, { month = it }, label = { Text("Month YYYY-MM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (!validMonth) Text("Enter a valid month.", color = Apple.colors.red)
        Text("Planned ${formatAmountMinor(planned)} · Spent ${formatAmountMinor(spent)}")
        Text("Remaining ${formatAmountMinor(planned - spent)}", style = MaterialTheme.typography.titleLarge)
        Text("Spending includes expenses minus refunds in the same category and month.", color = Apple.colors.secondaryLabel)
        HorizontalDivider()
        categories
            .filter { it.kind == "expense" && (it.archivedAt == null || current.any { budget -> budget.categoryId == it.id }) }
            .forEach { category ->
                val budget = current.firstOrNull { it.categoryId == category.id }
                val used = budget?.let { budgetSpent(it, operations) } ?: 0L
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(category.name, style = MaterialTheme.typography.titleMedium)
                        Text("${formatAmountMinor(used)} of ${budget?.let { formatAmountMinor(it.limitMinor) } ?: "No budget"}")
                        if (budget?.pending == true) {
                            Text(if (budget.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
                        }
                    }
                    TextButton(enabled = validMonth, onClick = { editing = category }) { Text(if (budget == null) "Set" else "Edit") }
                }
                if (budget?.conflict == true) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "budget", budget.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "budget", budget.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
                HorizontalDivider()
            }
    }
    editing?.let { category ->
        val existing = current.firstOrNull { it.categoryId == category.id }
        BudgetEditor(category.name, existing, onDismiss = { editing = null }, onSave = { limit ->
            submit { repository.setBudget(ownerId, category.id, month, limit) }
            editing = null
        })
    }
}

@Composable
private fun BudgetEditor(
    categoryName: String,
    existing: Budget?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var amount by remember(existing?.id) { mutableStateOf(existing?.limitMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "") }
    val limit = parseSignedAmountMinor(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$categoryName budget") },
        text = { AppleTextField(amount, { amount = it }, label = { Text("Monthly limit in ₹") }, singleLine = true) },
        confirmButton = { TextButton(enabled = limit != null && limit >= 0, onClick = { onSave(requireNotNull(limit)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
