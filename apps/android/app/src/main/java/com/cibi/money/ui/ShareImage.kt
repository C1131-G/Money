package com.cibi.money.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MARGIN_DP = 16

/** Opens the phone's share sheet with the picture, framed in [background] when given. */
suspend fun sharePicture(
    context: Context,
    bitmap: Bitmap,
    name: String,
    title: String,
    background: Int? = null,
) {
    val file = File(context.cacheDir, "shared/$name.png")
    withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val picture = background?.let { framed(bitmap, it, (MARGIN_DP * context.resources.displayMetrics.density).toInt()) } ?: bitmap
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, title))
}

private fun framed(
    bitmap: Bitmap,
    color: Int,
    margin: Int,
): Bitmap {
    val result = Bitmap.createBitmap(bitmap.width + margin * 2, bitmap.height + margin * 2, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    canvas.drawColor(color)
    // A picture taken from the screen may be held by the graphics chip, which this canvas cannot draw.
    canvas.drawBitmap(bitmap.copy(Bitmap.Config.ARGB_8888, false), margin.toFloat(), margin.toFloat(), null)
    return result
}
