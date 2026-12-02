package com.cibi.money.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MoneyDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "money-phase1-test.db"

    @Before
    fun reset() {
        context.deleteDatabase(name)
    }

    @After
    fun cleanup() {
        context.deleteDatabase(name)
    }

    @Test
    fun offlineAccountTransferAndOutboxSurviveReopen() =
        runBlocking {
            val bank = Account("bank", "owner", "Bank", "bank", 10_000, "2026-12-02", pending = true)
            val wallet = Account("wallet", "owner", "Wallet", "wallet", 0, "2026-12-02", pending = true)
            val transfer =
                Operation(
                    "transfer",
                    "owner",
                    "transfer",
                    2_500,
                    "bank",
                    "wallet",
                    null,
                    null,
                    "Top up",
                    "2026-12-02",
                    "2026-12-02T00:00:00Z",
                    pending = true,
                )
            val first = Room.databaseBuilder(context, MoneyDatabase::class.java, name).build()
            first.money().save(bank)
            first.money().save(wallet)
            first.money().save(transfer)
            val budget = Budget("budget", "owner", "food", "2026-12", 5_000, pending = true)
            first.money().save(budget)
            first.money().save(Debt("debt", "owner", "borrowed", "Friend", 3_000, "2026-12-02", null, pending = true))
            first.money().save(Card("card", "owner", "Visa", 2_000, "2026-12-02", 5, 25, pending = true))
            first.money().enqueue(
                OutboxCommand(
                    commandId = "command",
                    ownerId = "owner",
                    entity = "operation",
                    recordId = "transfer",
                    expectedRevision = 0,
                    payload = "{}",
                ),
            )
            first.close()

            val reopened = Room.databaseBuilder(context, MoneyDatabase::class.java, name).build()
            val operations = reopened.money().allOperations("owner")
            assertEquals(7_500, balance(bank, operations))
            assertEquals(2_500, balance(wallet, operations))
            assertEquals(0, totalSpent(operations))
            assertEquals(1, reopened.money().commands("owner").size)
            assertEquals(5_000L, reopened.money().budget("owner", "food", "2026-12")?.limitMinor)
            assertEquals(3_000L, reopened.money().debt("debt", "owner")?.openingMinor)
            assertEquals(2_000L, reopened.money().card("card", "owner")?.openingOwedMinor)
            reopened.close()
        }
}
