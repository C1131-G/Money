package com.cibi.money

import android.app.Application
import androidx.room.Room
import com.cibi.money.data.MoneyDatabase
import com.cibi.money.data.MoneyRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

class MoneyApplication : Application() {
    val supabase: SupabaseClient? by lazy {
        if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_KEY.isBlank()) {
            null
        } else {
            createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY) {
                install(Auth)
                install(Postgrest)
            }
        }
    }

    private val database by lazy {
        Room
            .databaseBuilder(this, MoneyDatabase::class.java, "cmon-money.db")
            .addMigrations(MoneyDatabase.MIGRATION_1_2)
            .addMigrations(MoneyDatabase.MIGRATION_2_3)
            .build()
    }

    val money: MoneyRepository by lazy {
        MoneyRepository(this, database, requireNotNull(supabase))
    }
}
