package com.cibi.money.data

import kotlinx.serialization.json.JsonObject

/** Every money record for one account: what an export file holds, or what this phone has. */
data class MoneyRecords(
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val cards: List<Card> = emptyList(),
    val operations: List<Operation> = emptyList(),
    val templates: List<RecurringTemplate> = emptyList(),
    val decisions: List<RecurringDecision> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val events: List<SavingsEvent> = emptyList(),
    val history: List<LegacyEntry> = emptyList(),
)

/** One upload: the row to keep on this phone and the change to send to the cloud. */
data class ImportStep(
    val entity: String,
    val recordId: String,
    val expectedRevision: Int,
    val record: Any,
    val payload: JsonObject,
)

/**
 * Turns the records in [file] that [existing] lacks into uploads the server will accept.
 * Anything already here is left as it is. Records are created before whatever refers to
 * them, and archiving and deleting come last, because the server refuses new links to
 * archived or deleted parents.
 */
fun planImport(
    file: MoneyRecords,
    existing: MoneyRecords,
    ownerId: String,
): List<ImportStep> = ImportPlanner(file, existing, ownerId).plan()

private class ImportPlanner(
    private val file: MoneyRecords,
    private val existing: MoneyRecords,
    private val ownerId: String,
) {
    private val steps = mutableListOf<ImportStep>()
    private val finish = mutableListOf<ImportStep>()

    // A new account already has the default categories under other ids: reuse those.
    private val categoryIds: Map<String, String> =
        file.categories
            .mapNotNull { imported ->
                if (existing.categories.any { it.id == imported.id }) return@mapNotNull null
                existing.categories
                    .firstOrNull {
                        !it.deleted &&
                            it.kind == imported.kind &&
                            it.name.trim().equals(
                                imported.name.trim(),
                                ignoreCase = true,
                            )
                    }?.let { imported.id to it.id }
            }.toMap()

    private val decisions = fresh(file.decisions, existing.decisions) { it.id }
    private val decidedOperations = decisions.mapNotNull { it.operationId }.toSet()

    // Deleted entries only matter when a recurring decision points at them.
    private val operations =
        fresh(file.operations, existing.operations) { it.id }
            .filter { !it.deleted || it.id in decidedOperations }
            .map { it.copy(categoryId = mapped(it.categoryId)) }
            .sortedWith(compareBy({ it.entryDate }, { it.createdAt }))
    private val templates =
        fresh(file.templates, existing.templates) { it.id }.map { it.copy(categoryId = mapped(it.categoryId)) }

    private val balances = mutableMapOf<String, Long>()
    private val earmarked = mutableMapOf<String, Long>()
    private val saved = mutableMapOf<Pair<String, String>, Long>()
    private val waiting =
        fresh(file.events, existing.events) { it.id }
            .sortedWith(compareBy<SavingsEvent> { it.entryDate }.thenByDescending { it.amountMinor })
            .toMutableList()

    fun plan(): List<ImportStep> {
        addAccounts()
        addCategories()
        addGoals()
        addDebtsAndCards()
        addBudgets()
        addTemplates()
        decisions.filter { it.operationId == null || operations.none { op -> op.id == it.operationId } }.forEach(::addDecision)
        addOperationsAndSavings()
        deleteTemplates()
        return steps + finish
    }

    private fun <T> fresh(
        imported: List<T>,
        present: List<T>,
        id: (T) -> String,
    ): List<T> {
        val ids = present.map(id).toSet()
        return imported.filter { id(it) !in ids }.distinctBy(id)
    }

    private fun mapped(categoryId: String?) = categoryId?.let { categoryIds[it] ?: it }

    private fun add(
        entity: String,
        recordId: String,
        record: Any,
        payload: JsonObject,
    ) {
        steps += ImportStep(entity, recordId, 0, record, payload)
    }

    private fun addAccounts() {
        existing.accounts.forEach { balances[it.id] = balance(it, existing.operations) }
        fresh(file.accounts, existing.accounts) { it.id }.forEach { account ->
            val row = account.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            balances[row.id] = row.openingBalanceMinor
            val open = row.copy(archivedAt = null, deleted = false)
            add("account", row.id, open, open.payload())
            val closed = row.archivedAt != null || row.deleted
            if (closed) finish += closing("account", row.id, row.deleted, row.copy(revision = 2), row.payload())
        }
    }

    private fun addCategories() {
        fresh(file.categories, existing.categories) { it.id }.filter { it.id !in categoryIds }.forEach { category ->
            val row = category.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            val open = row.copy(archivedAt = null, deleted = false)
            add("category", row.id, open, open.payload())
            val closed = row.archivedAt != null || row.deleted
            if (closed) finish += closing("category", row.id, row.deleted, row.copy(revision = 2), row.payload())
        }
    }

    private fun addGoals() {
        existing.events.forEach(::count)
        fresh(file.goals, existing.goals) { it.id }.forEach { goal ->
            // Created open, so money can be set aside before it is archived again.
            val row = goal.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            val open = row.copy(archived = false, deleted = false)
            add("savings_goal", row.id, open, open.payload())
            val closed = row.archived || row.deleted
            if (closed) finish.add(0, closing("savings_goal", row.id, row.deleted, row.copy(revision = 2), row.payload()))
        }
    }

    private fun addDebtsAndCards() {
        val debtIds = (operations.mapNotNull { it.debtId } + templates.mapNotNull { it.debtId }).toSet()
        fresh(file.debts, existing.debts) { it.id }.filter { !it.deleted || it.id in debtIds }.forEach { debt ->
            val row = debt.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            val open = row.copy(deleted = false, deletedAt = null)
            add("debt", row.id, open, open.payload())
            if (row.deleted) finish.add(0, ImportStep("debt", row.id, 1, row.copy(revision = 2), row.payload()))
        }
        val cardIds = (operations.mapNotNull { it.cardId } + templates.mapNotNull { it.cardId }).toSet()
        fresh(file.cards, existing.cards) { it.id }.filter { !it.deleted || it.id in cardIds }.forEach { card ->
            val row = card.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            val open = row.copy(deleted = false, deletedAt = null)
            add("card", row.id, open, open.payload())
            if (row.deleted) finish.add(0, ImportStep("card", row.id, 1, row.copy(revision = 2), row.payload()))
        }
    }

    private fun addBudgets() {
        val taken = existing.budgets.map { it.categoryId to it.month }.toMutableSet()
        fresh(file.budgets, existing.budgets) { it.id }.forEach { budget ->
            val row =
                budget.copy(
                    ownerId = ownerId,
                    categoryId = requireNotNull(mapped(budget.categoryId)),
                    revision = 1,
                    pending = true,
                    conflict = false,
                )
            if (!row.deleted && taken.add(row.categoryId to row.month)) add("budget", row.id, row, row.payload())
        }
    }

    private fun addTemplates() {
        templates.forEach { template ->
            val row = template.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            val open = row.copy(deleted = false)
            add("recurring_template", row.id, open, open.payload())
        }
    }

    // After the decisions, which the server only accepts for a schedule that still exists.
    private fun deleteTemplates() {
        templates.filter { it.deleted }.forEach {
            val row = it.copy(ownerId = ownerId, revision = 2, pending = true, conflict = false)
            finish += closing("recurring_template", row.id, true, row, row.payload())
        }
    }

    private fun closing(
        entity: String,
        recordId: String,
        deleted: Boolean,
        record: Any,
        payload: JsonObject,
    ) = ImportStep(commandEntity(entity, deleted), recordId, 1, record, payload)

    private fun addDecision(decision: RecurringDecision) {
        val row = decision.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
        add("recurring_decision", row.id, row, row.payload())
    }

    /**
     * The server only accepts savings that fit the account's balance at that moment, so
     * each one is sent as soon as the entries uploaded so far can cover it.
     */
    private fun addOperationsAndSavings() {
        addReadySavings()
        operations.forEach { operation ->
            val row = operation.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
            add("operation", row.id, row.copy(deleted = false), row.copy(deleted = false).payload())
            decisions.filter { it.operationId == row.id }.forEach(::addDecision)
            if (row.deleted) {
                steps += ImportStep("operation", row.id, 1, row.copy(revision = 2), row.payload())
            } else {
                row.fromAccountId?.let { balances[it] = (balances[it] ?: 0) - row.amountMinor }
                row.toAccountId?.let { balances[it] = (balances[it] ?: 0) + row.amountMinor }
                addReadySavings()
            }
        }
        // Whatever never fits is still sent: the server marks it as a conflict to review.
        waiting.toList().forEach(::addEvent)
    }

    private fun addReadySavings() {
        while (true) {
            // Only the oldest waiting change for a goal and account, so a release can't jump ahead.
            val next = waiting.distinctBy { it.goalId to it.accountId }.firstOrNull(::fits) ?: return
            addEvent(next)
        }
    }

    private fun fits(event: SavingsEvent): Boolean =
        if (event.amountMinor > 0) {
            event.amountMinor <= (balances[event.accountId] ?: 0) - (earmarked[event.accountId] ?: 0)
        } else {
            -event.amountMinor <= (saved[event.goalId to event.accountId] ?: 0)
        }

    private fun count(event: SavingsEvent) {
        earmarked[event.accountId] = (earmarked[event.accountId] ?: 0) + event.amountMinor
        val key = event.goalId to event.accountId
        saved[key] = (saved[key] ?: 0) + event.amountMinor
    }

    private fun addEvent(event: SavingsEvent) {
        waiting.remove(event)
        count(event)
        val row = event.copy(ownerId = ownerId, revision = 1, pending = true, conflict = false)
        add("savings_event", row.id, row, row.payload())
    }
}
