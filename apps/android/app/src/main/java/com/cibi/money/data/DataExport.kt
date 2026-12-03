package com.cibi.money.data

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant

/**
 * Everything this phone holds for one account, unsynced changes included, as JSON.
 * Receipt files are not embedded; their names and storage paths are.
 */
suspend fun MoneyRepository.exportJson(ownerId: String): String {
    val recordGroups =
        mapOf(
            "accounts" to accounts(ownerId).first().map { it.id to it.payload() },
            "categories" to categories(ownerId).first().map { it.id to it.payload() },
            "budgets" to budgets(ownerId).first().map { it.id to it.payload() },
            "debts" to phaseTwo.debts(ownerId).first().map { it.id to it.payload() },
            "cards" to phaseTwo.cards(ownerId).first().map { it.id to it.payload() },
            "operations" to
                operations(ownerId).first().map {
                    it.id to JsonObject(it.payload() + ("created_at" to JsonPrimitive(it.createdAt)))
                },
            "recurringTemplates" to phaseFour.templates(ownerId).first().map { it.id to it.payload() },
            "recurringDecisions" to phaseFour.decisions(ownerId).first().map { it.id to it.payload() },
            "savingsGoals" to phaseFour.goals(ownerId).first().map { it.id to it.payload() },
            "savingsEvents" to phaseFour.events(ownerId).first().map { it.id to it.payload() },
        )
    val history = legacyEntries(ownerId).first()
    val files = receipts.receipts(ownerId).first()
    return buildJsonObject {
        put("app", "cmon")
        put("version", 1)
        put("exportedAt", Instant.now().toString())
        recordGroups.forEach { (name, records) -> putRecords(name, records) }
        putJsonArray("historicalEntries") {
            history.forEach { entry ->
                addJsonObject {
                    put("id", entry.id)
                    put("kind", entry.kind)
                    put("amountMinor", entry.amountMinor)
                    put("note", entry.note)
                    put("entryDate", entry.entryDate)
                }
            }
        }
        putJsonArray("receipts") {
            files.forEach { receipt ->
                addJsonObject {
                    put("id", receipt.id)
                    put("operationId", receipt.operationId)
                    put("fileName", receipt.fileName)
                    put("storagePath", receipt.storagePath)
                }
            }
        }
    }.toString()
}

private fun JsonObjectBuilder.putRecords(
    name: String,
    records: List<Pair<String, JsonObject>>,
) {
    putJsonArray(name) {
        records.forEach { (id, payload) ->
            add(JsonObject(payload + ("id" to JsonPrimitive(id))))
        }
    }
}
