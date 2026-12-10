package com.cibi.money.data

import androidx.room.withTransaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Marks an outbox command as a delete of the entity named after it. */
const val DELETE = "delete_"

fun commandEntity(
    entity: String,
    deleted: Boolean,
) = if (deleted) DELETE + entity else entity

private val phaseFourEntities = setOf("recurring_template", "recurring_decision", "savings_goal", "savings_event")

class MoneySync(
    private val database: MoneyDatabase,
    private val client: SupabaseClient,
    private val receipts: ReceiptRepository,
    private val reset: DataReset,
) {
    private val mutex = Mutex()
    private val dao get() = database.money()
    private val phaseFour = PhaseFourSync(database, client)

    suspend fun run(ownerId: String) =
        mutex.withLock {
            reset.applyRemote(ownerId)
            client.postgrest.rpc("money_seed_categories")
            pull(ownerId)
            val blocked = mutableSetOf<String>()
            for (command in dao.commands(ownerId)) {
                if (command.conflict || command.recordId in blocked) {
                    blocked += command.recordId
                    continue
                }
                try {
                    client.postgrest.rpc(
                        when {
                            command.entity.startsWith(DELETE) -> "money_delete_record"
                            command.entity in phaseFourEntities -> "money_apply_phase4"
                            else -> "money_apply_change"
                        },
                        Json.encodeToJsonElement(
                            ChangeRequest.serializer(),
                            ChangeRequest(
                                command.commandId,
                                command.entity.removePrefix(DELETE),
                                Json.parseToJsonElement(command.payload) as JsonObject,
                                command.expectedRevision,
                            ),
                        ) as JsonObject,
                    )
                    database.withTransaction { dao.removeCommand(command.sequence) }
                } catch (error: Exception) {
                    // A rejection that retrying can't fix, so it mustn't block the rest of the queue.
                    val rejected = listOf("money_conflict", "Invalid", "duplicate key", "violates")
                    if (rejected.any { error.message?.contains(it) == true }) {
                        dao.markConflict(command.sequence)
                        markRecordConflict(command)
                        blocked += command.recordId
                    } else {
                        throw error
                    }
                }
            }
            useCloudForConflicts(ownerId)
            pull(ownerId)
            receipts.sync(ownerId)
        }

    suspend fun deleteAll(ownerId: String) = mutex.withLock { reset.deleteAll(ownerId) }

    private suspend fun markRecordConflict(command: OutboxCommand) {
        val entity = command.entity.removePrefix(DELETE)
        when (entity) {
            "account" -> dao.account(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "category" -> dao.category(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "budget" -> dao.budget(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "debt" -> dao.debt(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "card" -> dao.card(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "operation" -> dao.operation(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            else -> phaseFour.markConflict(command.copy(entity = entity))
        }
    }

    suspend fun pull(ownerId: String) {
        val accounts = client.moneyRows<RemoteAccount>("money_accounts", ownerId)
        val categories = client.moneyRows<RemoteCategory>("money_categories", ownerId)
        val budgets = client.moneyRows<RemoteBudget>("money_budgets", ownerId)
        val debts = client.moneyRows<RemoteDebt>("money_debts", ownerId)
        val cards = client.moneyRows<RemoteCard>("money_cards", ownerId)
        val operations = client.moneyRows<RemoteOperation>("money_operations", ownerId)
        val legacy = client.moneyRows<MoneyEntry>("money_entries", ownerId)
        phaseFour.pull(ownerId)
        database.withTransaction {
            accounts.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            categories.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            budgets.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            debts.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            cards.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            operations.forEach { if (dao.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            legacy.forEach { dao.save(it.local()) }
        }
    }

    suspend fun resolveConflict(
        ownerId: String,
        entity: String,
        recordId: String,
        keepLocal: Boolean,
    ) = mutex.withLock { resolveRecord(ownerId, entity, recordId, keepLocal) }

    /**
     * The cloud copy wins a clash, so sync never has to ask. A record the cloud never accepted
     * stays on the phone for the person to retry or drop.
     */
    private suspend fun useCloudForConflicts(ownerId: String) =
        dao
            .commands(ownerId)
            .filter { it.conflict }
            .distinctBy { it.recordId }
            .forEach { resolveRecord(ownerId, it.entity.removePrefix(DELETE), it.recordId, keepLocal = false, automatic = true) }

    private suspend fun resolveRecord(
        ownerId: String,
        entity: String,
        recordId: String,
        keepLocal: Boolean,
        automatic: Boolean = false,
    ) {
        if (entity in phaseFourEntities) {
            phaseFour.resolve(ownerId, entity, recordId, keepLocal, automatic)
            return
        }
        when (entity) {
            "account" -> {
                val remote =
                    client
                        .from(
                            "money_accounts",
                        ).select { filter { eq("id", recordId) } }
                        .decodeList<RemoteAccount>()
                        .firstOrNull()
                val local = dao.account(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
            "category" -> {
                val remote =
                    client
                        .from(
                            "money_categories",
                        ).select { filter { eq("id", recordId) } }
                        .decodeList<RemoteCategory>()
                        .firstOrNull()
                val local = dao.category(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
            "budget" -> {
                val remote =
                    client
                        .from("money_budgets")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteBudget>()
                        .firstOrNull()
                val local = dao.budget(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
            "debt" -> {
                val remote =
                    client
                        .from("money_debts")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteDebt>()
                        .firstOrNull()
                val local = dao.debt(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
            "card" -> {
                val remote =
                    client
                        .from("money_cards")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteCard>()
                        .firstOrNull()
                val local = dao.card(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
            "operation" -> {
                val remote =
                    client
                        .from(
                            "money_operations",
                        ).select { filter { eq("id", recordId) } }
                        .decodeList<RemoteOperation>()
                        .firstOrNull()
                val local = dao.operation(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, automatic, remote?.revision, remote?.local(), local)
            }
        }
    }

    private suspend fun resolve(
        ownerId: String,
        recordId: String,
        keepLocal: Boolean,
        automatic: Boolean,
        remoteRevision: Int?,
        remote: Any?,
        local: Any?,
    ) {
        if (automatic && remote == null) return
        database.withTransaction {
            dao.removeCommands(ownerId, recordId)
            if (keepLocal && local != null) {
                when (local) {
                    is Account -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                    is Category -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                    is Budget -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                    is Debt -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                    is Card -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                    is Operation -> queueResolved(local.copy(revision = (remoteRevision ?: 0) + 1, conflict = false), remoteRevision ?: 0)
                }
            } else {
                when (remote) {
                    is Account -> dao.save(remote)
                    is Category -> dao.save(remote)
                    is Budget -> dao.save(remote)
                    is Debt -> dao.save(remote)
                    is Card -> dao.save(remote)
                    is Operation -> dao.save(remote)
                    null ->
                        when (local) {
                            is Account -> dao.deleteAccount(recordId, ownerId)
                            is Category -> dao.deleteCategory(recordId, ownerId)
                            is Budget -> dao.deleteBudget(recordId, ownerId)
                            is Debt -> dao.deleteDebt(recordId, ownerId)
                            is Card -> dao.deleteCard(recordId, ownerId)
                            is Operation -> dao.deleteOperation(recordId, ownerId)
                        }
                }
            }
        }
    }

    private suspend fun queueResolved(
        record: Account,
        expectedRevision: Int,
    ) {
        dao.save(record)
        val entity = commandEntity("account", record.deleted)
        dao.enqueue(MoneyRepository.command(record.ownerId, entity, record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Category,
        expectedRevision: Int,
    ) {
        dao.save(record)
        val entity = commandEntity("category", record.deleted)
        dao.enqueue(MoneyRepository.command(record.ownerId, entity, record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Operation,
        expectedRevision: Int,
    ) {
        dao.save(record)
        dao.enqueue(MoneyRepository.command(record.ownerId, "operation", record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Budget,
        expectedRevision: Int,
    ) {
        dao.save(record)
        val entity = commandEntity("budget", record.deleted)
        dao.enqueue(MoneyRepository.command(record.ownerId, entity, record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Debt,
        expectedRevision: Int,
    ) {
        dao.save(record)
        dao.enqueue(MoneyRepository.command(record.ownerId, "debt", record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Card,
        expectedRevision: Int,
    ) {
        dao.save(record)
        dao.enqueue(MoneyRepository.command(record.ownerId, "card", record.id, expectedRevision, record.payload()))
    }
}
