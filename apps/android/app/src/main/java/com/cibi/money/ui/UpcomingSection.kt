@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.formatAmountMinor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val fullMonth = DateTimeFormatter.ofPattern("MMMM")
private val shortMonth = DateTimeFormatter.ofPattern("MMM")

/** The total of the next month with something to pay. Tapping it shows each payment under its month. */
@Composable
fun UpcomingSection(
    payments: List<UpcomingPayment>,
    today: LocalDate,
    actions: HomeActions,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val thisMonth = YearMonth.from(today)
    // Anything overdue is to pay now, so it counts in this month.
    val months = payments.groupBy { maxOf(YearMonth.from(it.dueOn), thisMonth) }
    val next = payments.firstOrNull { !it.paid }
    val nextMonth = months.keys.firstOrNull { months.getValue(it).unpaidMinor() > 0 }
    SectionHeader("EMIs and dues")
    InsetGroup {
        CellRow(onClick = { open = !open }) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    nextMonth?.let { "To pay in ${it.format(fullMonth)}" } ?: "Nothing left to pay",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Apple.colors.secondaryLabel,
                )
                Text(
                    formatAmountMinor(months[nextMonth].orEmpty().unpaidMinor()),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                if (next != null) {
                    val overdue = next.dueOn.isBefore(today)
                    Text(
                        "${if (overdue) "Overdue since" else "Next due"} ${readableDate(next.dueOn.toString())}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (overdue) Apple.colors.red else Apple.colors.orange,
                    )
                }
            }
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "Hide details" else "Show details",
                tint = Apple.colors.tertiaryLabel,
            )
        }
    }
    Reveal(open) {
        Column {
            months.forEach { (month, inMonth) ->
                SectionHeader(month.format(fullMonth), trailing = formatAmountMinor(inMonth.unpaidMinor()))
                InsetGroup {
                    inMonth.forEachIndexed { index, payment ->
                        if (index > 0) CellDivider(start = 72.dp)
                        PaymentRow(
                            payment,
                            today,
                            onClick = if (payment.debt != null) actions.onLoans else actions.onCards,
                            onPay = { actions.onPayDue(payment) },
                        )
                    }
                }
            }
        }
    }
}

private fun List<UpcomingPayment>.unpaidMinor() = filter { !it.paid }.sumOf { it.amountMinor }

/** The due date as a calendar tile, the amount and what it is for, then Pay or a tick. */
@Composable
fun PaymentRow(
    payment: UpcomingPayment,
    today: LocalDate,
    onPay: () -> Unit,
    onClick: (() -> Unit)? = null,
) {
    val overdue = !payment.paid && payment.dueOn.isBefore(today)
    val accent =
        when {
            payment.paid -> Apple.colors.green
            overdue -> Apple.colors.red
            else -> MaterialTheme.colorScheme.primary
        }
    CellRow(onClick = onClick) {
        DateTile(payment.dueOn, accent)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                formatAmountMinor(payment.amountMinor),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (payment.paid) Apple.colors.secondaryLabel else MaterialTheme.colorScheme.onSurface,
            )
            Text(payment.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                payment.detail +
                    if (payment.paid) {
                        " · Paid"
                    } else if (overdue) {
                        " · Overdue"
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
            )
        }
        if (payment.paid) {
            Icon(Icons.Filled.Check, contentDescription = "Paid", tint = Apple.colors.green)
        } else {
            TintedButton(onClick = onPay) { Text("Pay") }
        }
    }
}

@Composable
private fun DateTile(
    date: LocalDate,
    accent: Color,
) {
    Column(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(3.dp))
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = accent)
        Text(date.format(shortMonth), style = MaterialTheme.typography.labelSmall, color = accent)
    }
}
