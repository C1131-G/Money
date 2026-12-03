package com.cibi.money.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cibi.money.MainActivity
import com.cibi.money.MoneyApplication
import com.cibi.money.R
import java.time.LocalDate

class DueReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val preferences = applicationContext.getSharedPreferences("cmon-reminders", Context.MODE_PRIVATE)
        val ownerId =
            applicationContext.getSharedPreferences("cmon-lock", Context.MODE_PRIVATE).getString("owner-id", null)
                ?: return Result.success()
        val notifications = applicationContext.getSystemService(NotificationManager::class.java)
        val days = preferences.getInt("days:$ownerId", 3)
        if (days < 0 ||
            (
                Build.VERSION.SDK_INT >= 33 &&
                    applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            )
        ) {
            preferences.all.keys
                .filter { it.startsWith("sent:$ownerId:") }
                .forEach { notifications.cancel(it, 0) }
            return Result.success()
        }
        val dao = (applicationContext as MoneyApplication).money.databaseDao()
        val phaseFour = (applicationContext as MoneyApplication).money.phaseFour
        val reminders =
            dueReminders(LocalDate.now(), days, dao.allDebts(ownerId), dao.allCards(ownerId), dao.allOperations(ownerId)) +
                recurringReminders(LocalDate.now(), days, phaseFour.allTemplates(ownerId), phaseFour.allDecisions(ownerId))
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Money due dates", NotificationManager.IMPORTANCE_DEFAULT))
        val currentTags = reminders.map { "sent:$ownerId:${it.key}" }.toSet()
        preferences.all.keys
            .filter { it.startsWith("sent:$ownerId:") && it !in currentTags }
            .forEach { notifications.cancel(it, 0) }
        reminders.forEach { reminder ->
            val sentKey = "sent:$ownerId:${reminder.key}"
            if (preferences.getBoolean(sentKey, false)) return@forEach
            val launch =
                PendingIntent.getActivity(
                    applicationContext,
                    0,
                    Intent(applicationContext, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            val notification =
                Notification
                    .Builder(applicationContext, CHANNEL)
                    .setSmallIcon(R.drawable.ic_money_monochrome)
                    .setContentTitle(reminder.title)
                    .setContentText(reminder.detail)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(launch)
                    .setAutoCancel(true)
                    .build()
            notifications.notify(sentKey, 0, notification)
            preferences.edit().putBoolean(sentKey, true).apply()
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "cmon-due-dates"
    }
}
