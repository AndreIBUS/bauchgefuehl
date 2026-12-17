package de.bauchgefuehl.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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
    var kcalGoal by mutableStateOf(sp.getInt("kcal_goal", 0)); private set
    fun changeKcalGoal(v: Int) { kcalGoal = v; sp.edit().putInt("kcal_goal", v).apply() }

    fun changePortrait(on: Boolean) { portrait = on; sp.edit().putBoolean("portrait", on).apply() }
    fun changeTheme(v: String) { theme = v; sp.edit().putString("theme", v).apply() }
    fun changeReminders(on: Boolean) { remindersOn = on; sp.edit().putBoolean("rem_on", on).apply() }
    fun changeTimes(t: List<Pair<Int, Int>>) { reminderTimes = t; sp.edit().putString("rem_times", t.joinToString(",") { "%02d:%02d".format(it.first, it.second) }).apply() }
    fun changeWater(goal: Int = waterGoal, glass: Int = glassMl) { waterGoal = goal; glassMl = glass; sp.edit().putInt("water_goal", goal).putInt("water_glass", glass).apply() }
    fun markHealthSync(ts: Long) { lastHealthSync = ts; sp.edit().putLong("hc_sync", ts).apply() }

    companion object {
        fun parseTimes(s: String) = s.split(",").mapNotNull { p -> p.split(":").takeIf { it.size == 2 }?.let { (h, m) -> h.toIntOrNull()?.let { hh -> m.toIntOrNull()?.let { mm -> hh to mm } } } }
        fun timesFrom(c: Context) = parseTimes(c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("rem_times", null) ?: "09:00,13:00,18:00,21:30")
        fun remindersOn(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("rem_on", false)
    }
}
