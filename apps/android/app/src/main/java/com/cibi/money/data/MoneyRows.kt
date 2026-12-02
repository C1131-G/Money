package com.cibi.money.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order

internal suspend inline fun <reified T> SupabaseClient.moneyRows(
    table: String,
    ownerId: String,
): List<T> {
    val rows = mutableListOf<T>()
    var offset = 0L
    while (true) {
        val page =
            from(table)
                .select {
                    filter { eq("user_id", ownerId) }
                    order("id", Order.ASCENDING)
                    range(offset..(offset + 499))
                }.decodeList<T>()
        rows += page
        if (page.size < 500) return rows
        offset += page.size
    }
}
