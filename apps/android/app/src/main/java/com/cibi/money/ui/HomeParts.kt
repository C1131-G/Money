@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import com.cibi.money.data.PaymentMonth
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayMonth = DateTimeFormatter.ofPattern("d MMM")
private val dueMonthLabel = DateTimeFormatter.ofPattern("MMMM")

/** Where the home page can lead. */
class HomeActions(
    val onPayDue: (UpcomingPayment) -> Unit,
    val onAccounts: () -> Unit,
    val onCards: () -> Unit,
    val onLoans: () -> Unit,
    val onInvestments: () -> Unit,
)

@Composable
internal fun BalanceCard(
    availableMinor: Long,
    /** The next card bill and its due date, when there is one. */
    cardBill: Pair<LocalDate, Long>?,
    dueMonth: PaymentMonth?,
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
        dueMonth?.let { dues ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure("Due in ${dues.month.format(dueMonthLabel)}", dues.unpaidMinor, Modifier.weight(1f))
                Figure("Left after dues", dues.balanceAfter(availableMinor), Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        cardBill?.let { (due, billMinor) ->
            Text(
                "Next card bill · ${due.format(dayMonth)}: ${formatAmountMinor(billMinor)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
            )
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
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
        Text(formatAmountMinor(amountMinor), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}
