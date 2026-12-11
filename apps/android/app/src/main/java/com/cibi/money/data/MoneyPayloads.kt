package com.cibi.money.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ChangeRequest(
    @SerialName("p_command_id") val commandId: String,
    @SerialName("p_entity") val entity: String,
    @SerialName("p_record") val record: JsonObject,
    @SerialName("p_expected_revision") val expectedRevision: Int,
)

fun Account.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("kind", kind)
        put("opening_balance_minor", openingBalanceMinor)
        put("opened_on", openedOn)
        archivedAt?.let { put("archived_at", it) }
        if (deleted) put("deleted", true)
    }

fun Category.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("kind", kind)
        archivedAt?.let { put("archived_at", it) }
        if (deleted) put("deleted", true)
    }

fun Budget.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("category_id", categoryId)
        put("month", month)
        put("limit_minor", limitMinor)
        if (deleted) put("deleted", true)
    }

fun Debt.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("kind", kind)
        put("name", name)
        put("opening_minor", openingMinor)
        put("opened_on", openedOn)
        dueOn?.let { put("due_on", it) }
        put("note", note)
        put("defaulted", defaulted)
        put("deleted", deleted)
    }

fun Card.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("opening_owed_minor", openingOwedMinor)
        put("opened_on", openedOn)
        put("statement_day", statementDay)
        put("due_day", dueDay)
        put("limit_minor", limitMinor)
        put("deleted", deleted)
    }

fun Operation.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("kind", kind)
        put("amount_minor", amountMinor)
        fromAccountId?.let { put("from_account_id", it) }
        toAccountId?.let { put("to_account_id", it) }
        categoryId?.let { put("category_id", it) }
        paymentMethod?.let { put("payment_method", it) }
        put("note", note)
        put("entry_date", entryDate)
        put("deleted", deleted)
        debtId?.let { put("debt_id", it) }
        cardId?.let { put("card_id", it) }
        put("emi_months", emiMonths)
    }
