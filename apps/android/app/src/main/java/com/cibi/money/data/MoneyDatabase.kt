package com.cibi.money.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [Account::class, Category::class, Operation::class, LegacyEntry::class, OutboxCommand::class],
    version = 1,
    exportSchema = false,
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun money(): MoneyDao
}
