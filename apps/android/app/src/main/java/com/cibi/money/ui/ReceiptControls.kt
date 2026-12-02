@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Receipts (${active.size}/3)")
            if (active.size < 3) TextButton(onClick = { onPick(operationId) }) { Text("Attach") }
        }
        active.forEach { receipt ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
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
                }, modifier = Modifier.weight(1f)) { Text(receipt.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                TextButton(onClick = { submit { repository.receipts.delete(receipt) } }) { Text("Remove") }
            }
            if (receipt.state != "synced") Text(receipt.error ?: "Waiting to upload")
        }
    }
}
