package com.cibi.money.data

import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class PhaseFourRepository(
    private val database: MoneyDatabase,
    private val onChange: () -> Unit,
) {
    private val dao = database.money()
    private val phaseDao = database.phaseFour()

    fun templates(ownerId: String) = phaseDao.templates(ownerId)

    fun decisions(ownerId: String) = phaseDao.decisions(ownerId)

    fun goals(ownerId: String) = phaseDao.goals(ownerId)

    fun events(ownerId: String) = phaseDao.events(ownerId)

    suspend fun allEvents(ownerId: String) = phaseDao.allEvents(ownerId)

    suspend fun allTemplates(ownerId: String) = phaseDao.allTemplates(ownerId)

    suspend fun allDecisions(ownerId: String) = phaseDao.allDecisions(ownerId)

    suspend fun saveTemplate(template: RecurringTemplate) {
        require(template.name.trim().length in 1..80 && template.note.length <= 500)
        require(template.amountMinor > 0)
        require(template.kind in setOf("income", "expense", "transfer", "card_purchase", "card_payment", "debt_payment", "debt_collection"))
        require(template.cadence in setOf("daily", "weekly", "monthly", "yearly"))
        val start = LocalDate.parse(template.startOn)
        require(template.endOn == null || !LocalDate.parse(template.endOn).isBefore(start))
        val existing = phaseDao.template(template.id, template.ownerId)
        if (existing != null) {
            val decisions = phaseDao.allDecisions(template.ownerId).filter { it.templateId == template.id }
            require(
                decisions.isEmpty() ||
                    (template.kind == existing.kind && template.cadence == existing.cadence && template.startOn == existing.startOn),
            ) {
                "A schedule with past decisions cannot change its type or start date. Create a new template instead."
            }
            require(template.endOn == null || decisions.all { it.scheduledOn <= template.endOn })
        }
        val changed = template.copy(name = template.name.trim(), revision = (existing?.revision ?: 0) + 1, pending = true, conflict = false)
        database.withTransaction {
            phaseDao.save(changed)
            dao.enqueue(
                MoneyRepository.command(template.ownerId, "recurring_template", template.id, existing?.revision ?: 0, changed.payload()),
            )
        }
        onChange()
    }

    suspend fun decide(
        template: RecurringTemplate,
        scheduledOn: String,
        operation: Operation?,
    ) {
        require(!template.archived)
        val scheduled = LocalDate.parse(scheduledOn)
        require(scheduled in occurrences(template, if (operation == null) LocalDate.now().plusYears(2) else LocalDate.now()))
        val id = occurrenceId(template.id, scheduledOn)
        require(phaseDao.decision(id, template.ownerId) == null) { "This occurrence was already confirmed or skipped." }
        if (operation != null) {
            require(operation.id == occurrenceOperationId(template.id, scheduledOn))
            require(operation.ownerId == template.ownerId && operation.kind == template.kind)
            validateOperation(operation, dao)
        }
        val decision =
            RecurringDecision(
                id,
                template.ownerId,
                template.id,
                scheduledOn,
                if (operation ==
                    null
                ) {
                    "skipped"
                } else {
                    "confirmed"
                },
                operation?.id,
                pending = true,
            )
        database.withTransaction {
            if (operation != null) {
                require(dao.operation(operation.id, operation.ownerId) == null)
                dao.save(operation.copy(revision = 1, pending = true))
                dao.enqueue(MoneyRepository.command(operation.ownerId, "operation", operation.id, 0, operation.payload()))
            }
            phaseDao.save(decision)
            dao.enqueue(MoneyRepository.command(decision.ownerId, "recurring_decision", id, 0, decision.payload()))
        }
        onChange()
    }

    suspend fun saveGoal(goal: SavingsGoal) {
        require(goal.name.trim().length in 1..80 && goal.targetMinor > 0)
        LocalDate.parse(goal.createdOn)
        require(goal.targetOn == null || !LocalDate.parse(goal.targetOn).isBefore(LocalDate.parse(goal.createdOn)))
        val existing = phaseDao.goal(goal.id, goal.ownerId)
        val changed = goal.copy(name = goal.name.trim(), revision = (existing?.revision ?: 0) + 1, pending = true, conflict = false)
        database.withTransaction {
            phaseDao.save(changed)
            dao.enqueue(MoneyRepository.command(goal.ownerId, "savings_goal", goal.id, existing?.revision ?: 0, changed.payload()))
        }
        onChange()
    }

    suspend fun recordSavings(
        goal: SavingsGoal,
        account: Account,
        amountMinor: Long,
        date: String,
        note: String,
    ) {
        require((!goal.archived || amountMinor < 0) && account.archivedAt == null && account.ownerId == goal.ownerId)
        require(amountMinor != 0L && note.length <= 500)
        val day = LocalDate.parse(date)
        require(!day.isAfter(LocalDate.now()) && date >= account.openedOn)
        val events = phaseDao.allEvents(goal.ownerId)
        if (amountMinor > 0) {
            require(
                amountMinor <= unearmarked(account, dao.allOperations(goal.ownerId), events),
            ) { "Not enough unearmarked money in this account." }
        } else {
            val earmarked = events.filter { it.goalId == goal.id && it.accountId == account.id }.sumOf { it.amountMinor }
            require(-amountMinor <= earmarked) { "Withdrawal exceeds this goal's earmark in the selected account." }
        }
        val event =
            SavingsEvent(UUID.randomUUID().toString(), goal.ownerId, goal.id, account.id, amountMinor, date, note.trim(), pending = true)
        database.withTransaction {
            phaseDao.save(event)
            dao.enqueue(MoneyRepository.command(event.ownerId, "savings_event", event.id, 0, event.payload()))
        }
        onChange()
    }

    fun confirmedOperation(
        template: RecurringTemplate,
        date: String,
    ): Operation =
        Operation(
            id = occurrenceOperationId(template.id, date),
            ownerId = template.ownerId,
            kind = template.kind,
            amountMinor = template.amountMinor,
            fromAccountId = template.fromAccountId,
            toAccountId = template.toAccountId,
            categoryId = template.categoryId,
            paymentMethod = null,
            note = template.note.ifBlank { template.name },
            entryDate = date,
            createdAt = Instant.now().toString(),
            debtId = template.debtId,
            cardId = template.cardId,
        )
}
