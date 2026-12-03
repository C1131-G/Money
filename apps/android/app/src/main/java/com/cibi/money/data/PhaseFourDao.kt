package com.cibi.money.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PhaseFourDao {
    @Query("SELECT * FROM recurring_templates WHERE ownerId = :ownerId ORDER BY name")
    fun templates(ownerId: String): Flow<List<RecurringTemplate>>

    @Query("SELECT * FROM recurring_decisions WHERE ownerId = :ownerId ORDER BY scheduledOn DESC")
    fun decisions(ownerId: String): Flow<List<RecurringDecision>>

    @Query("SELECT * FROM savings_goals WHERE ownerId = :ownerId ORDER BY name")
    fun goals(ownerId: String): Flow<List<SavingsGoal>>

    @Query("SELECT * FROM savings_events WHERE ownerId = :ownerId ORDER BY entryDate DESC, id DESC")
    fun events(ownerId: String): Flow<List<SavingsEvent>>

    @Query("SELECT * FROM recurring_templates WHERE id = :id AND ownerId = :ownerId")
    suspend fun template(
        id: String,
        ownerId: String,
    ): RecurringTemplate?

    @Query("SELECT * FROM recurring_decisions WHERE id = :id AND ownerId = :ownerId")
    suspend fun decision(
        id: String,
        ownerId: String,
    ): RecurringDecision?

    @Query("SELECT * FROM savings_goals WHERE id = :id AND ownerId = :ownerId")
    suspend fun goal(
        id: String,
        ownerId: String,
    ): SavingsGoal?

    @Query("SELECT * FROM savings_events WHERE id = :id AND ownerId = :ownerId")
    suspend fun event(
        id: String,
        ownerId: String,
    ): SavingsEvent?

    @Query("SELECT * FROM savings_events WHERE ownerId = :ownerId")
    suspend fun allEvents(ownerId: String): List<SavingsEvent>

    @Query("SELECT * FROM recurring_templates WHERE ownerId = :ownerId")
    suspend fun allTemplates(ownerId: String): List<RecurringTemplate>

    @Query("SELECT * FROM recurring_decisions WHERE ownerId = :ownerId")
    suspend fun allDecisions(ownerId: String): List<RecurringDecision>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(record: RecurringTemplate)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(record: RecurringDecision)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(record: SavingsGoal)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(record: SavingsEvent)

    @Query("DELETE FROM recurring_templates WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteTemplate(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM recurring_decisions WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteDecision(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM savings_goals WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteGoal(
        id: String,
        ownerId: String,
    )

    @Query("DELETE FROM savings_events WHERE id = :id AND ownerId = :ownerId")
    suspend fun deleteEvent(
        id: String,
        ownerId: String,
    )
}
