package com.cibi.money.data

import android.content.Context
import androidx.room.withTransaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
private data class DataResetRow(
    @SerialName("reset_at") val resetAt: String,
)

private val ownedTables =
    listOf(
        "accounts",
        "categories",
        "budgets",
        "debts",
        "cards",
        "operations",
        "legacy_entries",
        "outbox",
        "receipts",
        "recurring_templates",
        "recurring_decisions",
        "savings_goals",
        "savings_events",
    )

/**
 * "Delete all data", and applying a delete made on another phone. Callers serialize these
 * with sync, so nothing is uploaded while rows are being removed.
 */
class DataReset(
    private val context: Context,
    private val database: MoneyDatabase,
    private val client: SupabaseClient,
    private val receipts: ReceiptRepository,
) {
    private val preferences get() = context.getSharedPreferences("cmon-reset", Context.MODE_PRIVATE)

    suspend fun deleteAll(ownerId: String) {
        // Fails here, before anything is removed, when offline or the server isn't ready.
        check(remoteResets(ownerId) != null) { "Delete isn't set up on your cloud project yet." }
        receipts.deleteAllFiles(ownerId)
        client.postgrest.rpc("money_delete_my_data")
        clearLocal(ownerId)
        remoteResets(ownerId)?.firstOrNull()?.let { remember(ownerId, it.resetAt) }
    }

    /** Clears this phone when the data was deleted elsewhere since it last looked. */
    suspend fun applyRemote(ownerId: String) {
        val resetAt = remoteResets(ownerId)?.firstOrNull()?.resetAt ?: return
        if (preferences.getString(ownerId, null) == resetAt) return
        clearLocal(ownerId)
        remember(ownerId, resetAt)
    }

    /** Null when the project doesn't have the delete migration, so sync keeps working without it. */
    private suspend fun remoteResets(ownerId: String): List<DataResetRow>? =
        try {
            client
                .from("money_data_resets")
                .select { filter { eq("user_id", ownerId) } }
                .decodeList<DataResetRow>()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message.orEmpty()
            if (listOf("PGRST205", "schema cache", "does not exist").none { it in message }) throw error
            null
        }

    private fun remember(
        ownerId: String,
        resetAt: String,
    ) {
        preferences.edit().putString(ownerId, resetAt).apply()
    }

    private suspend fun clearLocal(ownerId: String) {
        database.withTransaction {
            ownedTables.forEach { table ->
                database.openHelper.writableDatabase.execSQL("DELETE FROM $table WHERE ownerId = ?", arrayOf<Any>(ownerId))
            }
        }
        File(context.filesDir, "receipts/$ownerId").deleteRecursively()
    }
}
