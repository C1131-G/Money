package com.cibi.money.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun RecurringTemplate.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("kind", kind)
        put("cadence", cadence)
        put("start_on", startOn)
        endOn?.let { put("end_on", it) }
        put("amount_minor", amountMinor)
        fromAccountId?.let { put("from_account_id", it) }
        toAccountId?.let { put("to_account_id", it) }
        categoryId?.let { put("category_id", it) }
        debtId?.let { put("debt_id", it) }
        cardId?.let { put("card_id", it) }
        put("note", note)
        put("archived", archived)
        if (deleted) put("deleted", true)
    }

fun RecurringDecision.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("template_id", templateId)
        put("scheduled_on", scheduledOn)
        put("status", status)
        operationId?.let { put("operation_id", it) }
    }

fun SavingsGoal.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("name", name)
        put("target_minor", targetMinor)
        put("created_on", createdOn)
        targetOn?.let { put("target_on", it) }
        put("archived", archived)
        if (deleted) put("deleted", true)
    }

fun SavingsEvent.payload(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("goal_id", goalId)
        put("account_id", accountId)
        put("amount_minor", amountMinor)
        put("entry_date", entryDate)
        put("note", note)
    }
