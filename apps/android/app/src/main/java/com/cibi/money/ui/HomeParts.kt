@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Card
import com.cibi.money.data.EntryMode
import com.cibi.money.data.Operation
import com.cibi.money.data.cardAvailable
import com.cibi.money.data.cardBilledAmount
import com.cibi.money.data.cardDueDate
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate

/** Where the home page can lead. */
class HomeActions(
    val onStart: (EntryStart) -> Unit,
    val onInvest: () -> Unit,
    val onPayAnyCard: () -> Unit,
    val onPay: (Card) -> Unit,
    val onAccounts: () -> Unit,
    val onCards: () -> Unit,
    val onBudgets: () -> Unit,
    val onLending: () -> Unit,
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
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
        Text(formatAmountMinor(amountMinor), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

private class Shortcut(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** Everything that can be recorded, each one tap from the home page. */
@Composable
fun QuickActions(actions: HomeActions) {
    val shortcuts =
        listOf(
            Shortcut("Spent", Icons.Rounded.ArrowUpward) { actions.onStart(EntryStart(EntryMode.SPEND)) },
            Shortcut("Income", Icons.Rounded.ArrowDownward) { actions.onStart(EntryStart(EntryMode.INCOME)) },
            Shortcut("Transfer", Icons.Rounded.SwapHoriz) { actions.onStart(EntryStart(EntryMode.TRANSFER)) },
            Shortcut("Pay card", Icons.Rounded.CreditCard, actions.onPayAnyCard),
            Shortcut("Lend", Icons.Rounded.CallMade) { actions.onStart(EntryStart(EntryMode.LEND)) },
            Shortcut("Borrow", Icons.Rounded.CallReceived) { actions.onStart(EntryStart(EntryMode.BORROW)) },
            Shortcut("Settle", Icons.Rounded.Handshake, actions.onLending),
            Shortcut("Invest", Icons.AutoMirrored.Rounded.TrendingUp, actions.onInvest),
        )
    InsetGroup {
        Column(Modifier.padding(vertical = 8.dp)) {
            shortcuts.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { shortcut ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(Apple.controlShape)
                                .clickable(role = Role.Button, onClick = shortcut.onClick)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(shortcut.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(shortcut.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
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
