package com.cibi.money.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kind: String,
    val name: String,
    val openingMinor: Long,
    val openedOn: String,
    val dueOn: String?,
    val deleted: Boolean = false,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deletedAt: String? = null,
    val note: String = "",
    // Money lent that is not expected back. It stays owed, only marked.
    val defaulted: Boolean = false,
)

@Entity(tableName = "cards")
data class Card(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val openingOwedMinor: Long,
    val openedOn: String,
    val statementDay: Int,
    val dueDay: Int,
    val deleted: Boolean = false,
    val revision: Int = 1,
    val pending: Boolean = false,
    val conflict: Boolean = false,
    val deletedAt: String? = null,
    /** The most the card allows to be owed; 0 when not entered. */
    val limitMinor: Long = 0,
)

@Serializable
data class RemoteDebt(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val kind: String,
    val name: String,
    @SerialName("opening_minor") val openingMinor: Long,
    @SerialName("opened_on") val openedOn: String,
    @SerialName("due_on") val dueOn: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    val revision: Int,
    val note: String = "",
    val defaulted: Boolean = false,
)

@Serializable
data class RemoteCard(
    val id: String,
    @SerialName("user_id") val ownerId: String,
    val name: String,
    @SerialName("opening_owed_minor") val openingOwedMinor: Long,
    @SerialName("opened_on") val openedOn: String,
    @SerialName("statement_day") val statementDay: Int,
    @SerialName("due_day") val dueDay: Int,
    @SerialName("deleted_at") val deletedAt: String? = null,
    val revision: Int,
    @SerialName("limit_minor") val limitMinor: Long = 0,
)

fun RemoteDebt.local() =
    Debt(
        id,
        ownerId,
        kind,
        name,
        openingMinor,
        openedOn,
        dueOn,
        deletedAt != null,
        revision,
        deletedAt = deletedAt,
        note = note,
        defaulted = defaulted,
    )

fun RemoteCard.local() =
    Card(
        id,
        ownerId,
        name,
        openingOwedMinor,
        openedOn,
        statementDay,
        dueDay,
        deletedAt != null,
        revision,
        deletedAt = deletedAt,
        limitMinor = limitMinor,
    )
