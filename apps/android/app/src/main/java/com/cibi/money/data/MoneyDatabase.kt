package com.cibi.money.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Account::class, Category::class, Budget::class, Debt::class, Card::class,
        Operation::class, LegacyEntry::class, OutboxCommand::class, Receipt::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun money(): MoneyDao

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
    }
}
