package de.bauchgefuehl.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import de.bauchgefuehl.app.data.Feedback
import java.util.concurrent.TimeUnit

/**
 * Schaut alle paar Stunden (nur mit Internet, nur wenn schon Feedback geschickt wurde) nach neuen Antworten
 * des Entwicklers und meldet sie als Benachrichtigung. Jede Antwort wird nur einmal gemeldet.
 */
object FeedbackCheck {
    private const val WORK = "feedback-check"
    const val CHANNEL = "feedback"
    private const val ID = 61

    fun schedule(c: Context) {
        if (!Feedback.hasKey(c)) return
        val req = PeriodicWorkRequestBuilder<Worker>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancelNotification(c: Context) = NotificationManagerCompat.from(c).cancel(ID)

    private fun sp(c: Context) = c.getSharedPreferences("feedback", Context.MODE_PRIVATE)

    suspend fun check(c: Context) {
        if (!Feedback.hasKey(c)) return
        val msgs = Feedback.thread(c)
        val notified = sp(c).getLong("notified", 0)
        val fresh = msgs.filter { it.admin && it.ts > notified }.takeIf { Feedback.unread(c, msgs) > 0 } ?: return
        if (fresh.isEmpty()) return
        sp(c).edit().putLong("notified", fresh.maxOf { it.ts }).apply()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Antworten auf Feedback", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Meldet, wenn André auf dein Feedback geantwortet hat" })
        val open = PendingIntent.getActivity(c, 61, Intent(c, MainActivity::class.java).putExtra(Reminders.EXTRA_OPEN, "feedback")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("💬 Neue Antwort auf dein Feedback")
            .setContentText(fresh.last().body.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(fresh.last().body.take(400)))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(ID, n) }
    }

    class Worker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
        override suspend fun doWork(): Result { runCatching { check(applicationContext) }; return Result.success() }
    }
}
