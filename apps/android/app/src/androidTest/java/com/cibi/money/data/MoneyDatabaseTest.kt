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

    @Test
    fun debtAndCardMovementsRemainSeparateFromCashAndSurviveReopen() =
        runBlocking {
            val first = Room.databaseBuilder(context, MoneyDatabase::class.java, name).build()
            val bank = Account("bank", "owner", "Bank", "bank", 10_000, "2026-12-02")
            val debt = Debt("debt", "owner", "borrowed", "Friend", 5_000, "2026-12-02", null)
            val card = Card("card", "owner", "Visa", 2_000, "2026-12-02", 5, 25)
            first.money().save(bank)
            first.money().save(debt)
            first.money().save(card)
            first.money().save(Category("food", "owner", "Food", "expense"))
            val entries =
                listOf(
                    Operation(
                        "purchase",
                        "owner",
                        "card_purchase",
                        1_000,
                        null,
                        null,
                        "food",
                        null,
                        "Lunch",
                        "2026-12-02",
                        "2026-12-02T00:00:00Z",
                        cardId = card.id,
                    ),
                    Operation(
                        "card-payment",
                        "owner",
                        "card_payment",
                        500,
                        bank.id,
                        null,
                        null,
                        null,
                        "Payment",
                        "2026-12-02",
                        "2026-12-02T00:00:01Z",
                        cardId = card.id,
                    ),
                    Operation(
                        "debt-payment",
                        "owner",
                        "debt_payment",
                        1_000,
                        bank.id,
                        null,
                        null,
                        null,
                        "Repay",
                        "2026-12-02",
                        "2026-12-02T00:00:02Z",
                        debtId = debt.id,
                    ),
                )
            entries.forEach {
                validateOperation(it, first.money())
                first.money().save(it)
            }
            first.close()

            val reopened = Room.databaseBuilder(context, MoneyDatabase::class.java, name).build()
            val stored = reopened.money().allOperations("owner")
            assertEquals(8_500L, balance(bank, stored))
            assertEquals(2_500L, cardOwed(card, stored))
            assertEquals(4_000L, outstanding(debt, stored))
            assertEquals(1_000L, totalSpent(stored))
            reopened.close()
        }
}
