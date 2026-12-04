@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Receipt

/** The foot of an entry: its receipts, then icons to attach one or delete the entry. */
@Composable
fun EntryActions(
    operationId: String,
    receipts: List<Receipt>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onPick: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var removing by remember { mutableStateOf<Receipt?>(null) }
    val active = receipts.filter { it.operationId == operationId && it.state !in setOf("delete", "cancel") }
    Column {
        active.forEach { receipt ->
            CellDivider()
            CellRow(
                onClick = {
                    submit {
                        val file = repository.receipts.open(receipt)
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, receipt.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    }
                },
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        receipt.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (receipt.state != "synced") {
                        Text(
                            receipt.error ?: "Waiting to upload",
                            style = MaterialTheme.typography.bodySmall,
                            color = Apple.colors.secondaryLabel,
                        )
                    }
                }
                IconButton(onClick = { removing = receipt }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${receipt.fileName}", tint = Apple.colors.secondaryLabel)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            // Up to three receipts for one entry.
            if (active.size < 3) {
                IconButton(onClick = onPick) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = "Attach receipt", tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = Apple.colors.red)
            }
        }
    }
    removing?.let { receipt ->
        ConfirmDeleteDialog(
            "Remove receipt?",
            "${receipt.fileName} is removed from this entry.",
            onDismiss = { removing = null },
            onConfirm = { submit { repository.receipts.delete(receipt) } },
        )
    }
}
