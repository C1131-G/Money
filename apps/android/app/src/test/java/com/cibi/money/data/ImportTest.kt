package com.cibi.money.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportTest {
    private fun id(number: Int) = "00000000-0000-0000-0000-%012d".format(number)

    private val bank = Account(id(1), "owner", "Bank", "bank", 0, "2026-01-01", archivedAt = "2026-03-01T00:00:00Z")
    private val food = Category(id(2), "owner", "Food", "expense")
    private val pay = Category(id(3), "owner", "Salary", "income")
    private val goal = SavingsGoal(id(4), "owner", "Trip", 50_000, "2026-01-01", null, archived = true)
    private val income = operation(5, "income", 10_000, "2026-01-05", to = bank.id, category = pay.id)
    private val spent = operation(6, "expense", 2_000, "2026-01-07", from = bank.id, category = food.id)
    private val setAside = SavingsEvent(id(7), "owner", goal.id, bank.id, 5_000, "2026-01-06", "")
    private val file =
        MoneyRecords(
            accounts = listOf(bank),
            categories = listOf(food, pay),
            budgets = listOf(Budget(id(8), "owner", food.id, "2026-01", 9_000)),
            operations = listOf(spent, income),
            goals = listOf(goal),
            events = listOf(setAside),
        )

    private fun operation(
        number: Int,
        kind: String,
        amount: Long,
        date: String,
        from: String? = null,
        to: String? = null,
        category: String? = null,
    ) = Operation(
        id = id(number),
        ownerId = "owner",
        kind = kind,
        amountMinor = amount,
        fromAccountId = from,
        toAccountId = to,
        categoryId = category,
        paymentMethod = "upi",
        note = "",
        entryDate = date,
        createdAt = "${date}T10:00:00Z",
    )

    @Test fun createsParentsFirstAndArchivesLast() {
        val order = planImport(file, MoneyRecords(), "owner").map { "${it.entity}:${it.recordId.takeLast(1)}:${it.expectedRevision}" }
        assertEquals(
            listOf(
                "account:1:0",
                "category:2:0",
                "category:3:0",
                "savings_goal:4:0",
                "budget:8:0",
                "operation:5:0",
                "savings_event:7:0",
                "operation:6:0",
                "savings_goal:4:1",
                "account:1:1",
            ),
            order,
        )
    }

    @Test fun skipsWhatIsHereAndReusesDefaultCategories() {
        val mine = Category(id(20), "owner", "food", "expense")
        val steps = planImport(file, MoneyRecords(categories = listOf(mine), operations = listOf(income)), "owner")
        assertTrue(steps.none { it.recordId == food.id || it.recordId == income.id })
        assertEquals(mine.id, (steps.first { it.entity == "budget" }.record as Budget).categoryId)
        assertEquals(mine.id, (steps.first { it.recordId == spent.id }.record as Operation).categoryId)
        assertTrue(planImport(file, file, "owner").isEmpty())
    }

    @Test fun readsAnExportAndRefusesOtherFiles() {
        fun records(vararg payloads: JsonObject) = JsonArray(payloads.toList())
        val text =
            buildJsonObject {
                put("app", "cmon")
                put("version", 1)
                put("accounts", records(bank.payload()))
                put("categories", records(food.payload(), pay.payload()))
                put("budgets", records(file.budgets.single().payload()))
                put("savingsGoals", records(goal.payload()))
                put("savingsEvents", records(setAside.payload()))
                put(
                    "operations",
                    records(JsonObject(spent.payload() + ("created_at" to JsonPrimitive(spent.createdAt))), income.payload()),
                )
            }.toString()
        val read = parseExport(text, "owner")
        assertEquals(file.accounts, read.accounts)
        assertEquals(file.categories, read.categories)
        assertEquals(file.budgets, read.budgets)
        assertEquals(file.goals, read.goals)
        assertEquals(file.events, read.events)
        assertEquals(spent, read.operations.first())
        assertThrows(IllegalArgumentException::class.java) { parseExport("""{"app":"crou","version":1}""", "owner") }
        assertThrows(IllegalArgumentException::class.java) { parseExport("not json", "owner") }
    }

    @Test fun importsDeletedRecordsAsDeletes() {
        val gone = Account(id(30), "owner", "Old bank", "bank", 0, "2026-01-01", "2026-02-01T00:00:00Z", deleted = true)
        val steps = planImport(MoneyRecords(accounts = listOf(gone)), MoneyRecords(), "owner")
        assertEquals(listOf("account:0", "delete_account:1"), steps.map { "${it.entity}:${it.expectedRevision}" })
        assertEquals(gone, parseExport(export(gone), "owner").accounts.single())
        val move = operation(31, "transfer", 100, "2026-01-02", from = gone.id, to = bank.id)
        assertEquals(listOf(move), accountEntries(gone.id, listOf(move, spent, move.copy(deleted = true))))
    }

    private fun export(account: Account) =
        buildJsonObject {
            put("app", "cmon")
            put("version", 1)
            put("accounts", JsonArray(listOf(account.payload())))
        }.toString()
}
