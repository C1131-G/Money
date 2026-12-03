package com.cibi.money.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Entity(tableName = "recurring_templates")
data class RecurringTemplate(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val kind: String,
    val cadence: String,
    val startOn: String,
    val endOn: String?,
    val amountMinor: Long,
    val fromAccountId: String?,
    val toAccountId: String?,
    val categoryId: String?,
    val debtId: String?,
    val cardId: String?,
    val note: String,
    val archived: Boolean = false,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
)

@Entity(tableName = "recurring_decisions")
data class RecurringDecision(
    @PrimaryKey val id: String,
    val ownerId: String,
    val templateId: String,
    val scheduledOn: String,
    val status: String,
    val operationId: String?,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
)

@Entity(tableName = "savings_goals")
data class SavingsGoal(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val targetMinor: Long,
    val createdOn: String,
    val targetOn: String?,
    val archived: Boolean = false,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
)

@Entity(tableName = "savings_events")
data class SavingsEvent(
    @PrimaryKey val id: String,
    val ownerId: String,
    val goalId: String,
    val accountId: String,
    val amountMinor: Long,
    val entryDate: String,
    val note: String,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
)

@Serializable
data class RemoteRecurringTemplate(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val name: String,
    val kind: String,
    val cadence: String,
    @SerialName("start_on") val startOn: String,
    @SerialName("end_on") val endOn: String? = null,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("from_account_id") val fromAccountId: String? = null,
    @SerialName("to_account_id") val toAccountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("debt_id") val debtId: String? = null,
    @SerialName("card_id") val cardId: String? = null,
    val note: String,
    val archived: Boolean,
    val revision: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class RemoteRecurringDecision(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    @SerialName("template_id") val templateId: String,
    @SerialName("scheduled_on") val scheduledOn: String,
    val status: String,
    @SerialName("operation_id") val operationId: String? = null,
    val revision: Int,
)

@Serializable
data class RemoteSavingsGoal(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val name: String,
    @SerialName("target_minor") val targetMinor: Long,
    @SerialName("created_on") val createdOn: String,
    @SerialName("target_on") val targetOn: String? = null,
    val archived: Boolean,
    val revision: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class RemoteSavingsEvent(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    @SerialName("goal_id") val goalId: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("entry_date") val entryDate: String,
    val note: String,
    val revision: Int,
)

fun RemoteRecurringTemplate.local() =
    RecurringTemplate(
        id,
        ownerId,
        name,
        kind,
        cadence,
        startOn,
        endOn,
        amountMinor,
        fromAccountId,
        toAccountId,
        categoryId,
        debtId,
        cardId,
        note,
        archived,
        revision,
        deleted = deletedAt != null,
    )

fun RemoteRecurringDecision.local() = RecurringDecision(id, ownerId, templateId, scheduledOn, status, operationId, revision)

fun RemoteSavingsGoal.local() =
    SavingsGoal(
        id,
        ownerId,
        name,
        targetMinor,
        createdOn,
        targetOn,
        archived,
        revision,
        deleted = deletedAt != null,
    )

fun RemoteSavingsEvent.local() = SavingsEvent(id, ownerId, goalId, accountId, amountMinor, entryDate, note, revision)
