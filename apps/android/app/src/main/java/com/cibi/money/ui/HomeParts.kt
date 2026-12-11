@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Card
import com.cibi.money.data.Operation
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.cardAvailable
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val fullMonth = DateTimeFormatter.ofPattern("MMMM")

/** Where the home page can lead. */
class HomeActions(
    val onPay: (Card) -> Unit,
    val onAccounts: () -> Unit,
    val onCards: () -> Unit,
    val onBudgets: () -> Unit,
    val onLoans: () -> Unit,
    val onInvestments: () -> Unit,
)

@Composable
fun BalanceCard(
    availableMinor: Long,
    cardOwedMinor: Long?,
    incomeMinor: Long,
    spentMinor: Long,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Apple.cellShape)
            .background(Brush.linearGradient(listOf(Color(0xFF5856D6), Color(0xFF7B3FC4))))
            .padding(20.dp),
    ) {
        Text("Total you have", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        Text(formatAmountMinor(availableMinor), style = MaterialTheme.typography.displaySmall, color = Color.White)
        Spacer(Modifier.height(16.dp))
        if (cardOwedMinor != null) {
            Row {
                Figure("Credit card balance", cardOwedMinor, Modifier.weight(1f))
                Figure("Left after paying it", availableMinor - cardOwedMinor, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        Row {
            Figure("Income this month", incomeMinor, Modifier.weight(1f))
            Figure("Spent this month", spentMinor, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Figure(
    label: String,
    amountMinor: Long,
    modifier: Modifier,
    amountStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
        Text(formatAmountMinor(amountMinor), style = amountStyle, color = Color.White)
    }
}

/** A card with its bill and repay date, and a Pay button when something is owed. */
@Composable
fun CardDueRow(
    card: Card,
    operations: List<Operation>,
    today: LocalDate,
    onOpen: () -> Unit,
    onPay: () -> Unit,
) {
    val owed = cardOwed(card, operations)
    val billed = cardBilledAmount(card, operations, today)
    val due = cardDueDate(card, today)
    val overdue = billed > 0 && due.isBefore(today)
    CellRow(onClick = onOpen) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(card.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (billed > 0) {
                    "Bill ${formatAmountMinor(billed)} · ${if (overdue) "overdue since" else "repay by"} ${readableDate(due.toString())}"
                } else {
                    "Owe ${formatAmountMinor(owed)} · no bill due"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
            )
            cardAvailable(card, operations)?.let {
                Text(
                    "${formatAmountMinor(it)} available of ${formatAmountMinor(card.limitMinor)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Apple.colors.secondaryLabel,
                )
            }
        }
        if (owed > 0) TintedButton(onClick = onPay) { Text("Pay") }
    }
}

/** A month's total to pay in white on its own colour, then each thing in it by due date. */
@Composable
fun UpcomingMonth(
    month: YearMonth,
    payments: List<UpcomingPayment>,
    today: LocalDate,
    actions: HomeActions,
) {
    val name = month.format(fullMonth)
    SectionHeader(if (month == YearMonth.from(today)) "Still to pay in $name" else "Coming up in $name")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Apple.cellShape)
            .background(Brush.linearGradient(listOf(Color(0xFFB45309), Color(0xFFC2410C))))
            .padding(20.dp),
    ) {
        Figure("Total to pay", payments.sumOf { it.amountMinor }, Modifier, MaterialTheme.typography.displaySmall)
    }
    Spacer(Modifier.height(12.dp))
    InsetGroup {
        payments.forEachIndexed { index, payment ->
            if (index > 0) CellDivider()
            val overdue = payment.dueOn.isBefore(today)
            val date = readableDate(payment.dueOn.toString())
            ValueRow(
                payment.name,
                value = formatAmountMinor(payment.amountMinor),
                detail =
                    (if (overdue) "Overdue since $date" else "Pay by $date") +
                        if (payment.emiMinor > 0) " · EMI ${formatAmountMinor(payment.emiMinor)}" else "",
                detailColor = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
                chevron = true,
                onClick = if (payment.card != null) actions.onCards else actions.onLoans,
            )
        }
    }
}
