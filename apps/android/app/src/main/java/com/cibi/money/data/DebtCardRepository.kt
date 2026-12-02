package com.cibi.money.data

import androidx.room.withTransaction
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
    ) {
        require(kind in setOf("borrowed", "lent", "loan"))
        require(name.trim().length in 1..80 && openingMinor >= 0)
        require(dueOn == null || LocalDate.parse(dueOn) >= LocalDate.now())
        val debt =
            Debt(UUID.randomUUID().toString(), ownerId, kind, name.trim(), openingMinor, LocalDate.now().toString(), dueOn, pending = true)
        database.withTransaction {
            dao.save(debt)
            dao.enqueue(MoneyRepository.command(ownerId, "debt", debt.id, 0, debt.payload()))
        }
        scheduleSync()
    }

    suspend fun updateDebt(
        debt: Debt,
        name: String,
        dueOn: String?,
    ) {
        require(name.trim().length in 1..80)
        dueOn?.let(LocalDate::parse)
        val changed = debt.copy(name = name.trim(), dueOn = dueOn, revision = debt.revision + 1, pending = true, conflict = false)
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
    ) {
        require(name.trim().length in 1..80 && openingMinor >= 0)
        require(statementDay in 1..28 && dueDay in 1..28)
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
        statementDay: Int,
        dueDay: Int,
    ) {
        require(name.trim().length in 1..80)
        require(statementDay in 1..28 && dueDay in 1..28)
        val changed =
            card.copy(
                name = name.trim(),
                statementDay = statementDay,
                dueDay = dueDay,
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
