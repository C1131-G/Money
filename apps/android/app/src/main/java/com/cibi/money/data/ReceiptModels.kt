package com.cibi.money.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey val id: String,
    val ownerId: String,
    val operationId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val storagePath: String,
    val state: String = "upload",
    val error: String? = null,
)

@Serializable
data class RemoteReceipt(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    @SerialName("operation_id") val operationId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("mime_type") val mimeType: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("storage_path") val storagePath: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

fun RemoteReceipt.local() = Receipt(id, ownerId, operationId, fileName, mimeType, sizeBytes, storagePath, "synced")
