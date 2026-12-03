@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cibi.money.data.formatAmountMinor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** A square summary of net worth that can be sent to anyone as a picture. */
@Composable
fun NetWorthCard(
    balanceMinor: Long,
    investedMinor: Long,
    lentMinor: Long,
    owedMinor: Long,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picture = rememberGraphicsLayer()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                // Rounded on screen only; the shared picture is a full square.
                .clip(Apple.cellShape)
                .drawWithContent {
                    picture.record { this@drawWithContent.drawContent() }
                    drawLayer(picture)
                }.background(Apple.colors.cell)
                .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text("My net worth", style = MaterialTheme.typography.bodyMedium, color = Apple.colors.secondaryLabel)
            Text(
                formatAmountMinor(balanceMinor + investedMinor + lentMinor - owedMinor),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column {
            Figure("Balance", balanceMinor)
            Figure("Investments", investedMinor)
            Figure("Lent, expected back", lentMinor)
            Figure("I owe", owedMinor)
        }
        Text(
            "As of ${readableDate(LocalDate.now().toString())}",
            style = MaterialTheme.typography.bodySmall,
            color = Apple.colors.secondaryLabel,
        )
    }
    Spacer(Modifier.height(12.dp))
    TintedButton(
        onClick = {
            scope.launch { share(context, picture.toImageBitmap().asAndroidBitmap()) }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Share as image") }
}

@Composable
private fun Figure(
    label: String,
    amountMinor: Long,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = Apple.colors.secondaryLabel,
            modifier = Modifier.weight(1f),
        )
        Text(formatAmountMinor(amountMinor), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Opens the phone's share sheet with the picture. */
private suspend fun share(
    context: Context,
    bitmap: Bitmap,
) {
    val file = File(context.cacheDir, "shared/net-worth.png")
    withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, "Share net worth"))
}
