package com.cibi.money.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.UUID

class ReceiptRepository(
    private val context: Context,
    private val database: MoneyDatabase,
    private val client: SupabaseClient,
    private val scheduleSync: () -> Unit,
) {
    private val dao get() = database.money()
    private val bucket get() = client.storage.from("cmon-receipts")

    fun receipts(ownerId: String) = dao.receipts(ownerId)

    suspend fun add(
        ownerId: String,
        operationId: String,
        uri: Uri,
    ) {
        val operation = requireNotNull(dao.operation(operationId, ownerId)) { "Save the transaction before adding a receipt." }
        require(!operation.deleted) { "This transaction was deleted." }
        require(dao.receiptsForOperation(ownerId, operationId).count { it.state !in setOf("delete", "cancel") } < 3) {
            "A transaction can have up to three receipts."
        }
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: ""
        val extension = extension(mime) ?: error("Choose a photo or PDF receipt.")
        val id = UUID.randomUUID().toString()
        val name = fileName(uri).take(120)
        val path = "$ownerId/$operationId/$id.$extension"
        val receipt = Receipt(id, ownerId, operationId, name, mime, 0, path)
        val file = cacheFile(receipt)
        file.parentFile?.mkdirs()
        try {
            val size = withContext(Dispatchers.IO) { copyLimited(uri, file) }
            dao.save(receipt.copy(sizeBytes = size))
            scheduleSync()
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    suspend fun delete(receipt: Receipt) {
        requireNotNull(dao.receipt(receipt.ownerId, receipt.id))
        dao.save(receipt.copy(state = if (receipt.state == "upload") "cancel" else "delete", error = null))
        scheduleSync()
    }

    suspend fun open(receipt: Receipt): File {
        require(receipt.state !in setOf("delete", "cancel"))
        val file = cacheFile(receipt)
        if (file.exists()) return file
        require(receipt.state == "synced") { "Receipt is waiting to upload." }
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.part")
        try {
            val bytes = bucket.downloadAuthenticated(receipt.storagePath)
            withContext(Dispatchers.IO) { temporary.writeBytes(bytes) }
            require(temporary.length() in 1..10_485_760) { "Receipt is too large." }
            check(temporary.renameTo(file)) { "Could not cache receipt." }
            return file
        } finally {
            temporary.delete()
        }
    }

    /** Removes every receipt file this account has stored, for "Delete all data". */
    suspend fun deleteAllFiles(ownerId: String) {
        val uploaded = client.moneyRows<RemoteReceipt>("money_receipts", ownerId).map { it.storagePath }
        val local = dao.pendingReceipts(ownerId).map { it.storagePath }
        (uploaded + local).distinct().forEach { bucket.delete(it) }
    }

    suspend fun sync(ownerId: String) {
        pull(ownerId)
        dao.pendingReceipts(ownerId).forEach { receipt ->
            val parent = dao.operation(receipt.operationId, ownerId)
            when {
                receipt.state == "upload" && parent?.deleted != false -> remove(receipt.copy(state = "cancel"))
                receipt.state == "upload" -> upload(receipt)
                receipt.state in setOf("delete", "cancel") -> remove(receipt)
            }
        }
        pull(ownerId)
    }

    private suspend fun upload(receipt: Receipt) {
        if (dao.pendingCount(receipt.ownerId, receipt.operationId) > 0) return
        val file = cacheFile(receipt)
        if (!file.exists()) {
            dao.save(receipt.copy(error = "Local receipt file is missing. Remove and add it again."))
            return
        }
        try {
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                bucket.upload(receipt.storagePath, bytes) { contentType = ContentType.parse(receipt.mimeType) }
            } catch (error: Exception) {
                runCatching { bucket.info(receipt.storagePath) }.getOrElse { throw error }
            }
            saveRemote(receipt, false)
            dao.save(receipt.copy(state = "synced", error = null))
        } catch (error: Exception) {
            dao.save(receipt.copy(error = error.message?.take(160) ?: "Upload failed; retrying."))
            throw error
        }
    }

    private suspend fun remove(receipt: Receipt) {
        if (receipt.state == "delete") saveRemote(receipt, true)
        bucket.delete(receipt.storagePath)
        database.withTransaction { dao.deleteReceipt(receipt.ownerId, receipt.id) }
        cacheFile(receipt).delete()
    }

    private suspend fun pull(ownerId: String) {
        val remote = client.moneyRows<RemoteReceipt>("money_receipts", ownerId)
        remote.forEach { receipt ->
            val local = dao.receipt(ownerId, receipt.id)
            if (receipt.deletedAt != null) {
                if (local?.state == "synced") {
                    dao.deleteReceipt(ownerId, receipt.id)
                    cacheFile(local).delete()
                }
            } else if (local == null || local.state == "synced") {
                dao.save(receipt.local())
            }
        }
    }

    private suspend fun saveRemote(
        receipt: Receipt,
        deleted: Boolean,
    ) {
        client.postgrest.rpc(
            "money_save_receipt",
            buildJsonObject {
                put("p_id", receipt.id)
                put("p_operation_id", receipt.operationId)
                put("p_file_name", receipt.fileName)
                put("p_mime_type", receipt.mimeType)
                put("p_size_bytes", receipt.sizeBytes)
                put("p_storage_path", receipt.storagePath)
                put("p_deleted", deleted)
            },
        )
    }

    private fun cacheFile(receipt: Receipt): File {
        val extension = requireNotNull(extension(receipt.mimeType))
        return File(context.filesDir, "receipts/${receipt.ownerId}/${receipt.id}.$extension")
    }

    private fun fileName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor
                    .getString(
                        0,
                    )?.filterNot { Character.isISOControl(it) }
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "Receipt" }
            }
        }
        return "Receipt"
    }

    private fun copyLimited(
        uri: Uri,
        file: File,
    ): Long {
        val input = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open receipt." }
        return input.use { source ->
            file.outputStream().use { target ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 10_485_760) { "Receipt must be 10 MB or less." }
                    target.write(buffer, 0, count)
                }
                require(total > 0) { "Receipt is empty." }
                total
            }
        }
    }

    companion object {
        fun extension(mime: String) =
            when (mime) {
                "application/pdf" -> "pdf"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/heic" -> "heic"
                "image/heif" -> "heif"
                "image/gif" -> "gif"
                else -> null
            }
    }
}
