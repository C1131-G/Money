@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalMaterial3Api::class)

package com.cibi.money.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Space the floating tab bar covers at the bottom of every page. */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/** The latest sync or save message, shown under each page title. */
val LocalPageMessage = compositionLocalOf<String?> { null }

/**
 * Every screen: gutter, large title, optional subtitle, back and add buttons, then
 * inset grouped content. The list ends clear of the floating tab bar.
 */
@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
    addEnabled: Boolean = true,
    addDescription: String = "Add",
    content: LazyListScope.() -> Unit,
) {
    val message = LocalPageMessage.current
    val bottom = 32.dp + LocalBottomBarInset.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Apple.gutter, end = Apple.gutter, top = 8.dp, bottom = bottom),
    ) {
        item(key = "page-header") {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (onAdd != null) {
                        IconButton(onClick = onAdd, enabled = addEnabled) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = addDescription,
                                tint = if (addEnabled) MaterialTheme.colorScheme.primary else Apple.colors.tertiaryLabel,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
                LargeTitle(title, subtitle)
                if (message != null) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Apple.colors.secondaryLabel,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        content()
    }
}

/** A title over an optional detail line, with an optional value on the right. */
@Composable
fun ValueRow(
    title: String,
    value: String? = null,
    detail: String? = null,
    detailColor: Color = Apple.colors.secondaryLabel,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    CellRow(onClick = onClick) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = detailColor)
            }
        }
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = Apple.colors.secondaryLabel,
                textAlign = TextAlign.End,
            )
        }
        if (chevron) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Apple.colors.tertiaryLabel)
        }
    }
}

/** A line of explanation inside a group, such as an empty state. */
@Composable
fun NoteRow(
    text: String,
    color: Color = Apple.colors.secondaryLabel,
) {
    CellRow { Text(text, style = MaterialTheme.typography.bodyMedium, color = color) }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    CellRow(onClick = { onChange(!checked) }, enabled = enabled) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = Apple.colors.green,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = Apple.colors.fill,
                    uncheckedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                ),
        )
    }
}

/** Pending or conflicting state of a record, with the choices that resolve a conflict. */
@Composable
fun SyncRows(
    pending: Boolean,
    conflict: Boolean,
    onKeepMine: (() -> Unit)?,
    onUseCloud: () -> Unit,
    useCloudLabel: String = "Use cloud",
) {
    if (conflict) {
        CellDivider()
        NoteRow("Sync conflict. Choose which version to keep.", Apple.colors.red)
        if (onKeepMine != null) {
            CellDivider()
            ActionCell("Keep mine", onKeepMine)
        }
        CellDivider()
        ActionCell(useCloudLabel, onUseCloud)
    } else if (pending) {
        CellDivider()
        NoteRow("Waiting to sync")
    }
}

/** A row that shows the current choice and opens a sheet to pick another. */
@Composable
fun ChoiceField(
    label: String,
    selected: String?,
    options: List<Pair<String, String>>,
    onChoose: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    CellRow(onClick = { expanded = true }) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp))
        Text(
            options.firstOrNull { it.first == selected }?.second ?: "Select",
            style = MaterialTheme.typography.bodyLarge,
            color = Apple.colors.secondaryLabel,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = Apple.colors.tertiaryLabel)
    }
    if (expanded) {
        ChoiceSheet(label, selected, options, onDismiss = { expanded = false }, onChoose = onChoose)
    }
}

@Composable
private fun ChoiceSheet(
    title: String,
    selected: String?,
    options: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Apple.colors.groupedBackground) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Apple.gutter)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                InsetGroup {
                    if (options.isEmpty()) NoteRow("Nothing to choose yet.")
                    options.forEachIndexed { index, (value, name) ->
                        if (index > 0) CellDivider()
                        val chosen = value == selected
                        CellRow(
                            modifier = Modifier.semantics { this.selected = chosen },
                            onClick = {
                                onChoose(value)
                                scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                            },
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (chosen) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")

/** "2026-03-04" as "4 Mar 2026"; anything unreadable is shown as it is. */
fun readableDate(value: String): String = runCatching { LocalDate.parse(value).format(dayFormat) }.getOrDefault(value)

/** A row that opens the system date picker. A blank [value] means no date. */
@Composable
fun DateField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    clearable: Boolean = false,
) {
    val context = LocalContext.current
    CellRow(onClick = {
        val date = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
        DatePickerDialog(
            context,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth,
        ).show()
    }) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (value.isBlank()) "None" else readableDate(value),
            style = MaterialTheme.typography.bodyLarge,
            color = Apple.colors.secondaryLabel,
        )
        if (clearable && value.isNotBlank()) {
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear $label", tint = Apple.colors.tertiaryLabel)
            }
        }
    }
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")

/** Steps one month back or forward. */
@Composable
fun MonthStepper(
    month: YearMonth,
    onChange: (YearMonth) -> Unit,
) {
    InsetGroup {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(month.minusMonths(1)) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                month.format(monthFormat),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onChange(month.plusMonths(1)) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** A text field that sits flush inside a sheet, above or between groups. */
@Composable
fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    singleLine: Boolean = true,
) {
    AppleTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions =
            androidx.compose.foundation.text
                .KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * A bottom sheet for creating and editing: close on the left, delete (when offered)
 * and save on the right. The caller decides when saving also closes the sheet.
 */
@Composable
fun EditSheet(
    title: String,
    saveEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Apple.colors.groupedBackground) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Apple.gutter),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Apple.colors.secondaryLabel)
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
                )
                Row(Modifier.align(Alignment.CenterEnd)) {
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Apple.colors.red)
                        }
                    }
                    IconButton(onClick = onSave, enabled = saveEnabled) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Save",
                            tint = if (saveEnabled) MaterialTheme.colorScheme.primary else Apple.colors.tertiaryLabel,
                        )
                    }
                }
            }
            content()
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text("Delete", color = Apple.colors.red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
