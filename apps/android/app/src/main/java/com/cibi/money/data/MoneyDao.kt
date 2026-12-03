package com.cibi.money.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MoneyDao {
    @Query("SELECT * FROM receipts WHERE ownerId = :ownerId ORDER BY fileName")
    fun receipts(ownerId: String): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE ownerId = :ownerId AND operationId = :operationId")
    suspend fun receiptsForOperation(
        ownerId: String,
        operationId: String,
    ): List<Receipt>

    @Query("SELECT * FROM receipts WHERE ownerId = :ownerId AND state != 'synced'")
    suspend fun pendingReceipts(ownerId: String): List<Receipt>

    @Query("SELECT COUNT(*) FROM receipts WHERE ownerId = :ownerId AND state != 'synced'")
    suspend fun pendingReceiptCount(ownerId: String): Int

    @Query("SELECT * FROM receipts WHERE ownerId = :ownerId AND id = :id")
    suspend fun receipt(
        ownerId: String,
        id: String,
    ): Receipt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(receipt: Receipt)

    @Query("DELETE FROM receipts WHERE ownerId = :ownerId AND id = :id")
    suspend fun deleteReceipt(
        ownerId: String,
        id: String,
    )

    @Query("SELECT * FROM accounts WHERE ownerId = :ownerId ORDER BY name")
    fun accounts(ownerId: String): Flow<List<Account>>

    @Query("SELECT * FROM categories WHERE ownerId = :ownerId ORDER BY kind, name")
    fun categories(ownerId: String): Flow<List<Category>>

    @Query("SELECT * FROM budgets WHERE ownerId = :ownerId ORDER BY month DESC")
    fun budgets(ownerId: String): Flow<List<Budget>>

    @Query("SELECT * FROM debts WHERE ownerId = :ownerId ORDER BY name")
    fun debts(ownerId: String): Flow<List<Debt>>

    @Query("SELECT * FROM cards WHERE ownerId = :ownerId ORDER BY name")
    fun cards(ownerId: String): Flow<List<Card>>

    @Query("SELECT * FROM debts WHERE ownerId = :ownerId")
    suspend fun allDebts(ownerId: String): List<Debt>

    @Query("SELECT * FROM cards WHERE ownerId = :ownerId")
    suspend fun allCards(ownerId: String): List<Card>

    @Query("SELECT * FROM debts WHERE id = :id AND ownerId = :ownerId")
    suspend fun debt(
        id: String,
        ownerId: String,
    ): Debt?

    @Query("SELECT * FROM cards WHERE id = :id AND ownerId = :ownerId")
    suspend fun card(
        id: String,
        ownerId: String,
    ): Card?

    @Query("SELECT COUNT(*) FROM operations WHERE ownerId = :ownerId AND debtId = :debtId AND deleted = 0")
    suspend fun activeDebtEntries(
        ownerId: String,
        debtId: String,
    ): Int

    @Query("SELECT COUNT(*) FROM operations WHERE ownerId = :ownerId AND cardId = :cardId AND deleted = 0")
    suspend fun activeCardEntries(
        ownerId: String,
        cardId: String,
    ): Int

    @Query("SELECT * FROM budgets WHERE ownerId = :ownerId AND categoryId = :categoryId AND month = :month LIMIT 1")
    suspend fun budget(
        ownerId: String,
        categoryId: String,
        month: String,
    ): Budget?

    @Query("SELECT * FROM budgets WHERE id = :id AND ownerId = :ownerId")
    suspend fun budget(
        id: String,
        ownerId: String,
    ): Budget?

    @Query("SELECT * FROM budgets WHERE ownerId = :ownerId AND categoryId = :categoryId")
    suspend fun categoryBudgets(
        ownerId: String,
        categoryId: String,
    ): List<Budget>

    @Query("SELECT * FROM operations WHERE ownerId = :ownerId ORDER BY entryDate DESC, createdAt DESC")
    fun operations(ownerId: String): Flow<List<Operation>>

    @Query("SELECT * FROM legacy_entries WHERE ownerId = :ownerId ORDER BY entryDate DESC")
    fun legacyEntries(ownerId: String): Flow<List<LegacyEntry>>

    @Query("SELECT * FROM operations WHERE ownerId = :ownerId")
    suspend fun allOperations(ownerId: String): List<Operation>

    @Query("SELECT * FROM accounts WHERE id = :id AND ownerId = :ownerId")
    suspend fun account(
        id: String,
        ownerId: String,
    ): Account?

    @Query("SELECT * FROM categories WHERE id = :id AND ownerId = :ownerId")
    suspend fun category(
        id: String,
        ownerId: String,
    ): Category?

    @Query("SELECT * FROM operations WHERE id = :id AND ownerId = :ownerId")
    suspend fun operation(
        id: String,
        ownerId: String,
    ): Operation?

    @Query("SELECT * FROM outbox WHERE ownerId = :ownerId ORDER BY sequence")
    suspend fun commands(ownerId: String): List<OutboxCommand>

    @Query("SELECT COUNT(*) FROM outbox WHERE ownerId = :ownerId AND recordId = :id")
    suspend fun pendingCount(
        ownerId: String,
        id: String,
    ): Int

    @Query("SELECT COUNT(*) FROM outbox WHERE ownerId = :ownerId")
    suspend fun pendingCount(ownerId: String): Int

    @Query("SELECT COUNT(*) FROM outbox WHERE ownerId = :ownerId AND recordId = :id AND conflict = 1")
    suspend fun conflictCount(
        ownerId: String,
        id: String,
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(account: Account)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(category: Category)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(budget: Budget)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(debt: Debt)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(card: Card)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(operation: Operation)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entry: LegacyEntry)

    @Insert
    suspend fun enqueue(command: OutboxCommand)

    @Query("DELETE FROM outbox WHERE sequence = :sequence")
    suspend fun removeCommand(sequence: Long)

    @Query("DELETE FROM outbox WHERE ownerId = :ownerId AND recordId = :recordId")
    suspend fun removeCommands(
        ownerId: String,
        recordId: String,
    )

    @Query("UPDATE outbox SET conflict = 1 WHERE sequence = :sequence")
    suspend fun markConflict(sequence: Long)

    @Query("DELETE FROM accounts WHERE ownerId = :ownerId")
    suspend fun clearAccounts(ownerId: String)

    @Query("DELETE FROM categories WHERE ownerId = :ownerId")
    suspend fun clearCategories(ownerId: String)

    @Query("DELETE FROM operations WHERE ownerId = :ownerId")
    suspend fun clearOperations(ownerId: String)

    @Query("DELETE FROM legacy_entries WHERE ownerId = :ownerId")
    suspend fun clearLegacy(ownerId: String)

    @Query("DELETE FROM accounts WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteAccount(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM categories WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteCategory(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM budgets WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteBudget(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM debts WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteDebt(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM cards WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteCard(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM operations WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteOperation(
        id: String,
        ownerId: String,
    )
}
