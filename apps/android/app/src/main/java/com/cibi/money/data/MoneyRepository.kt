package com.cibi.money.data

import android.content.Context
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Stands for a Cash account to be made when the entry is saved. */
const val NEW_CASH_ACCOUNT = "new-cash"

data class NewPerson(
    val name: String,
    val defaulted: Boolean,
)

class MoneyRepository(
    private val context: Context,
    internal val database: MoneyDatabase,
    internal val client: SupabaseClient,
) {
    private val dao = database.money()
    val receipts = ReceiptRepository(context, database, client) { scheduleSync() }
    val sync = MoneySync(database, client, receipts, DataReset(context, database, client, receipts))
    val phaseTwo =
        DebtCardRepository(database) {
            scheduleSync()
            scheduleReminders()
        }
    val phaseFour =
        PhaseFourRepository(database) {
            scheduleSync()
            scheduleReminders()
        }

    val deletion =
        RecordDeletion(database) {
            scheduleSync()
            scheduleReminders()
        }

    fun databaseDao() = database.money()

    /** Removes this account's money data from the cloud and this phone. The sign-in stays. */
    suspend fun deleteAllData(ownerId: String) =
        withContext(NonCancellable) {
            sync.deleteAll(ownerId)
            scheduleSync()
            scheduleReminders()
        }

    fun scheduleReminders() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "cmon-due-reminders",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DueReminderWorker>(1, TimeUnit.DAYS).build(),
        )
        WorkManager.getInstance(context).enqueueUniqueWork(
            "cmon-due-reminders-now",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DueReminderWorker>().build(),
        )
    }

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

    suspend fun pendingCount(ownerId: String) = dao.pendingCount(ownerId) + dao.pendingReceiptCount(ownerId)

    suspend fun addAccount(
        ownerId: String,
        name: String,
        kind: String,
        openingBalanceMinor: Long,
        openedOn: String = LocalDate.now().toString(),
    ): String {
        require(kind in setOf("bank", "cash", "wallet"))
        require(name.trim().length in 1..80)
        val account =
            Account(
                UUID.randomUUID().toString(),
                ownerId,
                name.trim(),
                kind,
                openingBalanceMinor,
                openedOn,
                pending = true,
            )
        database.withTransaction {
            dao.save(account)
            dao.enqueue(command(ownerId, "account", account.id, 0, account.payload()))
        }
        scheduleSync()
        return account.id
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
            require(earmarkedInAccount(account.id, phaseFour.allEvents(account.ownerId)) == 0L) {
                "Release this account's savings earmarks before archiving."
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
    ): String {
        require(kind in setOf("income", "expense"))
        require(name.trim().length in 1..60)
        val category = Category(UUID.randomUUID().toString(), ownerId, name.trim(), kind, pending = true)
        database.withTransaction {
            dao.save(category)
            dao.enqueue(command(ownerId, "category", category.id, 0, category.payload()))
        }
        scheduleSync()
        return category.id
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

    /** [newPerson] first adds the person being lent to or borrowed from, as the entry's debt. */
    suspend fun saveOperation(
        operation: Operation,
        newPerson: NewPerson? = null,
    ) {
        if (newPerson == null && operation.toAccountId != NEW_CASH_ACCOUNT) return persistOperation(operation, false)
        database.withTransaction {
            val debtId = requireNotNull(operation.debtId)
            if (newPerson != null) {
                val debt =
                    Debt(
                        debtId,
                        operation.ownerId,
                        if (operation.kind == "lend") "lent" else "borrowed",
                        newPerson.name.trim(),
                        0,
                        operation.entryDate,
                        null,
                        pending = true,
                        defaulted = newPerson.defaulted && operation.kind == "lend",
                    )
                require(debt.name.length in 1..80)
                dao.save(debt)
                dao.enqueue(command(operation.ownerId, "debt", debt.id, 0, debt.payload()))
            }
            var saved = operation
            if (operation.toAccountId == NEW_CASH_ACCOUNT) {
                // Opened with the debt, so it is early enough for this entry.
                val debt = requireNotNull(dao.debt(debtId, operation.ownerId))
                saved = operation.copy(toAccountId = addAccount(operation.ownerId, "Cash", "cash", 0, debt.openedOn))
            }
            persistOperation(saved, false)
        }
    }

    suspend fun importOperations(rows: List<Pair<Operation, Boolean>>) {
        require(rows.isNotEmpty())
        val ownerId = rows.first().first.ownerId
        require(rows.all { it.first.ownerId == ownerId })
        val fingerprints =
            dao
                .allOperations(ownerId)
                .filter { !it.deleted }
                .map(::importFingerprint)
                .toMutableSet()
        rows.forEach { (operation, overrideDuplicate) ->
            validateOperation(operation, dao)
            require(dao.operation(operation.id, ownerId) == null)
            require(
                overrideDuplicate || importFingerprint(operation) !in fingerprints,
            ) { "Review possible duplicate on ${operation.entryDate}." }
            fingerprints += importFingerprint(operation)
        }
        database.withTransaction {
            rows.forEach { (operation, _) ->
                val changed = operation.copy(revision = 1, pending = true)
                dao.save(changed)
                dao.enqueue(command(ownerId, "operation", changed.id, 0, changed.payload()))
            }
        }
        scheduleSync()
        scheduleReminders()
    }

    suspend fun deleteOperation(operation: Operation) = persistOperation(operation.copy(deleted = true), true)

    private suspend fun persistOperation(
        operation: Operation,
        removeReceipts: Boolean,
    ) {
        validateOperation(operation, dao)
        val existing = dao.operation(operation.id, operation.ownerId)
        val expected = existing?.revision ?: 0
        val changed = operation.copy(revision = expected + 1, pending = true, conflict = false)
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(command(operation.ownerId, "operation", operation.id, expected, changed.payload()))
            if (removeReceipts) {
                dao
                    .receiptsForOperation(operation.ownerId, operation.id)
                    .filter { it.state !in setOf("delete", "cancel") }
                    .forEach { dao.save(it.copy(state = if (it.state == "upload") "cancel" else "delete", error = null)) }
            }
        }
        scheduleSync()
        scheduleReminders()
    }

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
