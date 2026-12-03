package com.cibi.money.data

import androidx.room.withTransaction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/** The entries that moved money into or out of an account. */
fun accountEntries(
    accountId: String,
    operations: List<Operation>,
): List<Operation> = operations.filter { !it.deleted && (it.fromAccountId == accountId || it.toAccountId == accountId) }

/**
 * Deletes what the user set up. A deleted record is only marked, so the delete reaches other
 * phones and old entries keep showing its name.
 */
class RecordDeletion(
    private val database: MoneyDatabase,
    private val onChange: () -> Unit,
) {
    private val dao = database.money()
    private val phaseDao = database.phaseFour()

    suspend fun account(
        account: Account,
        withEntries: Boolean,
    ) {
        require(earmarkedInAccount(account.id, phaseDao.allEvents(account.ownerId)) == 0L) {
            "Release this account's savings earmarks before deleting it."
        }
        database.withTransaction {
            if (withEntries) {
                accountEntries(account.id, dao.allOperations(account.ownerId)).forEach { removeEntry(it) }
            }
            removeTemplates(account.ownerId) { it.fromAccountId == account.id || it.toAccountId == account.id }
            val changed =
                account.copy(
                    archivedAt = account.archivedAt ?: Instant.now().toString(),
                    deleted = true,
                    revision = account.revision + 1,
                    pending = true,
                    conflict = false,
                )
            dao.save(changed)
            enqueue(account.ownerId, "account", account.id, account.revision)
        }
        onChange()
    }

    suspend fun category(category: Category) {
        database.withTransaction {
            removeTemplates(category.ownerId) { it.categoryId == category.id }
            dao.categoryBudgets(category.ownerId, category.id).filter { !it.deleted }.forEach { removeBudget(it) }
            val changed =
                category.copy(
                    archivedAt = category.archivedAt ?: Instant.now().toString(),
                    deleted = true,
                    revision = category.revision + 1,
                    pending = true,
                    conflict = false,
                )
            dao.save(changed)
            enqueue(category.ownerId, "category", category.id, category.revision)
        }
        onChange()
    }

    suspend fun budget(budget: Budget) {
        database.withTransaction { removeBudget(budget) }
        onChange()
    }

    suspend fun template(template: RecurringTemplate) {
        database.withTransaction { removeTemplate(template) }
        onChange()
    }

    suspend fun goal(goal: SavingsGoal) {
        require(savedForGoal(goal.id, phaseDao.allEvents(goal.ownerId)) == 0L) {
            "Release the money in this goal before deleting it."
        }
        database.withTransaction {
            phaseDao.save(goal.copy(archived = true, deleted = true, revision = goal.revision + 1, pending = true, conflict = false))
            enqueue(goal.ownerId, "savings_goal", goal.id, goal.revision)
        }
        onChange()
    }

    private suspend fun removeBudget(budget: Budget) {
        dao.save(budget.copy(deleted = true, revision = budget.revision + 1, pending = true, conflict = false))
        enqueue(budget.ownerId, "budget", budget.id, budget.revision)
    }

    private suspend fun removeTemplates(
        ownerId: String,
        uses: (RecurringTemplate) -> Boolean,
    ) {
        phaseDao.allTemplates(ownerId).filter { !it.deleted && uses(it) }.forEach { removeTemplate(it) }
    }

    private suspend fun removeTemplate(template: RecurringTemplate) {
        phaseDao.save(
            template.copy(archived = true, deleted = true, revision = template.revision + 1, pending = true, conflict = false),
        )
        enqueue(template.ownerId, "recurring_template", template.id, template.revision)
    }

    private suspend fun removeEntry(operation: Operation) {
        val changed = operation.copy(deleted = true, revision = operation.revision + 1, pending = true, conflict = false)
        dao.save(changed)
        dao.enqueue(MoneyRepository.command(operation.ownerId, "operation", operation.id, operation.revision, changed.payload()))
        dao
            .receiptsForOperation(operation.ownerId, operation.id)
            .filter { it.state !in setOf("delete", "cancel") }
            .forEach { dao.save(it.copy(state = if (it.state == "upload") "cancel" else "delete", error = null)) }
    }

    private suspend fun enqueue(
        ownerId: String,
        entity: String,
        recordId: String,
        expectedRevision: Int,
    ) {
        val payload: JsonObject = buildJsonObject { put("id", recordId) }
        dao.enqueue(MoneyRepository.command(ownerId, DELETE + entity, recordId, expectedRevision, payload))
    }
}
