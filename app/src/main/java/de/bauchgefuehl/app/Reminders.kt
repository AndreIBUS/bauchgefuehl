package de.bauchgefuehl.app

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.bauchgefuehl.app.data.Mood
import de.bauchgefuehl.app.data.Prefs
import de.bauchgefuehl.app.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/** Erinnerungen als Pop-up-Benachrichtigung (hohe Priorität) mit Schnellantworten. */
object Reminders {
    const val CHANNEL = "befinden"
    const val ACTION_FIRE = "de.bauchgefuehl.REMINDER"
    const val ACTION_QUICK = "de.bauchgefuehl.QUICK"
    const val EXTRA_OPEN = "open"
    private const val NOTIF_ID = 42

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Befinden-Erinnerung", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Fragt mehrmals täglich nach deinem Befinden"
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun pi(c: Context, code: Int, i: Intent) =
        PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Plant alle Erinnerungen neu (ungenau, akkuschonend; Android bündelt sie um wenige Minuten). */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        for (i in 0 until 6) am.cancel(pi(c, 100 + i, Intent(c, ReminderReceiver::class.java).setAction(ACTION_FIRE)))
        if (!Prefs.remindersOn(c)) return
        Prefs.timesFrom(c).take(6).forEachIndexed { i, (h, m) ->
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY,
                pi(c, 100 + i, Intent(c, ReminderReceiver::class.java).setAction(ACTION_FIRE)))
        }
    }

    fun show(c: Context) {
        createChannel(c)
        val open = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).putExtra(EXTRA_OPEN, "mood")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun quick(code: Int, label: String, stress: Int) = NotificationCompat.Action(0, label,
            pi(c, code, Intent(c, ReminderReceiver::class.java).setAction(ACTION_QUICK).putExtra("stress", stress)))
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setLocalOnly(!de.bauchgefuehl.app.data.Prefs.watchNotify(c))
            .setContentTitle("Wie geht es dir gerade?")
            .setContentText("Tippe für Details oder antworte direkt.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(quick(201, "Entspannt", 2)).addAction(quick(202, "Mittel", 5)).addAction(quick(203, "Gestresst", 8))
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }

    fun dismiss(c: Context) = NotificationManagerCompat.from(c).cancel(NOTIF_ID)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.ACTION_FIRE -> Reminders.show(c)
            Reminders.ACTION_QUICK -> {
                val stress = i.getIntExtra("stress", 5)
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try { Repo(c).save(Mood(ts = System.currentTimeMillis(), stress = stress, mood = 11 - stress, sleepQ = null, note = "Schnellantwort")) }
                    finally { Reminders.dismiss(c); pending.finish() }
                }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) { Reminders.schedule(c); Nudges.schedule(c); MedReminder.schedule(c); CalmNotify.restore(c) }
    }
}
