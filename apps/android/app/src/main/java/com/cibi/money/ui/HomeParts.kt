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
import androidx.compose.ui.unit.dp
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayMonth = DateTimeFormatter.ofPattern("d MMM")

/** Where the home page can lead. */
class HomeActions(
    val onPayDue: (UpcomingPayment) -> Unit,
    val onAccounts: () -> Unit,
    val onCards: () -> Unit,
    val onBudgets: () -> Unit,
    val onLoans: () -> Unit,
    val onInvestments: () -> Unit,
)

/** What the home page says about the cards: the next bill and its date, and the limit still free. */
data class CardFigures(
    val bill: Pair<LocalDate, Long>?,
    val limitLeftMinor: Long?,
    val limitMinor: Long,
)

@Composable
fun BalanceCard(
    availableMinor: Long,
    cards: CardFigures?,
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
        if (cards != null) {
            val billMinor = cards.bill?.second ?: 0
            Row {
                val by = cards.bill?.let { " by ${it.first.format(dayMonth)}" }.orEmpty()
                Figure("Card bill to pay$by", billMinor, Modifier.weight(1f))
                Figure("Left after paying it", availableMinor - billMinor, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            cards.limitLeftMinor?.let {
                Figure("Card limit left of ${formatAmountMinor(cards.limitMinor)}", it, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }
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
