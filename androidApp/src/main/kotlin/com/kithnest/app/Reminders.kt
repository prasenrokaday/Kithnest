package com.kithnest.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kithnest.app.data.AndroidDatabase
import com.kithnest.app.data.Diary
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Once a day, on the phone: birthdays, important dates and "you haven't met X in a while". */
object Reminders {
    private const val WORK = "daily-reminders"
    private const val CHANNEL = "reminders"
    private const val PREFS = "reminders"

    fun isOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)

    fun setOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        val wm = WorkManager.getInstance(context)
        if (!on) { wm.cancelUniqueWork(WORK); return }
        createChannel(context)
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(9, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Birthdays, important dates and keep-in-touch nudges"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notify(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        // What the lock screen shows: no names.
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Kithnest")
            .setContentText("You have a reminder")
            .build()
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /** Remembers when we last nudged about someone, so a nudge comes at most once per period. */
    fun lastNudge(context: Context, personId: Long): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("nudge_$personId", 0L)

    fun markNudged(context: Context, personId: Long) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("nudge_$personId", LocalDate.now().toEpochDay()).apply()
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!Reminders.isOn(ctx)) return Result.success()
        val open = AndroidDatabase.open(ctx, Diary.Real)
        try {
            val repo = open.repo
            repo.upcomingNow().forEach { u ->
                when (u.daysAway) {
                    0 -> Reminders.notify(ctx, (u.personId * 31 + u.label.hashCode()).toInt(), "Today: ${u.personName}'s ${u.label.lowercase()}", "Tap to see what you know about them.")
                    1 -> Reminders.notify(ctx, (u.personId * 31 + u.label.hashCode()).toInt(), "Tomorrow: ${u.personName}'s ${u.label.lowercase()}", "A good time to plan something.")
                }
            }
            val today = LocalDate.now().toEpochDay()
            repo.peopleDueForCheckIn().forEach { c ->
                val last = Reminders.lastNudge(ctx, c.personId)
                if (today - last >= 14) {
                    Reminders.notify(ctx, (100_000 + c.personId).toInt(), "Catch up with ${c.name}?", "It's been ${c.daysSinceMet} days since you last met.")
                    Reminders.markNudged(ctx, c.personId)
                }
            }
        } finally {
            open.close()
        }
        return Result.success()
    }
}
