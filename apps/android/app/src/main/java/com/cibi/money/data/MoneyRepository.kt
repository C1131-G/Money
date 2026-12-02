package com.cibi.money.data

import android.content.Context
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import io.github.jan.supabase.SupabaseClient
import kotlinx.serialization.json.JsonObject
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class MoneyRepository(
    private val context: Context,
    private val database: MoneyDatabase,
    client: SupabaseClient,
) {
    private val dao = database.money()
    val sync = MoneySync(database, client)

    fun accounts(ownerId: String) = dao.accounts(ownerId)

    fun categories(ownerId: String) = dao.categories(ownerId)

    fun budgets(ownerId: String) = dao.budgets(ownerId)

    suspend fun setBudget(
        ownerId: String,
        categoryId: String,
        month: String,
        limitMinor: Long,
    ) {
        require(month.matches(Regex("\\d{4}-(0[1-9]|1[0-2])")))
        require(limitMinor >= 0)
        val category = requireNotNull(dao.category(categoryId, ownerId))
        require(category.kind == "expense")
        val previous = dao.budget(ownerId, categoryId, month)
        val budget =
            Budget(
                id = previous?.id ?: UUID.nameUUIDFromBytes("$ownerId:$categoryId:$month".toByteArray(StandardCharsets.UTF_8)).toString(),
                ownerId = ownerId,
                categoryId = categoryId,
                month = month,
                limitMinor = limitMinor,
                revision = (previous?.revision ?: 0) + 1,
                pending = true,
            )
        database.withTransaction {
            dao.save(budget)
            dao.enqueue(command(ownerId, "budget", budget.id, previous?.revision ?: 0, budget.payload()))
        }
        scheduleSync()
    }

    fun operations(ownerId: String) = dao.operations(ownerId)

    fun legacyEntries(ownerId: String) = dao.legacyEntries(ownerId)

    suspend fun pendingCount(ownerId: String) = dao.pendingCount(ownerId)

    suspend fun addAccount(
        ownerId: String,
        name: String,
        kind: String,
        openingBalanceMinor: Long,
    ) {
        require(kind in setOf("bank", "cash", "wallet"))
        require(name.trim().length in 1..80)
        val account =
            Account(
                UUID.randomUUID().toString(),
                ownerId,
                name.trim(),
                kind,
                openingBalanceMinor,
                LocalDate.now().toString(),
                pending = true,
            )
        database.withTransaction {
            dao.save(account)
            dao.enqueue(command(ownerId, "account", account.id, 0, account.payload()))
        }
        scheduleSync()
    }

    suspend fun updateAccount(
        account: Account,
        name: String,
        archived: Boolean,
    ) {
        require(name.trim().length in 1..80)
        if (archived) {
            require(balance(account, dao.allOperations(account.ownerId)) == 0L) {
                "Move or reconcile the remaining balance before archiving."
            }
        }
        val changed =
            account.copy(
                name = name.trim(),
                archivedAt = if (archived) Instant.now().toString() else null,
                revision =
                    account.revision + 1,
                pending = true,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(command(account.ownerId, "account", account.id, account.revision, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun addCategory(
        ownerId: String,
        name: String,
        kind: String,
    ) {
        require(kind in setOf("income", "expense"))
        require(name.trim().length in 1..60)
        val category = Category(UUID.randomUUID().toString(), ownerId, name.trim(), kind, pending = true)
        database.withTransaction {
            dao.save(category)
            dao.enqueue(command(ownerId, "category", category.id, 0, category.payload()))
        }
        scheduleSync()
    }

    suspend fun updateCategory(
        category: Category,
        name: String,
        archived: Boolean,
    ) {
        require(name.trim().length in 1..60)
        val changed =
            category.copy(
                name = name.trim(),
                archivedAt = if (archived) Instant.now().toString() else null,
                revision =
                    category.revision + 1,
                pending = true,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(command(category.ownerId, "category", category.id, category.revision, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun saveOperation(operation: Operation) {
        require(operation.kind in setOf("income", "expense", "refund", "transfer", "adjustment_in", "adjustment_out"))
        require(operation.amountMinor > 0 && operation.note.length <= 500)
        require(operation.entryDate <= LocalDate.now().toString())
        if (operation.kind in setOf("income", "refund", "adjustment_in", "transfer")) require(operation.toAccountId != null)
        if (operation.kind in setOf("expense", "adjustment_out", "transfer")) require(operation.fromAccountId != null)
        if (operation.kind in setOf("income", "expense", "refund")) require(operation.categoryId != null)
        require(operation.fromAccountId == null || operation.fromAccountId != operation.toAccountId)
        for (id in listOfNotNull(operation.fromAccountId, operation.toAccountId)) {
            val account = requireNotNull(dao.account(id, operation.ownerId))
            require(account.openedOn <= operation.entryDate)
        }
        operation.categoryId?.let { id -> requireNotNull(dao.category(id, operation.ownerId)) }
        val existing = dao.operation(operation.id, operation.ownerId)
        val expected = existing?.revision ?: 0
        val changed = operation.copy(revision = expected + 1, pending = true, conflict = false)
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(command(operation.ownerId, "operation", operation.id, expected, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun deleteOperation(operation: Operation) = saveOperation(operation.copy(deleted = true))

    suspend fun reconcile(
        ownerId: String,
        accountId: String,
        actualMinor: Long,
        note: String,
    ) {
        val account = requireNotNull(dao.account(accountId, ownerId))
        val current = balance(account, dao.allOperations(ownerId))
        val difference = Math.subtractExact(actualMinor, current)
        if (difference == 0L) return
        val operation =
            Operation(
                id = UUID.randomUUID().toString(),
                ownerId = ownerId,
                kind = if (difference > 0) "adjustment_in" else "adjustment_out",
                amountMinor = Math.abs(difference),
                fromAccountId = if (difference < 0) accountId else null,
                toAccountId = if (difference > 0) accountId else null,
                categoryId = null,
                paymentMethod = null,
                note = note.trim().ifBlank { "Balance adjustment" },
                entryDate = LocalDate.now().toString(),
                createdAt = Instant.now().toString(),
            )
        saveOperation(operation)
    }

    suspend fun resolveConflict(
        ownerId: String,
        entity: String,
        recordId: String,
        keepLocal: Boolean,
    ) {
        sync.resolveConflict(ownerId, entity, recordId, keepLocal)
        scheduleSync()
    }

    fun scheduleSync(policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "cmon-money-sync",
            policy,
            OneTimeWorkRequestBuilder<MoneySyncWorker>().setConstraints(constraints).build(),
        )
    }

    companion object {
        fun command(
            ownerId: String,
            entity: String,
            recordId: String,
            expectedRevision: Int,
            payload: JsonObject,
        ) = OutboxCommand(
            commandId = UUID.randomUUID().toString(),
            ownerId = ownerId,
            entity = entity,
            recordId = recordId,
            expectedRevision = expectedRevision,
            payload = payload.toString(),
        )
    }
}
