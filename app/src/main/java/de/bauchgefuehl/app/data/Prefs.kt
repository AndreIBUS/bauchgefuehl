package de.bauchgefuehl.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Schalter, die überall in der Oberfläche gelesen werden (ohne Prefs durchzureichen). */
object Flags {
    /** FODMAP-Ampel anzeigen (Standard: an). */
    val fodmap = mutableStateOf(true)
    /** Wasserlassen erfassen (Standard: aus). */
    val urine = mutableStateOf(false)
}

/** Einfache Einstellungen; als Compose-State, damit die Oberfläche sofort reagiert. */
class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(sp.getString("theme", "system") ?: "system"); private set
    /** Schriftgröße in der App: system (wie Handy), limit (höchstens etwas größer), normal, small. */
    var textSize by mutableStateOf(sp.getString("text_size", "system") ?: "system"); private set
    fun changeTextSize(v: String) { textSize = v; sp.edit().putString("text_size", v).apply() }
    /** Schriftfaktor für die App aus der Systemeinstellung und der Wahl in den Einstellungen. */
    fun fontScale(system: Float): Float = when (textSize) { "limit" -> minOf(system, 1.1f); "normal" -> 1f; "small" -> 0.9f; else -> system }
    /** App im Hochformat festhalten (Standard: an). */
    var portrait by mutableStateOf(sp.getBoolean("portrait", true)); private set
    var remindersOn by mutableStateOf(sp.getBoolean("rem_on", false)); private set
    var reminderTimes by mutableStateOf(parseTimes(sp.getString("rem_times", null) ?: "09:00,13:00,18:00,21:30")); private set
    var lastHealthSync by mutableStateOf(sp.getLong("hc_sync", 0L)); private set
    /** Trinkziel und Glasgröße in ml. */
    var waterGoal by mutableStateOf(sp.getInt("water_goal", 2000)); private set
    var glassMl by mutableStateOf(sp.getInt("water_glass", 250)); private set
    /** Eigenes Kalorienziel ohne Bewegung; 0 = aus Profil berechnen. */
    /** App-Sperre und Zeit im Hintergrund (Sekunden), nach der wieder gesperrt wird. */
    var lockOn by mutableStateOf(sp.getBoolean("lock_on", false)); private set
    var lockTimeout by mutableStateOf(sp.getInt("lock_timeout", 60)); private set
    fun changeLock(on: Boolean = lockOn, timeout: Int = lockTimeout) { lockOn = on; lockTimeout = timeout; sp.edit().putBoolean("lock_on", on).putInt("lock_timeout", timeout).apply() }
    /** Vorschlag „Frühstück/Mittagessen/Abendessen wie immer?“ im Tagebuch (Standard: an). */
    var usualOn by mutableStateOf(sp.getBoolean("usual_on", true)); private set
    fun changeUsual(on: Boolean) { usualOn = on; sp.edit().putBoolean("usual_on", on).apply() }
    /** Tagesring und Hinweis „Tage in Folge“ im Tagebuch (Standard: an). */
    var streakOn by mutableStateOf(sp.getBoolean("streak_on", true)); private set
    fun changeStreak(on: Boolean) { streakOn = on; sp.edit().putBoolean("streak_on", on).apply() }
    /** Stoppuhr „Ruhe im Bauch“ auch auf der Smartwatch: Benachrichtigung dann wegwischbar, weil Wear OS dauerhafte nicht übernimmt. */
    var watchCalm by mutableStateOf(sp.getBoolean("watch_calm", false)); private set
    /** Erinnerungen auch auf der Smartwatch (Standard: an). Aus: nur auf dem Handy. */
    var watchNotifyOn by mutableStateOf(sp.getBoolean("watch_notify", true)); private set
    fun changeWatchNotify(on: Boolean) { watchNotifyOn = on; sp.edit().putBoolean("watch_notify", on).apply() }
    fun changeWatchCalm(c: android.content.Context, on: Boolean) { watchCalm = on; sp.edit().putBoolean("watch_calm", on).commit(); runCatching { de.bauchgefuehl.app.CalmNotify.update(c) } }
    var kcalGoal by mutableStateOf(sp.getInt("kcal_goal", 0)); private set
    fun changeKcalGoal(v: Int) { kcalGoal = v; sp.edit().putInt("kcal_goal", v).apply() }

    /** Arztbericht: Zeitraum in Tagen (0 = alles) und Name auf dem Bericht (bleibt auf dem Gerät). */
    var reportDays by mutableStateOf(sp.getInt("report_days", 90)); private set
    var reportName by mutableStateOf(sp.getString("report_name", "") ?: ""); private set
    fun changeReport(days: Int = reportDays, name: String = reportName) { reportDays = days; reportName = name; sp.edit().putInt("report_days", days).putString("report_name", name).apply() }

    init { Flags.fodmap.value = sp.getBoolean("fodmap_on", true) }
    fun changeFodmap(on: Boolean) { Flags.fodmap.value = on; sp.edit().putBoolean("fodmap_on", on).apply() }
    init { Flags.urine.value = sp.getBoolean("urine_on", false) }
    fun changeUrine(on: Boolean) { Flags.urine.value = on; sp.edit().putBoolean("urine_on", on).apply() }

    /** Bevorzugte Läden für die Online-Suche (Schlüssel aus [Shops]). */
    var shops by mutableStateOf(sp.getStringSet("shops", emptySet())!!.toSet()); private set
    fun changeShops(v: Set<String>) { shops = v; sp.edit().putStringSet("shops", v).apply() }

    /** Trinkerinnerung alle [drinkEvery] Stunden, Mahlzeit-Erinnerung nach [mealAfter] Stunden ohne Eintrag; nur zwischen [activeFrom] und [activeTo] Uhr. */
    var drinkOn by mutableStateOf(sp.getBoolean("drink_on", false)); private set
    var drinkEvery by mutableStateOf(sp.getInt("drink_every", 2)); private set
    var mealOn by mutableStateOf(sp.getBoolean("meal_on", false)); private set
    var mealAfter by mutableStateOf(sp.getInt("meal_after", 5)); private set
    var activeFrom by mutableStateOf(sp.getInt("active_from", 8)); private set
    var activeTo by mutableStateOf(sp.getInt("active_to", 21)); private set
    fun changeNudges(drink: Boolean = drinkOn, every: Int = drinkEvery, meal: Boolean = mealOn, after: Int = mealAfter, from: Int = activeFrom, to: Int = activeTo) {
        drinkOn = drink; drinkEvery = every; mealOn = meal; mealAfter = after; activeFrom = from; activeTo = to
        sp.edit().putBoolean("drink_on", drink).putInt("drink_every", every).putBoolean("meal_on", meal).putInt("meal_after", after)
            .putInt("active_from", from).putInt("active_to", to).apply()
    }

    /** Erinnerung an regelmäßige Medikamente: an/aus, Uhrzeit je Einnahmezeit, eigene Zuordnung Medikament → Zeiten. */
    var medOn by mutableStateOf(sp.getBoolean("med_on", false)); private set
    var medTimes by mutableStateOf(medTimesFrom(sp)); private set
    var medSlots by mutableStateOf(MedRoutine.overridesFromJson(sp.getString("med_slots", null))); private set
    fun changeMed(on: Boolean = medOn, times: List<Pair<Int, Int>> = medTimes, slots: Map<String, Set<Int>> = medSlots) {
        medOn = on; medTimes = times; medSlots = slots
        sp.edit().putBoolean("med_on", on).putString("med_times", times.joinToString(",") { "%02d:%02d".format(it.first, it.second) })
            .putString("med_slots", MedRoutine.overridesToJson(slots)).apply()
    }

    fun changePortrait(on: Boolean) { portrait = on; sp.edit().putBoolean("portrait", on).apply() }
    fun changeTheme(v: String) { theme = v; sp.edit().putString("theme", v).apply() }
    fun changeReminders(on: Boolean) { remindersOn = on; sp.edit().putBoolean("rem_on", on).apply() }
    fun changeTimes(t: List<Pair<Int, Int>>) { reminderTimes = t; sp.edit().putString("rem_times", t.joinToString(",") { "%02d:%02d".format(it.first, it.second) }).apply() }
    fun changeWater(goal: Int = waterGoal, glass: Int = glassMl) { waterGoal = goal; glassMl = glass; sp.edit().putInt("water_goal", goal).putInt("water_glass", glass).apply() }
    fun markHealthSync(ts: Long) { lastHealthSync = ts; sp.edit().putLong("hc_sync", ts).apply() }

    companion object {
        /** Erinnerungen an die Smartwatch weitergeben? */
        fun watchNotify(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("watch_notify", true)
        fun parseTimes(s: String) = s.split(",").mapNotNull { p -> p.split(":").takeIf { it.size == 2 }?.let { (h, m) -> h.toIntOrNull()?.let { hh -> m.toIntOrNull()?.let { mm -> hh to mm } } } }
        fun timesFrom(c: Context) = parseTimes(c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("rem_times", null) ?: "09:00,13:00,18:00,21:30")
        fun shopsFrom(c: Context): Set<String> = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getStringSet("shops", emptySet())!!.toSet()
        fun medTimesFrom(sp: android.content.SharedPreferences) = parseTimes(sp.getString("med_times", null) ?: "").takeIf { it.size == 4 } ?: MedRoutine.DEFAULT_TIMES
        fun remindersOn(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("rem_on", false)
    }
}
