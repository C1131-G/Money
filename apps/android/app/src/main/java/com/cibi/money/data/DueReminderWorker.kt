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
        val days = preferences.getInt("days:$ownerId", 3)
        if (days < 0 ||
            (
                Build.VERSION.SDK_INT >= 33 &&
                    applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            )
        ) {
            return Result.success()
        }
        val dao = (applicationContext as MoneyApplication).money.databaseDao()
        val reminders = dueReminders(LocalDate.now(), days, dao.allDebts(ownerId), dao.allCards(ownerId), dao.allOperations(ownerId))
        val notifications = applicationContext.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Money due dates", NotificationManager.IMPORTANCE_DEFAULT))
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
