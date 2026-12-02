package com.cibi.money.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Account::class, Category::class, Budget::class, Operation::class, LegacyEntry::class, OutboxCommand::class],
    version = 2,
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
    }
}
