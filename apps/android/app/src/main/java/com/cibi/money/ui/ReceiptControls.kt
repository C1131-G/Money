@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Receipt

@Composable
fun ReceiptControls(
    operationId: String,
    receipts: List<Receipt>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    val active = receipts.filter { it.operationId == operationId && it.state !in setOf("delete", "cancel") }
    Column {
        if (active.size < 3) {
            ActionCell("Attach receipt (${active.size}/3)", { onPick(operationId) })
        }
        active.forEach { receipt ->
            CellDivider()
            ValueRow(
                receipt.fileName,
                detail = if (receipt.state != "synced") receipt.error ?: "Waiting to upload" else "Tap to open",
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
            )
            CellDivider()
            ActionCell("Remove receipt", { submit { repository.receipts.delete(receipt) } }, destructive = true)
        }
    }
}
