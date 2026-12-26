package de.bauchgefuehl.app

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.bauchgefuehl.app.data.Meal
import de.bauchgefuehl.app.data.Repo
import de.bauchgefuehl.app.data.Water
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * „Bitte trinken“ und „Bitte Mahlzeit eintragen“: Android weckt die App etwa jede halbe Stunde,
 * dann wird geprüft, ob seit der eingestellten Zeit nichts getrunken bzw. gegessen wurde.
 */
object Nudges {
    const val CHANNEL = "trinken"
    const val ACTION_CHECK = "de.bauchgefuehl.NUDGE_CHECK"
    const val ACTION_GLASS = "de.bauchgefuehl.NUDGE_GLASS"
    private const val ID_DRINK = 43
    private const val ID_MEAL = 44
    private const val H = 3_600_000L

    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Trinken und Mahlzeiten", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Erinnert ans Trinken und ans Eintragen von Mahlzeiten"
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun pi(c: Context, code: Int, action: String) = PendingIntent.getBroadcast(c, code, Intent(c, NudgeReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, 300, ACTION_CHECK)
        am.cancel(p)
        if (!sp(c).getBoolean("drink_on", false) && !sp(c).getBoolean("meal_on", false)) return
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + AlarmManager.INTERVAL_HALF_HOUR, AlarmManager.INTERVAL_HALF_HOUR, p)
    }

    /** Merkt sich, dass gerade getrunken wurde (Wasser-Tracker). */
    fun drank(c: Context, at: Long = System.currentTimeMillis()) { sp(c).edit().putLong("last_drink", at).apply(); NotificationManagerCompat.from(c).cancel(ID_DRINK) }

    data class Due(val drink: Boolean, val meal: Boolean)

    /**
     * Entscheidet, ob erinnert wird. Gezählt wird ab dem letzten Getränk bzw. der letzten Mahlzeit, frühestens ab Beginn
     * des Zeitfensters heute; nach einer Erinnerung kommt die nächste erst wieder nach der gleichen Zeit.
     */
    fun due(now: Long, hour: Int, dayStart: Long, from: Int, to: Int,
            drinkOn: Boolean, every: Int, lastDrink: Long, drinkNotified: Long,
            mealOn: Boolean, after: Int, lastMeal: Long, mealNotified: Long): Due {
        if (hour < from || hour >= to) return Due(false, false)
        val windowStart = dayStart + from * H
        val d = drinkOn && now - maxOf(lastDrink, windowStart, drinkNotified) >= every * H
        val m = mealOn && now - maxOf(lastMeal, windowStart, mealNotified) >= after * H
        return Due(d, m)
    }

    suspend fun check(c: Context) {
        val s = sp(c)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val entries = Repo(c).entriesOnce()
        val meals = entries.filterIsInstance<Meal>()
        val lastDrink = maxOf(s.getLong("last_drink", 0L), meals.filter { it.meal == "Getränk" && !it.id.startsWith("water-") }.maxOfOrNull { it.ts } ?: 0L)
        val lastMeal = meals.filter { it.meal != "Getränk" }.maxOfOrNull { it.ts } ?: 0L
        val due = due(now, java.time.LocalTime.now().hour, today.atStartOfDay(zone).toInstant().toEpochMilli(), s.getInt("active_from", 8), s.getInt("active_to", 21),
            s.getBoolean("drink_on", false), s.getInt("drink_every", 2), lastDrink, s.getLong("drink_notified", 0L),
            s.getBoolean("meal_on", false), s.getInt("meal_after", 5), lastMeal, s.getLong("meal_notified", 0L))
        if (due.drink) { s.edit().putLong("drink_notified", now).apply(); show(c, drink = true) }
        if (due.meal) { s.edit().putLong("meal_notified", now).apply(); show(c, drink = false) }
    }

    fun show(c: Context, drink: Boolean) {
        createChannel(c)
        val open = PendingIntent.getActivity(c, if (drink) 3 else 4, Intent(c, MainActivity::class.java).putExtra(Reminders.EXTRA_OPEN, if (drink) "water" else "meal")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val glass = sp(c).getInt("water_glass", 250)
        val b = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setLocalOnly(!de.bauchgefuehl.app.data.Prefs.watchNotify(c))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
        if (drink) b.setContentTitle("Bitte trinken 💧").setContentText("Zeit für ein Glas Wasser.")
            .addAction(NotificationCompat.Action(0, "+1 Glas ($glass ml)", pi(c, 301, ACTION_GLASS)))
        else b.setContentTitle("Bitte Mahlzeit eintragen").setContentText("Schon eine Weile keine Mahlzeit im Tagebuch. Hast du etwas gegessen?")
        runCatching { NotificationManagerCompat.from(c).notify(if (drink) ID_DRINK else ID_MEAL, b.build()) }
    }

    suspend fun addGlass(c: Context) {
        val repo = Repo(c)
        Water.add(repo, repo.entriesOnce(), LocalDate.now(), sp(c).getInt("water_glass", 250).toDouble())
        drank(c)
    }
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (i.action) {
                    Nudges.ACTION_CHECK -> Nudges.check(c)
                    Nudges.ACTION_GLASS -> Nudges.addGlass(c)
                }
            } finally { pending.finish() }
        }
    }
}
