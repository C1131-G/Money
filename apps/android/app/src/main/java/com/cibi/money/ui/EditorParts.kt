@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Operation
import com.cibi.money.data.cardAvailable
import com.cibi.money.data.cardChoice
import com.cibi.money.data.cardOwed
import com.cibi.money.data.formatAmountMinor
import java.math.BigDecimal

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
        val available = cardAvailable(it, operations)
        val amount =
            if (available != null) "${formatAmountMinor(available)} available" else "owe ${formatAmountMinor(cardOwed(it, operations))}"
        Pick(cardChoice(it.id), it.name, "Card · $amount")
    }

/** The current choice on one row; tapping it opens the whole list in a sheet from the bottom. */
@Composable
fun PickRow(
    label: String,
    options: List<Pick>,
    selected: String?,
    onPick: (String) -> Unit,
) {
    var open by remember(label) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val chosen = options.firstOrNull { it.value == selected }
    CellRow(onClick = {
        // The keyboard would cover the list.
        focus.clearFocus()
        open = true
    }) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(
                chosen?.title ?: "Select",
                style = MaterialTheme.typography.bodyLarge,
                color = Apple.colors.secondaryLabel,
                textAlign = TextAlign.End,
            )
            chosen?.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel) }
        }
        Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = Apple.colors.tertiaryLabel)
    }
    if (open) {
        PickSheet(label, options, selected, onDismiss = { open = false }) {
            onPick(it)
            open = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(
    title: String,
    options: List<Pick>,
    selected: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Apple.colors.groupedBackground) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Apple.gutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            InsetGroup {
                if (options.isEmpty()) NoteRow("Nothing to choose yet.")
                options.forEachIndexed { index, option ->
                    val isChosen = option.value == selected
                    if (index > 0) CellDivider()
                    CellRow(
                        modifier = Modifier.semantics { this.selected = isChosen },
                        onClick = { onPick(option.value) },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(option.title, style = MaterialTheme.typography.bodyLarge)
                            option.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel)
                            }
                        }
                        if (isChosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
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
