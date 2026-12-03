@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.ImportChoice
import com.cibi.money.data.StatementLine
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.operationForImport
import com.cibi.money.data.reviewedLine

@Composable
fun ImportReviewRow(
    ownerId: String,
    line: StatementLine,
    choice: ImportChoice,
    accounts: List<Account>,
    cards: List<Card>,
    categories: List<Category>,
    duplicate: Boolean,
    onChange: (ImportChoice) -> Unit,
) {
    val candidate = operationForImport(ownerId, line, choice)
    val reviewed = reviewedLine(line, choice)
    val kindOptions =
        listOf(
            "expense" to "Expense",
            "income" to "Income",
            "refund" to "Refund",
            "card_purchase" to "Card purchase",
            "card_refund" to "Card refund",
            "transfer" to "Transfer",
        )
    val sourceOptions =
        accounts.filter { it.archivedAt == null }.map { "account:${it.id}" to it.name } +
            cards.filter { !it.deleted }.map { "card:${it.id}" to "Card: ${it.name}" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Line ${line.lineNumber} · ${reviewed.date ?: "Invalid date"} · ${reviewed.amountMinor?.let(
                ::formatAmountMinor,
            ) ?: "Invalid amount"}",
        )
        if (reviewed.error != null) Text(reviewed.error, color = Apple.colors.red)
        AppleTextField(choice.dateText ?: line.date.orEmpty(), {
            onChange(choice.copy(dateText = it, selected = false))
        }, label = { Text("Date YYYY-MM-DD") }, singleLine = true)
        AppleTextField(choice.descriptionText ?: line.description, {
            onChange(choice.copy(descriptionText = it, selected = false))
        }, label = { Text("Description") }, singleLine = true)
        AppleTextField(
            choice.amountText ?: line.amountMinor
                ?.let {
                    java.math.BigDecimal
                        .valueOf(it, 2)
                        .toPlainString()
                }.orEmpty(),
            {
                onChange(choice.copy(amountText = it, selected = false))
            },
            label = { Text("Signed amount (+ in, − out)") },
            singleLine = true,
        )
        ChoiceField("Classify as", choice.kind, kindOptions) { onChange(choice.copy(kind = it, categoryId = null, selected = false)) }
        ChoiceField("Account or card", choice.source, sourceOptions) { onChange(choice.copy(source = it, selected = false)) }
        if (choice.kind ==
            "transfer"
        ) {
            ChoiceField(
                "Other account",
                choice.otherAccountId,
                accounts
                    .filter {
                        it.archivedAt == null
                    }.map { it.id to it.name },
            ) { onChange(choice.copy(otherAccountId = it, selected = false)) }
        }
        if (choice.kind != "transfer") {
            val categoryKind = if (choice.kind == "income") "income" else "expense"
            ChoiceField(
                "Category",
                choice.categoryId,
                categories.filter { it.kind == categoryKind && it.archivedAt == null }.map {
                    it.id to
                        it.name
                },
            ) { onChange(choice.copy(categoryId = it, selected = false)) }
        }
        if (duplicate) {
            Text("Possible duplicate: same source, date, amount, and description.", color = Apple.colors.red)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = choice.overrideDuplicate,
                    onCheckedChange = { onChange(choice.copy(overrideDuplicate = it, selected = false)) },
                )
                Text("Import anyway")
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = choice.selected, enabled = candidate != null && (!duplicate || choice.overrideDuplicate), onCheckedChange = {
                onChange(choice.copy(selected = it))
            })
            Text("Include in import")
        }
        if (candidate == null && line.error == null) Text("Choose a valid type, source, and category.", color = Apple.colors.secondaryLabel)
        HorizontalDivider()
    }
}
