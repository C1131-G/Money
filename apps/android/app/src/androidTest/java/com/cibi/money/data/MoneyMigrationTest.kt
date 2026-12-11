package com.cibi.money.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MoneyMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "money-phase2-upgrade-test.db"

    @Before fun reset() {
        context.deleteDatabase(name)
    }

    @After fun cleanup() {
        context.deleteDatabase(name)
    }

    @Test
    fun phaseOneDataSurvivesRoomUpgrade() =
        runBlocking {
            val old = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
            listOf(
                "CREATE TABLE accounts (id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, name TEXT NOT NULL, kind TEXT NOT NULL, openingBalanceMinor INTEGER NOT NULL, openedOn TEXT NOT NULL, archivedAt TEXT, revision INTEGER NOT NULL, pending INTEGER NOT NULL, conflict INTEGER NOT NULL)",
                "CREATE TABLE categories (id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, name TEXT NOT NULL, kind TEXT NOT NULL, archivedAt TEXT, revision INTEGER NOT NULL, pending INTEGER NOT NULL, conflict INTEGER NOT NULL)",
                "CREATE TABLE budgets (id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, categoryId TEXT NOT NULL, month TEXT NOT NULL, limitMinor INTEGER NOT NULL, revision INTEGER NOT NULL, pending INTEGER NOT NULL, conflict INTEGER NOT NULL)",
                "CREATE TABLE operations (id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, kind TEXT NOT NULL, amountMinor INTEGER NOT NULL, fromAccountId TEXT, toAccountId TEXT, categoryId TEXT, paymentMethod TEXT, note TEXT NOT NULL, entryDate TEXT NOT NULL, createdAt TEXT NOT NULL, deleted INTEGER NOT NULL, revision INTEGER NOT NULL, pending INTEGER NOT NULL, conflict INTEGER NOT NULL)",
                "CREATE TABLE legacy_entries (id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, kind TEXT NOT NULL, amountMinor INTEGER NOT NULL, note TEXT NOT NULL, entryDate TEXT NOT NULL)",
                "CREATE TABLE outbox (sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, commandId TEXT NOT NULL, ownerId TEXT NOT NULL, entity TEXT NOT NULL, recordId TEXT NOT NULL, expectedRevision INTEGER NOT NULL, payload TEXT NOT NULL, conflict INTEGER NOT NULL)",
            ).forEach(old::execSQL)
            old.execSQL("INSERT INTO accounts VALUES ('bank','owner','Bank','bank',10000,'2026-12-02',NULL,1,0,0)")
            old.execSQL("INSERT INTO budgets VALUES ('food-budget','owner','food','2026-12',5000,1,0,0)")
            old.execSQL(
                "INSERT INTO operations VALUES ('expense','owner','expense',1000,'bank',NULL,'food',NULL,'Lunch','2026-12-02','2026-12-02T00:00:00Z',0,1,0,0)",
            )
            old.version = 2
            old.close()

            val upgraded =
                Room
                    .databaseBuilder(context, MoneyDatabase::class.java, name)
                    .addMigrations(
                        MoneyDatabase.MIGRATION_2_3,
                        MoneyDatabase.MIGRATION_3_4,
                        MoneyDatabase.MIGRATION_4_5,
                        MoneyDatabase.MIGRATION_5_6,
                        MoneyDatabase.MIGRATION_6_7,
                        MoneyDatabase.MIGRATION_7_8,
                        MoneyDatabase.MIGRATION_8_9,
                        MoneyDatabase.MIGRATION_9_10,
                    ).build()
            val account =
                upgraded
                    .money()
                    .accounts("owner")
                    .first()
                    .single()
            assertEquals(9_000L, balance(account, upgraded.money().allOperations("owner")))
            assertEquals(5_000L, upgraded.money().budget("owner", "food", "2026-12")?.limitMinor)
            assertEquals(null, upgraded.money().operation("expense", "owner")?.debtId)
            upgraded.money().save(Debt("debt", "owner", "loan", "Lender", 2_000, "2026-12-02", null))
            assertEquals(2_000L, upgraded.money().debt("debt", "owner")?.openingMinor)
            upgraded.money().save(Receipt("receipt", "owner", "expense", "invoice.pdf", "application/pdf", 12, "owner/expense/receipt.pdf"))
            assertEquals(1, upgraded.money().receiptsForOperation("owner", "expense").size)
            upgraded.phaseFour().save(SavingsGoal("goal", "owner", "Emergency", 20_000, "2026-12-02", null))
            upgraded.phaseFour().save(SavingsEvent("earmark", "owner", "goal", "bank", 2_000, "2026-12-02", ""))
            assertEquals(7_000L, unearmarked(account, upgraded.money().allOperations("owner"), upgraded.phaseFour().allEvents("owner")))
            upgraded.close()
        }
}
