package com.cibi.money.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode

@Serializable
data class MoneyEntry(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val currency: String,
    val kind: String,
    val note: String,
    @SerialName("entry_date") val entryDate: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class NewMoneyEntry(
    @SerialName("user_id") val userId: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val currency: String = "INR",
    val kind: String,
    val note: String,
    @SerialName("entry_date") val entryDate: String,
)

fun parseAmountMinor(text: String): Long? =
    runCatching {
        val amount = BigDecimal(text.trim()).setScale(2, RoundingMode.UNNECESSARY)
        if (amount.signum() <= 0) null else amount.movePointRight(2).longValueExact()
    }.getOrNull()

fun parseSignedAmountMinor(text: String): Long? =
    runCatching { BigDecimal(text.trim()).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact() }.getOrNull()

fun formatAmountMinor(amountMinor: Long): String =
    if (amountMinor < 0) {
        "−₹" + BigDecimal.valueOf(amountMinor, 2).abs().toPlainString()
    } else {
        "₹" + BigDecimal.valueOf(amountMinor, 2).toPlainString()
    }
