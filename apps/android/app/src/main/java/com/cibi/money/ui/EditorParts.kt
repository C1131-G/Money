@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalLayoutApi::class)

package com.cibi.money.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Operation
import com.cibi.money.data.cardChoice
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import java.math.BigDecimal
import java.time.LocalDate

/** One thing that can be picked: a name and, under it, an optional amount or hint. */
data class Pick(
    val value: String,
    val title: String,
    val detail: String? = null,
)

/** Open accounts with their balances. [keep] stays listed even when archived. */
@Composable
fun accountPicks(
    accounts: List<Account>,
    keep: Set<String> = emptySet(),
): List<Pick> {
    val balances = LocalAccountBalances.current
    return accounts
        .filter { (!it.deleted && it.archivedAt == null) || it.id in keep }
        .map { Pick(it.id, it.name, balances[it.id]) }
}

fun cardPicks(
    cards: List<Card>,
    operations: List<Operation>,
): List<Pick> =
    cards.filter { !it.deleted }.map {
        Pick(cardChoice(it.id), it.name, "Card · owe ${formatAmountMinor(cardOwed(it, operations))}")
    }

/** Every choice in view at once, wrapping onto new lines. One tap picks it. */
@Composable
fun ChipPicker(
    label: String,
    options: List<Pick>,
    selected: String?,
    onPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Apple.colors.secondaryLabel,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { Chip(it, it.value == selected) { onPick(it.value) } }
        }
        if (options.isEmpty()) Text("Nothing to choose yet.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Chip(
    pick: Pick,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        selected = chosen,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        modifier = Modifier.heightIn(min = 48.dp),
        shape = Apple.controlShape,
        color = if (chosen) MaterialTheme.colorScheme.primary else Apple.colors.cell,
        contentColor = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
            Text(pick.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            pick.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** The amount, large and first. A new entry opens with the number pad already up. */
@Composable
fun AmountField(
    value: String,
    onChange: (String) -> Unit,
    autoFocus: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    val style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 52.sp)
    InsetGroup {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("₹", style = style, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(end = 4.dp))
            BasicTextField(
                value = value,
                // Only what can be part of an amount: digits and one point with two places.
                onValueChange = { text -> if (text.matches(amountText)) onChange(text) },
                textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier =
                    Modifier
                        // As wide as what is typed, so the amount stays centred.
                        .width(IntrinsicSize.Min)
                        .widthIn(min = 28.dp)
                        .focusRequester(focus)
                        .semantics { contentDescription = "Amount in rupees" },
                decorationBox = { field ->
                    if (value.isEmpty()) Text("0", style = style, color = Apple.colors.tertiaryLabel)
                    field()
                },
            )
        }
    }
}

private val amountText = Regex("\\d{0,12}(\\.\\d{0,2})?")

/** An amount as it is typed: "1250" or "1250.50". */
fun amountInput(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString().removeSuffix(".00")

/** Today and yesterday are one tap; any other day opens the calendar. */
@Composable
fun DateChips(
    date: String,
    onChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val yesterday = today.minusDays(1).toString()
    val other = date != today.toString() && date != yesterday
    ChipPicker(
        "Date",
        listOf(
            Pick(today.toString(), "Today"),
            Pick(yesterday, "Yesterday"),
            Pick(if (other) date else "other", if (other) readableDate(date) else "Other day"),
        ),
        date,
    ) { picked ->
        if (picked == today.toString() || picked == yesterday) {
            onChange(picked)
        } else {
            val shown = runCatching { LocalDate.parse(date) }.getOrDefault(today)
            DatePickerDialog(
                context,
                android.R.style.Theme_DeviceDefault_Dialog_Alert,
                { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
                shown.year,
                shown.monthValue - 1,
                shown.dayOfMonth,
            ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        }
    }
}
