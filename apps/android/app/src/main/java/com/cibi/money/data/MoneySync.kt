package com.cibi.money.data

import androidx.room.withTransaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class MoneySync(
    private val database: MoneyDatabase,
    private val client: SupabaseClient,
    private val receipts: ReceiptRepository,
) {
    private val mutex = Mutex()
    private val dao get() = database.money()

    suspend fun run(ownerId: String) =
        mutex.withLock {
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
                        "money_apply_change",
                        Json.encodeToJsonElement(
                            ChangeRequest.serializer(),
                            ChangeRequest(
                                command.commandId,
                                command.entity,
                                Json.parseToJsonElement(command.payload) as JsonObject,
                                command.expectedRevision,
                            ),
                        ) as JsonObject,
                    )
                    database.withTransaction { dao.removeCommand(command.sequence) }
                } catch (error: Exception) {
                    if (error.message?.contains("money_conflict") == true || error.message?.contains("Invalid") == true) {
                        dao.markConflict(command.sequence)
                        markRecordConflict(command)
                        blocked += command.recordId
                    } else {
                        throw error
                    }
                }
            }
            pull(ownerId)
            receipts.sync(ownerId)
        }

    private suspend fun markRecordConflict(command: OutboxCommand) {
        when (command.entity) {
            "account" -> dao.account(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "category" -> dao.category(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "budget" -> dao.budget(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "debt" -> dao.debt(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "card" -> dao.card(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "operation" -> dao.operation(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
        }
    }

    suspend fun pull(ownerId: String) {
        val accounts = client.from("money_accounts").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteAccount>()
        val categories = client.from("money_categories").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteCategory>()
        val budgets = client.from("money_budgets").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteBudget>()
        val debts = client.from("money_debts").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteDebt>()
        val cards = client.from("money_cards").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteCard>()
        val operations = client.from("money_operations").select { filter { eq("user_id", ownerId) } }.decodeList<RemoteOperation>()
        val legacy = client.from("money_entries").select { filter { eq("user_id", ownerId) } }.decodeList<MoneyEntry>()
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
    ) = mutex.withLock {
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
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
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
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
            }
            "budget" -> {
                val remote =
                    client
                        .from("money_budgets")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteBudget>()
                        .firstOrNull()
                val local = dao.budget(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
            }
            "debt" -> {
                val remote =
                    client
                        .from("money_debts")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteDebt>()
                        .firstOrNull()
                val local = dao.debt(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
            }
            "card" -> {
                val remote =
                    client
                        .from("money_cards")
                        .select { filter { eq("id", recordId) } }
                        .decodeList<RemoteCard>()
                        .firstOrNull()
                val local = dao.card(recordId, ownerId)
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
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
                resolve(ownerId, recordId, keepLocal, remote?.revision, remote?.local(), local)
            }
        }
    }

    private suspend fun resolve(
        ownerId: String,
        recordId: String,
        keepLocal: Boolean,
        remoteRevision: Int?,
        remote: Any?,
        local: Any?,
    ) {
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
        dao.enqueue(MoneyRepository.command(record.ownerId, "account", record.id, expectedRevision, record.payload()))
    }

    private suspend fun queueResolved(
        record: Category,
        expectedRevision: Int,
    ) {
        dao.save(record)
        dao.enqueue(MoneyRepository.command(record.ownerId, "category", record.id, expectedRevision, record.payload()))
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
        dao.enqueue(MoneyRepository.command(record.ownerId, "budget", record.id, expectedRevision, record.payload()))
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
