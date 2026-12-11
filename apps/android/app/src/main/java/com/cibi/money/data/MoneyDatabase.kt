package com.cibi.money.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Account::class, Category::class, Budget::class, Debt::class, Card::class,
        Operation::class, LegacyEntry::class, OutboxCommand::class, Receipt::class,
        RecurringTemplate::class, RecurringDecision::class, SavingsGoal::class, SavingsEvent::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun money(): MoneyDao

    abstract fun phaseFour(): PhaseFourDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `budgets` (`id` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `month` TEXT NOT NULL, `limitMinor` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                }
            }

        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `operations` ADD COLUMN `debtId` TEXT")
                    db.execSQL("ALTER TABLE `operations` ADD COLUMN `cardId` TEXT")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `debts` (`id` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `openingMinor` INTEGER NOT NULL, `openedOn` TEXT NOT NULL, `dueOn` TEXT, `deleted` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `cards` (`id` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `name` TEXT NOT NULL, `openingOwedMinor` INTEGER NOT NULL, `openedOn` TEXT NOT NULL, `statementDay` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                }
            }

        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `debts` ADD COLUMN `deletedAt` TEXT")
                    db.execSQL("ALTER TABLE `cards` ADD COLUMN `deletedAt` TEXT")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `receipts` (`id` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `operationId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `storagePath` TEXT NOT NULL, `state` TEXT NOT NULL, `error` TEXT, PRIMARY KEY(`id`))",
                    )
                }
            }

        val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    listOf("accounts", "categories", "budgets", "recurring_templates", "savings_goals").forEach { table ->
                        db.execSQL("ALTER TABLE `$table` ADD COLUMN `deleted` INTEGER NOT NULL DEFAULT 0")
                    }
                }
            }

        val MIGRATION_7_8 =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `debts` ADD COLUMN `defaulted` INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_9_10 =
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `cards` ADD COLUMN `limitMinor` INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_8_9 =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `operations` ADD COLUMN `emiMonths` INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `debts` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''")
                }
            }

        val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `recurring_templates` (
                            `id` TEXT NOT NULL PRIMARY KEY, `ownerId` TEXT NOT NULL, `name` TEXT NOT NULL,
                            `kind` TEXT NOT NULL, `cadence` TEXT NOT NULL, `startOn` TEXT NOT NULL,
                            `endOn` TEXT, `amountMinor` INTEGER NOT NULL, `fromAccountId` TEXT,
                            `toAccountId` TEXT, `categoryId` TEXT, `debtId` TEXT, `cardId` TEXT,
                            `note` TEXT NOT NULL, `archived` INTEGER NOT NULL, `revision` INTEGER NOT NULL,
                            `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `recurring_decisions` (
                            `id` TEXT NOT NULL PRIMARY KEY, `ownerId` TEXT NOT NULL, `templateId` TEXT NOT NULL,
                            `scheduledOn` TEXT NOT NULL, `status` TEXT NOT NULL, `operationId` TEXT,
                            `revision` INTEGER NOT NULL, `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `savings_goals` (
                            `id` TEXT NOT NULL PRIMARY KEY, `ownerId` TEXT NOT NULL, `name` TEXT NOT NULL,
                            `targetMinor` INTEGER NOT NULL, `createdOn` TEXT NOT NULL, `targetOn` TEXT,
                            `archived` INTEGER NOT NULL, `revision` INTEGER NOT NULL,
                            `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `savings_events` (
                            `id` TEXT NOT NULL PRIMARY KEY, `ownerId` TEXT NOT NULL, `goalId` TEXT NOT NULL,
                            `accountId` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL,
                            `entryDate` TEXT NOT NULL, `note` TEXT NOT NULL, `revision` INTEGER NOT NULL,
                            `pending` INTEGER NOT NULL, `conflict` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                }
            }
    }
}
