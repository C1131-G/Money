package com.cibi.money.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Reads a file written by [exportJson]. Ids and dates are checked here, because the server
 * would keep rejecting a malformed one and hold up every later change.
 */
fun parseExport(
    text: String,
    ownerId: String,
): MoneyRecords {
    val root = Json.parseToJsonElement(text).jsonObject
    require(root.text("app") == "cmon" && root.number("version") == 1L) { "That file isn't a Cmon export." }

    fun <T> list(
        name: String,
        read: (JsonObject) -> T,
    ): List<T> = root[name]?.jsonArray?.map { read(it.jsonObject) }.orEmpty()

    return MoneyRecords(
        accounts =
            list("accounts") {
                Account(
                    it.id("id"),
                    ownerId,
                    it.text("name"),
                    it.text("kind"),
                    it.number("opening_balance_minor"),
                    it.date("opened_on"),
                    it.optional("archived_at"),
                    deleted = it.flag("deleted"),
                )
            },
        categories =
            list("categories") {
                Category(it.id("id"), ownerId, it.text("name"), it.text("kind"), it.optional("archived_at"), deleted = it.flag("deleted"))
            },
        budgets =
            list("budgets") {
                val month = YearMonth.parse(it.text("month")).toString()
                Budget(it.id("id"), ownerId, it.id("category_id"), month, it.number("limit_minor"), deleted = it.flag("deleted"))
            },
        debts =
            list("debts") {
                Debt(
                    it.id("id"),
                    ownerId,
                    it.text("kind"),
                    it.text("name"),
                    it.number("opening_minor"),
                    it.date("opened_on"),
                    it.optionalDate("due_on"),
                    it.flag("deleted"),
                    note = it.optional("note").orEmpty(),
                    defaulted = it.flag("defaulted"),
                )
            },
        cards =
            list("cards") {
                Card(
                    it.id("id"),
                    ownerId,
                    it.text("name"),
                    it.number("opening_owed_minor"),
                    it.date("opened_on"),
                    it.number("statement_day").toInt(),
                    it.number("due_day").toInt(),
                    it.flag("deleted"),
                    limitMinor = it.optional("limit_minor")?.toLongOrNull() ?: 0,
                )
            },
        operations =
            list("operations") {
                Operation(
                    id = it.id("id"),
                    ownerId = ownerId,
                    kind = it.text("kind"),
                    amountMinor = it.number("amount_minor"),
                    fromAccountId = it.optionalId("from_account_id"),
                    toAccountId = it.optionalId("to_account_id"),
                    categoryId = it.optionalId("category_id"),
                    paymentMethod = it.optional("payment_method"),
                    note = it.optional("note").orEmpty(),
                    entryDate = it.date("entry_date"),
                    createdAt = it.optional("created_at") ?: Instant.now().toString(),
                    deleted = it.flag("deleted"),
                    debtId = it.optionalId("debt_id"),
                    cardId = it.optionalId("card_id"),
                    emiMonths = it.optional("emi_months")?.toIntOrNull() ?: 0,
                )
            },
        templates =
            list("recurringTemplates") {
                RecurringTemplate(
                    it.id("id"),
                    ownerId,
                    it.text("name"),
                    it.text("kind"),
                    it.text("cadence"),
                    it.date("start_on"),
                    it.optionalDate("end_on"),
                    it.number("amount_minor"),
                    it.optionalId("from_account_id"),
                    it.optionalId("to_account_id"),
                    it.optionalId("category_id"),
                    it.optionalId("debt_id"),
                    it.optionalId("card_id"),
                    it.optional("note").orEmpty(),
                    it.flag("archived"),
                    deleted = it.flag("deleted"),
                )
            },
        decisions =
            list("recurringDecisions") {
                RecurringDecision(
                    it.id("id"),
                    ownerId,
                    it.id("template_id"),
                    it.date("scheduled_on"),
                    it.text("status"),
                    it.optionalId("operation_id"),
                )
            },
        goals =
            list("savingsGoals") {
                SavingsGoal(
                    it.id("id"),
                    ownerId,
                    it.text("name"),
                    it.number("target_minor"),
                    it.date("created_on"),
                    it.optionalDate("target_on"),
                    it.flag("archived"),
                    deleted = it.flag("deleted"),
                )
            },
        events =
            list("savingsEvents") {
                SavingsEvent(
                    it.id("id"),
                    ownerId,
                    it.id("goal_id"),
                    it.id("account_id"),
                    it.number("amount_minor"),
                    it.date("entry_date"),
                    it.optional("note").orEmpty(),
                )
            },
        history =
            list("historicalEntries") {
                LegacyEntry(
                    it.id("id"),
                    ownerId,
                    it.text("kind"),
                    it.number("amountMinor"),
                    it.optional("note").orEmpty(),
                    it.date("entryDate"),
                )
            },
    )
}

private fun JsonObject.optional(key: String): String? = get(key)?.jsonPrimitive?.content

private fun JsonObject.text(key: String): String = requireNotNull(optional(key)) { "The file is missing $key." }

private fun JsonObject.number(key: String): Long = requireNotNull(get(key)) { "The file is missing $key." }.jsonPrimitive.long

private fun JsonObject.flag(key: String): Boolean = get(key)?.jsonPrimitive?.booleanOrNull ?: false

private fun JsonObject.id(key: String): String = text(key).also { UUID.fromString(it) }

private fun JsonObject.optionalId(key: String): String? = optional(key)?.also { UUID.fromString(it) }

private fun JsonObject.date(key: String): String = text(key).also { LocalDate.parse(it) }

private fun JsonObject.optionalDate(key: String): String? = optional(key)?.also { LocalDate.parse(it) }
