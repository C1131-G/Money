package com.cibi.money.data

import androidx.room.withTransaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from

class PhaseFourSync(
    private val database: MoneyDatabase,
    private val client: SupabaseClient,
) {
    private val money get() = database.money()
    private val dao get() = database.phaseFour()

    suspend fun pull(ownerId: String) {
        val templates = client.moneyRows<RemoteRecurringTemplate>("money_recurring_templates", ownerId)
        val decisions = client.moneyRows<RemoteRecurringDecision>("money_recurring_decisions", ownerId)
        val goals = client.moneyRows<RemoteSavingsGoal>("money_savings_goals", ownerId)
        val events = client.moneyRows<RemoteSavingsEvent>("money_savings_events", ownerId)
        database.withTransaction {
            templates.forEach { if (money.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            decisions.forEach { if (money.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            goals.forEach { if (money.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
            events.forEach { if (money.pendingCount(ownerId, it.id) == 0) dao.save(it.local()) }
        }
    }

    suspend fun markConflict(command: OutboxCommand) {
        when (command.entity) {
            "recurring_template" -> dao.template(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "recurring_decision" -> dao.decision(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "savings_goal" -> dao.goal(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
            "savings_event" -> dao.event(command.recordId, command.ownerId)?.let { dao.save(it.copy(conflict = true)) }
        }
    }

    suspend fun resolve(
        ownerId: String,
        entity: String,
        recordId: String,
        keepLocal: Boolean,
        automatic: Boolean = false,
    ) {
        require(!keepLocal || entity !in setOf("recurring_decision", "savings_event")) {
            "This history record cannot be overwritten. Use the cloud version, then add a correction."
        }
        val remote: Any? =
            when (entity) {
                "recurring_template" ->
                    client
                        .from("money_recurring_templates")
                        .select {
                            filter { eq("id", recordId) }
                        }.decodeList<RemoteRecurringTemplate>()
                        .firstOrNull()
                        ?.local()
                "recurring_decision" ->
                    client
                        .from("money_recurring_decisions")
                        .select {
                            filter { eq("id", recordId) }
                        }.decodeList<RemoteRecurringDecision>()
                        .firstOrNull()
                        ?.local()
                "savings_goal" ->
                    client
                        .from("money_savings_goals")
                        .select {
                            filter { eq("id", recordId) }
                        }.decodeList<RemoteSavingsGoal>()
                        .firstOrNull()
                        ?.local()
                "savings_event" ->
                    client
                        .from("money_savings_events")
                        .select {
                            filter { eq("id", recordId) }
                        }.decodeList<RemoteSavingsEvent>()
                        .firstOrNull()
                        ?.local()
                else -> error("Unknown Phase 4 entity")
            }
        if (automatic && remote == null) return
        val local: Any? =
            when (entity) {
                "recurring_template" -> dao.template(recordId, ownerId)
                "recurring_decision" -> dao.decision(recordId, ownerId)
                "savings_goal" -> dao.goal(recordId, ownerId)
                else -> dao.event(recordId, ownerId)
            }
        database.withTransaction {
            money.removeCommands(ownerId, recordId)
            if (!keepLocal &&
                local is RecurringDecision &&
                local.operationId != null &&
                (remote as? RecurringDecision)?.operationId != local.operationId
            ) {
                money.operation(local.operationId, ownerId)?.let { operation ->
                    if (!operation.deleted) {
                        val removed = operation.copy(deleted = true, revision = operation.revision + 1, pending = true, conflict = false)
                        money.save(removed)
                        money.enqueue(MoneyRepository.command(ownerId, "operation", operation.id, operation.revision, removed.payload()))
                        money
                            .receiptsForOperation(ownerId, operation.id)
                            .filter { it.state !in setOf("delete", "cancel") }
                            .forEach { money.save(it.copy(state = if (it.state == "upload") "cancel" else "delete", error = null)) }
                    }
                }
            }
            if (keepLocal && local != null) {
                val revision =
                    when (remote) {
                        is RecurringTemplate -> remote.revision
                        is RecurringDecision -> remote.revision
                        is SavingsGoal -> remote.revision
                        is SavingsEvent -> remote.revision
                        else -> 0
                    }
                when (local) {
                    is RecurringTemplate -> queue(local.copy(revision = revision + 1, pending = true, conflict = false), revision)
                    is RecurringDecision -> queue(local.copy(revision = revision + 1, pending = true, conflict = false), revision)
                    is SavingsGoal -> queue(local.copy(revision = revision + 1, pending = true, conflict = false), revision)
                    is SavingsEvent -> queue(local.copy(revision = revision + 1, pending = true, conflict = false), revision)
                }
            } else {
                when (remote) {
                    is RecurringTemplate -> dao.save(remote)
                    is RecurringDecision -> dao.save(remote)
                    is SavingsGoal -> dao.save(remote)
                    is SavingsEvent -> dao.save(remote)
                    null ->
                        when (local) {
                            is RecurringTemplate -> dao.deleteTemplate(recordId, ownerId)
                            is RecurringDecision -> dao.deleteDecision(recordId, ownerId)
                            is SavingsGoal -> dao.deleteGoal(recordId, ownerId)
                            is SavingsEvent -> dao.deleteEvent(recordId, ownerId)
                        }
                }
            }
        }
    }

    private suspend fun queue(
        record: RecurringTemplate,
        revision: Int,
    ) {
        dao.save(record)
        val entity = commandEntity("recurring_template", record.deleted)
        money.enqueue(MoneyRepository.command(record.ownerId, entity, record.id, revision, record.payload()))
    }

    private suspend fun queue(
        record: RecurringDecision,
        revision: Int,
    ) {
        dao.save(record)
        money.enqueue(MoneyRepository.command(record.ownerId, "recurring_decision", record.id, revision, record.payload()))
    }

    private suspend fun queue(
        record: SavingsGoal,
        revision: Int,
    ) {
        dao.save(record)
        val entity = commandEntity("savings_goal", record.deleted)
        money.enqueue(MoneyRepository.command(record.ownerId, entity, record.id, revision, record.payload()))
    }

    private suspend fun queue(
        record: SavingsEvent,
        revision: Int,
    ) {
        dao.save(record)
        money.enqueue(MoneyRepository.command(record.ownerId, "savings_event", record.id, revision, record.payload()))
    }
}
