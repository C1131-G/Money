@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Operation
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.investmentKinds
import com.cibi.money.data.withdrawKinds

/** The names an entry refers to, by id. */
class EntryNames(
    val accounts: Map<String, String>,
    val categories: Map<String, String>,
    val debts: Map<String, String>,
    val cards: Map<String, String>,
)

private val moneyIn =
    setOf("income", "refund", "card_refund", "borrow", "debt_collection", "debt_interest_received", "adjustment_in") +
        withdrawKinds

// Money that only moves between your own places is neither earned nor spent.
private val moneyMoved = setOf("transfer", "card_payment", "card_cash")

/** One entry in a list: what it was, where it went, and the amount. */
@Composable
fun EntryRow(
    operation: Operation,
    names: EntryNames,
    onClick: () -> Unit,
) {
    val person = operation.debtId?.let(names.debts::get)
    val card = operation.cardId?.let(names.cards::get)
    val from = operation.fromAccountId?.let(names.accounts::get)
    val to = operation.toAccountId?.let(names.accounts::get)
    val category = operation.categoryId?.let(names.categories::get)
    val title =
        when (operation.kind) {
            "transfer" -> "$from → $to"
            "card_payment" -> "Paid ${card ?: "card"}"
            "card_cash" -> "${card ?: "Card"} → $to"
            "lend" -> "Lent to ${person ?: "someone"}"
            "borrow" -> "Borrowed from ${person ?: "someone"}"
            "debt_collection" -> "${person ?: "Someone"} paid you back"
            "debt_payment" -> "Paid ${person ?: "someone"} back"
            in investmentKinds -> operation.note.ifBlank { entryTitle(operation.kind) }
            else -> category ?: entryTitle(operation.kind)
        }
    val detail =
        listOfNotNull(
            when (operation.kind) {
                "transfer" -> "Transfer"
                "card_payment" -> from
                "card_cash" -> "Cash from card"
                in investmentKinds -> entryTitle(operation.kind)
                "lend", "borrow", "debt_payment", "debt_collection", "debt_interest_received" ->
                    (card ?: from)?.let { "From $it" } ?: to?.let { "Into $it" }
                else -> card ?: from ?: to
            },
            "Refund".takeIf { operation.kind.endsWith("refund") },
            "${operation.emiMonths} month EMI".takeIf { operation.emiMonths > 0 },
            "Interest".takeIf { "interest" in operation.kind },
            person.takeIf { operation.kind == "debt_writeoff" || "interest" in operation.kind },
            operation.note.ifBlank { null }.takeIf { operation.kind !in investmentKinds },
            "Waiting to sync".takeIf { operation.pending && !operation.conflict },
        ).joinToString(" · ")
    val incoming = operation.kind in moneyIn
    val sign =
        when {
            operation.kind in moneyMoved -> ""
            incoming -> "+"
            else -> "−"
        }
    CellRow(onClick = onClick) {
        EntryIcon(icon(operation.kind, incoming))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Apple.colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            sign + formatAmountMinor(operation.amountMinor),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (incoming) Apple.colors.green else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EntryIcon(icon: ImageVector) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(Apple.colors.fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

private fun icon(
    kind: String,
    incoming: Boolean,
): ImageVector =
    when {
        kind in investmentKinds -> Icons.AutoMirrored.Rounded.TrendingUp
        kind == "transfer" -> Icons.Rounded.SwapHoriz
        kind.startsWith("card") -> Icons.Rounded.CreditCard
        kind == "lend" || kind == "borrow" || kind.startsWith("debt") -> Icons.Rounded.People
        kind.startsWith("adjustment") -> Icons.Rounded.Tune
        incoming -> Icons.Rounded.ArrowDownward
        else -> Icons.Rounded.ArrowUpward
    }
