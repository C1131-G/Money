package com.cibi.money.data

import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class DebtCardRepository(
    private val database: MoneyDatabase,
    private val scheduleSync: () -> Unit,
) {
    private val dao = database.money()

    fun debts(ownerId: String) = dao.debts(ownerId)

    fun cards(ownerId: String) = dao.cards(ownerId)

    suspend fun addDebt(
        ownerId: String,
        kind: String,
        name: String,
        openingMinor: Long,
        dueOn: String?,
        note: String,
        defaulted: Boolean,
    ) {
        require(kind in setOf("borrowed", "lent", "loan"))
        require(name.trim().length in 1..80 && openingMinor >= 0 && note.length <= 1000)
        dueOn?.let(LocalDate::parse)
        val debt =
            Debt(
                UUID.randomUUID().toString(),
                ownerId,
                kind,
                name.trim(),
                openingMinor,
                LocalDate.now().toString(),
                dueOn,
                pending = true,
                note = note.trim(),
                defaulted = defaulted && kind == "lent",
            )
        database.withTransaction {
            dao.save(debt)
            dao.enqueue(MoneyRepository.command(ownerId, "debt", debt.id, 0, debt.payload()))
        }
        scheduleSync()
    }

    suspend fun updateDebt(
        debt: Debt,
        name: String,
        openingMinor: Long,
        dueOn: String?,
        note: String,
        defaulted: Boolean,
    ) {
        require(name.trim().length in 1..80 && openingMinor >= 0 && note.length <= 1000)
        dueOn?.let(LocalDate::parse)
        val changed =
            debt.copy(
                note = note.trim(),
                defaulted = defaulted && debt.kind == "lent",
                name = name.trim(),
                openingMinor = openingMinor,
                dueOn = dueOn,
                revision = debt.revision + 1,
                pending = true,
                conflict = false,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(MoneyRepository.command(debt.ownerId, "debt", debt.id, debt.revision, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun addCard(
        ownerId: String,
        name: String,
        openingMinor: Long,
        statementDay: Int,
        dueDay: Int,
        limitMinor: Long = 0,
    ) {
        require(name.trim().length in 1..80 && openingMinor >= 0 && limitMinor >= 0)
        require(statementDay in 1..31 && dueDay in 1..31)
        val card =
            Card(
                UUID.randomUUID().toString(),
                ownerId,
                name.trim(),
                openingMinor,
                LocalDate.now().toString(),
                statementDay,
                dueDay,
                pending = true,
                limitMinor = limitMinor,
            )
        database.withTransaction {
            dao.save(card)
            dao.enqueue(MoneyRepository.command(ownerId, "card", card.id, 0, card.payload()))
        }
        scheduleSync()
    }

    suspend fun updateCard(
        card: Card,
        name: String,
        openingMinor: Long,
        statementDay: Int,
        dueDay: Int,
        limitMinor: Long,
    ) {
        require(name.trim().length in 1..80 && openingMinor >= 0 && limitMinor >= 0)
        require(statementDay in 1..31 && dueDay in 1..31)
        val changed =
            card.copy(
                name = name.trim(),
                openingOwedMinor = openingMinor,
                statementDay = statementDay,
                dueDay = dueDay,
                limitMinor = limitMinor,
                revision = card.revision + 1,
                pending = true,
                conflict = false,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(MoneyRepository.command(card.ownerId, "card", card.id, card.revision, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun deleteDebt(debt: Debt) {
        require(dao.activeDebtEntries(debt.ownerId, debt.id) == 0) { "Delete this debt's entries first." }
        val changed =
            debt.copy(
                deleted = true,
                deletedAt = Instant.now().toString(),
                revision = debt.revision + 1,
                pending = true,
                conflict = false,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(MoneyRepository.command(debt.ownerId, "debt", debt.id, debt.revision, changed.payload()))
        }
        scheduleSync()
    }

    suspend fun deleteCard(card: Card) {
        require(dao.activeCardEntries(card.ownerId, card.id) == 0) { "Delete this card's entries first." }
        val changed =
            card.copy(
                deleted = true,
                deletedAt = Instant.now().toString(),
                revision = card.revision + 1,
                pending = true,
                conflict = false,
            )
        database.withTransaction {
            dao.save(changed)
            dao.enqueue(MoneyRepository.command(card.ownerId, "card", card.id, card.revision, changed.payload()))
        }
        scheduleSync()
    }
}
