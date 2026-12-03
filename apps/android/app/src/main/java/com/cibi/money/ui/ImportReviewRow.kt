@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionFooter(
            "Line ${line.lineNumber} · ${reviewed.date ?: "Invalid date"} · " +
                (reviewed.amountMinor?.let(::formatAmountMinor) ?: "Invalid amount"),
        )
        reviewed.error?.let { SectionFooter(it, color = Apple.colors.red) }
        SheetField(choice.dateText ?: line.date.orEmpty(), { onChange(choice.copy(dateText = it, selected = false)) }, "Date YYYY-MM-DD")
        SheetField(
            choice.descriptionText ?: line.description,
            { onChange(choice.copy(descriptionText = it, selected = false)) },
            "Description",
        )
        SheetField(
            choice.amountText ?: line.amountMinor
                ?.let {
                    java.math.BigDecimal
                        .valueOf(it, 2)
                        .toPlainString()
                }.orEmpty(),
            { onChange(choice.copy(amountText = it, selected = false)) },
            "Amount (+ in, − out)",
        )
        InsetGroup {
            ChoiceField("Classify as", choice.kind, kindOptions) {
                onChange(choice.copy(kind = it, categoryId = null, selected = false))
            }
            CellDivider()
            ChoiceField("Account or card", choice.source, sourceOptions) { onChange(choice.copy(source = it, selected = false)) }
            CellDivider()
            if (choice.kind == "transfer") {
                ChoiceField(
                    "Other account",
                    choice.otherAccountId,
                    accounts.filter { it.archivedAt == null }.map { it.id to it.name },
                ) { onChange(choice.copy(otherAccountId = it, selected = false)) }
            } else {
                val categoryKind = if (choice.kind == "income") "income" else "expense"
                ChoiceField(
                    "Category",
                    choice.categoryId,
                    categories.filter { it.kind == categoryKind && it.archivedAt == null }.map { it.id to it.name },
                ) { onChange(choice.copy(categoryId = it, selected = false)) }
            }
            if (duplicate) {
                CellDivider()
                NoteRow("Possible duplicate: same source, date, amount and description.", Apple.colors.red)
                CellDivider()
                ToggleRow("Import anyway", choice.overrideDuplicate) {
                    onChange(choice.copy(overrideDuplicate = it, selected = false))
                }
            }
            CellDivider()
            ToggleRow(
                "Include in import",
                choice.selected,
                enabled = candidate != null && (!duplicate || choice.overrideDuplicate),
            ) { onChange(choice.copy(selected = it)) }
        }
        if (candidate == null && line.error == null) SectionFooter("Choose a valid type, account and category.")
    }
}
