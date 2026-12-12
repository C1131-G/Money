@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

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
import com.cibi.money.data.formatAmountMinor
import kotlinx.coroutines.launch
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
            Text("Net worth", style = MaterialTheme.typography.bodyMedium, color = Apple.colors.secondaryLabel)
            Text(
                formatAmountMinor(balanceMinor + investedMinor + lentMinor - owedMinor),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column {
            Figure("Balance", balanceMinor)
            Figure("Investments", investedMinor)
            Figure("Lent", lentMinor)
            Figure("Borrowed", owedMinor)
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
            scope.launch { sharePicture(context, picture.toImageBitmap().asAndroidBitmap(), "net-worth", "Share net worth") }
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
