package com.cibi.money.data

import androidx.room.withTransaction
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.DateTimeException

private const val NOT_AN_EXPORT = "That file isn't a Cmon export."

/**
 * Adds the records of an export file that this account doesn't have yet, then queues them
 * for upload. Needs a connection, so nothing newer in the cloud is mistaken as missing.
 * Returns how many records were added. Receipt files are not part of an export.
 */
suspend fun MoneyRepository.importJson(
    ownerId: String,
    text: String,
): Int {
    val file =
        try {
            parseExport(text, ownerId)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException(NOT_AN_EXPORT, error)
        } catch (error: DateTimeException) {
            throw IllegalArgumentException(NOT_AN_EXPORT, error)
        }
    return withContext(NonCancellable) {
        try {
            sync.run(ownerId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw IllegalStateException("Connect to the internet and let your changes sync, then import.", error)
        }
        val existing = snapshot(ownerId)
        val steps = planImport(file, existing, ownerId)
        val history = file.history.filter { entry -> existing.history.none { it.id == entry.id } }
        uploadHistory(ownerId, history)
        database.withTransaction {
            history.forEach { databaseDao().save(it) }
            steps.forEach { step ->
                saveRow(step.record)
                databaseDao().enqueue(
                    MoneyRepository.command(ownerId, step.entity, step.recordId, step.expectedRevision, step.payload),
                )
            }
        }
        scheduleSync()
        scheduleReminders()
        history.size + steps.count { it.expectedRevision == 0 }
    }
}

private suspend fun MoneyRepository.snapshot(ownerId: String) =
    MoneyRecords(
        accounts = accounts(ownerId).first(),
        categories = categories(ownerId).first(),
        budgets = budgets(ownerId).first(),
        debts = databaseDao().allDebts(ownerId),
        cards = databaseDao().allCards(ownerId),
        operations = databaseDao().allOperations(ownerId),
        templates = phaseFour.allTemplates(ownerId),
        decisions = phaseFour.allDecisions(ownerId),
        goals = phaseFour.goals(ownerId).first(),
        events = phaseFour.allEvents(ownerId),
        history = legacyEntries(ownerId).first(),
    )

/** Earlier history is read-only in the app, so it goes straight to its table. */
private suspend fun MoneyRepository.uploadHistory(
    ownerId: String,
    history: List<LegacyEntry>,
) {
    if (history.isEmpty()) return
    client.from("money_entries").insert(
        history.map { entry ->
            buildJsonObject {
                put("id", entry.id)
                put("user_id", ownerId)
                put("amount_minor", entry.amountMinor)
                put("kind", entry.kind)
                put("note", entry.note)
                put("entry_date", entry.entryDate)
            }
        },
    )
}

private suspend fun MoneyRepository.saveRow(record: Any) {
    val dao = databaseDao()
    val later = database.phaseFour()
    when (record) {
        is Account -> dao.save(record)
        is Category -> dao.save(record)
        is Budget -> dao.save(record)
        is Debt -> dao.save(record)
        is Card -> dao.save(record)
        is Operation -> dao.save(record)
        is RecurringTemplate -> later.save(record)
        is RecurringDecision -> later.save(record)
        is SavingsGoal -> later.save(record)
        is SavingsEvent -> later.save(record)
        else -> error("Unknown record")
    }
}
