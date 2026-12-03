package com.cibi.money.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun savedForGoal(
    goalId: String,
    events: List<SavingsEvent>,
): Long = events.filter { it.goalId == goalId }.sumOf { it.amountMinor }

fun earmarkedInAccount(
    accountId: String,
    events: List<SavingsEvent>,
): Long = events.filter { it.accountId == accountId }.sumOf { it.amountMinor }

fun unearmarked(
    account: Account,
    operations: List<Operation>,
    events: List<SavingsEvent>,
): Long = balance(account, operations) - earmarkedInAccount(account.id, events)

fun goalStatus(
    goal: SavingsGoal,
    events: List<SavingsEvent>,
    today: LocalDate,
): String {
    val saved = savedForGoal(goal.id, events)
    if (saved >= goal.targetMinor) return "Reached"
    val target = goal.targetOn?.let(LocalDate::parse) ?: return "In progress"
    val created = LocalDate.parse(goal.createdOn)
    if (!target.isAfter(today)) return "Behind"
    val totalDays = ChronoUnit.DAYS.between(created, target).coerceAtLeast(1)
    val elapsedDays = ChronoUnit.DAYS.between(created, today).coerceIn(0, totalDays)
    return if (saved.toDouble() / goal.targetMinor >= elapsedDays.toDouble() / totalDays) "On track" else "Behind"
}
