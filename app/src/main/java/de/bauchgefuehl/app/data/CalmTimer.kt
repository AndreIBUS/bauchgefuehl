package de.bauchgefuehl.app.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Stoppuhr „bis wieder Ruhe im Bauch“: startet mit dem Toilettengang und läuft weiter,
 * auch nach dem Speichern und wenn die App geschlossen wird. Gestoppt wird im Tagebuch
 * mit „Jetzt ist Ruhe“; die Minuten landen dann im zugehörigen Eintrag.
 */
object CalmTimer {
    data class Running(val start: Long, val stoolId: String?)

    val state = mutableStateOf<Running?>(null)
    private var loaded = false

    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(c: Context): Running? {
        if (!loaded) {
            loaded = true
            val s = sp(c).getLong("calm_start", 0L)
            // Länger als 12 Stunden vergessen: verwerfen, sonst blockiert sie neue Stoppuhren
            if (s > 0 && System.currentTimeMillis() - s > 12 * 3_600_000L) sp(c).edit().remove("calm_start").remove("calm_id").remove("calm_hidden").apply()
            val s2 = sp(c).getLong("calm_start", 0L)
            state.value = if (s2 > 0) Running(s2, sp(c).getString("calm_id", null)) else null
        }
        return state.value
    }

    fun start(c: Context, at: Long = System.currentTimeMillis()) {
        sp(c).edit().putLong("calm_start", at).remove("calm_id").remove("calm_hidden").apply(); state.value = Running(at, null)
        notify(c)
    }

    private fun notify(c: Context) = runCatching { de.bauchgefuehl.app.CalmNotify.update(c) }

    /** Verknüpft die laufende Uhr mit dem gespeicherten Eintrag. */
    fun attach(c: Context, id: String) {
        val r = load(c) ?: return
        sp(c).edit().putString("calm_id", id).apply(); state.value = r.copy(stoolId = id); notify(c)
    }

    /** Benachrichtigung weggewischt: nicht wieder anzeigen; die Uhr läuft im Tagebuch weiter. */
    fun hide(c: Context) { sp(c).edit().putBoolean("calm_hidden", true).apply() }
    fun hidden(c: Context) = sp(c).getBoolean("calm_hidden", false)

    fun clear(c: Context) { sp(c).edit().remove("calm_start").remove("calm_id").remove("calm_hidden").apply(); state.value = null; notify(c) }

    fun minutes(r: Running, now: Long = System.currentTimeMillis()) = ((now - r.start) / 60_000L).toInt().coerceAtLeast(1)
}
