package de.bauchgefuehl.app

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.bauchgefuehl.app.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Erinnerung an regelmäßige Medikamente: zu jeder Einnahmezeit (morgens, mittags, abends, zur Nacht) eine
 * Benachrichtigung mit „Eingenommen“ (trägt alle offenen Medikamente dieser Zeit ein) und „Später“ (in 30 Minuten).
 * Kommt nicht, wenn alles schon eingetragen ist.
 */
object MedReminder {
    const val CHANNEL = "medikamente"
    const val ACTION_FIRE = "de.bauchgefuehl.MED_FIRE"
    const val ACTION_TAKEN = "de.bauchgefuehl.MED_TAKEN"
    const val ACTION_LATER = "de.bauchgefuehl.MED_LATER"
    private const val ID = 50

    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun pi(c: Context, code: Int, action: String, slot: Int) = PendingIntent.getBroadcast(c, code,
        Intent(c, MedReceiver::class.java).setAction(action).putExtra("slot", slot), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Medikamente", NotificationManager.IMPORTANCE_HIGH).apply { description = "Erinnert an regelmäßige Medikamente" }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** Nächste Erinnerung je Einnahmezeit planen (Fenster 10 Minuten, akkuschonend). */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val times = Prefs.medTimesFrom(sp(c))
        for (slot in 0 until 4) {
            val p = pi(c, 400 + slot, ACTION_FIRE, slot)
            am.cancel(p)
            if (!sp(c).getBoolean("med_on", false)) continue
            var at = MedRoutine.startMs(LocalDate.now(), times[slot])
            if (at <= System.currentTimeMillis()) at = MedRoutine.startMs(LocalDate.now().plusDays(1), times[slot])
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, p)
        }
    }

    private suspend fun openDoses(c: Context, slot: Int, day: LocalDate = LocalDate.now()): List<MedRoutine.Dose> {
        val repo = Repo(c)
        val doses = MedRoutine.doses(repo.profileOnce(), MedRoutine.overridesFromJson(sp(c).getString("med_slots", null)), slot)
        val w = MedRoutine.window(day, Prefs.medTimesFrom(sp(c)), slot)
        return MedRoutine.open(doses, repo.entriesOnce().filterIsInstance<Med>(), w)
    }

    suspend fun fire(c: Context, slot: Int) {
        val open = openDoses(c, slot)
        if (open.isNotEmpty()) show(c, slot, open)
    }

    fun show(c: Context, slot: Int, doses: List<MedRoutine.Dose>) {
        createChannel(c)
        val openApp = PendingIntent.getActivity(c, 5, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = doses.joinToString(", ") { it.label }
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setLocalOnly(!de.bauchgefuehl.app.data.Prefs.watchNotify(c))
            .setContentTitle("Medikamente ${MedRoutine.SLOTS[slot].lowercase()} 💊")
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp).setAutoCancel(true)
            .addAction(NotificationCompat.Action(0, "Eingenommen", pi(c, 410 + slot, ACTION_TAKEN, slot)))
            .addAction(NotificationCompat.Action(0, "Später (30 Min.)", pi(c, 420 + slot, ACTION_LATER, slot)))
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(ID + slot, n) }
    }

    /** Alle offenen Medikamente dieser Einnahmezeit als eingenommen eintragen. */
    suspend fun taken(c: Context, slot: Int) {
        val open = openDoses(c, slot)
        val repo = Repo(c)
        MedRoutine.toMeds(open, System.currentTimeMillis(), slot).forEach { repo.save(it) }
        dismiss(c, slot)
    }

    fun later(c: Context, slot: Int) {
        dismiss(c, slot)
        c.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 30 * 60_000L, 5 * 60_000L,
            PendingIntent.getBroadcast(c, 430 + slot, Intent(c, MedReceiver::class.java).setAction(ACTION_FIRE).putExtra("slot", slot).putExtra("snooze", true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }

    fun dismiss(c: Context, slot: Int) = NotificationManagerCompat.from(c).cancel(ID + slot)
}

class MedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val slot = i.getIntExtra("slot", 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (i.action) {
                    MedReminder.ACTION_FIRE -> { MedReminder.fire(c, slot); if (!i.getBooleanExtra("snooze", false)) MedReminder.schedule(c) }
                    MedReminder.ACTION_TAKEN -> MedReminder.taken(c, slot)
                    MedReminder.ACTION_LATER -> MedReminder.later(c, slot)
                }
            } finally { pending.finish() }
        }
    }
}
