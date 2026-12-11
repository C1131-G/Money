package com.cibi.money.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val kind: String,
    val openingBalanceMinor: Long,
    val openedOn: String,
    val archivedAt: String? = null,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val kind: String,
    val archivedAt: String? = null,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
)

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val id: String,
    val ownerId: String,
    val categoryId: String,
    val month: String,
    val limitMinor: Long,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
)

@Entity(tableName = "operations")
data class Operation(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kind: String,
    val amountMinor: Long,
    val fromAccountId: String?,
    val toAccountId: String?,
    val categoryId: String?,
    val paymentMethod: String?,
    val note: String,
    val entryDate: String,
    val createdAt: String,
    val deleted: Boolean = false,
    val debtId: String? = null,
    val cardId: String? = null,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    /** Months a card purchase is split over, one part on each bill; 0 when it is billed at once. */
    val emiMonths: Int = 0,
)

@Entity(tableName = "legacy_entries")
data class LegacyEntry(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kind: String,
    val amountMinor: Long,
    val note: String,
    val entryDate: String,
)

@Entity(tableName = "outbox")
data class OutboxCommand(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val commandId: String,
    val ownerId: String,
    val entity: String,
    val recordId: String,
    val expectedRevision: Int,
    val payload: String,
    val conflict: Boolean = false,
)

@Serializable
data class RemoteAccount(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val name: String,
    val kind: String,
    @SerialName("opening_balance_minor") val openingBalanceMinor: Long,
    @SerialName("opened_on") val openedOn: String,
    @SerialName("archived_at") val archivedAt: String? = null,
    val revision: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class RemoteCategory(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val name: String,
    val kind: String,
    @SerialName("archived_at") val archivedAt: String? = null,
    val revision: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class RemoteBudget(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    @SerialName("category_id") val categoryId: String,
    val month: String,
    @SerialName("limit_minor") val limitMinor: Long,
    val revision: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class RemoteOperation(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val kind: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("from_account_id") val fromAccountId: String? = null,
    @SerialName("to_account_id") val toAccountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("payment_method") val paymentMethod: String? = null,
    val note: String,
    @SerialName("entry_date") val entryDate: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("debt_id") val debtId: String? = null,
    @SerialName("card_id") val cardId: String? = null,
    val revision: Int,
    @SerialName("emi_months") val emiMonths: Int = 0,
)

fun RemoteAccount.local() =
    Account(
        id,
        ownerId,
        name,
        kind,
        openingBalanceMinor,
        openedOn,
        archivedAt,
        revision,
        deleted = deletedAt != null,
    )

fun RemoteCategory.local() = Category(id, ownerId, name, kind, archivedAt, revision, deleted = deletedAt != null)

fun RemoteBudget.local() = Budget(id, ownerId, categoryId, month.take(7), limitMinor, revision, deleted = deletedAt != null)

fun RemoteOperation.local() =
    Operation(
        id,
        ownerId,
        kind,
        amountMinor,
        fromAccountId,
        toAccountId,
        categoryId,
        paymentMethod,
        note,
        entryDate,
        createdAt,
        deletedAt != null,
        debtId,
        cardId,
        revision,
        emiMonths = emiMonths,
    )

fun MoneyEntry.local() = LegacyEntry(id, userId, kind, amountMinor, note, entryDate)
