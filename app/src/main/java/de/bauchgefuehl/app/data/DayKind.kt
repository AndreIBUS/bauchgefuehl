package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Urlaub oder freie Zeit von–bis. kind: "verreist", "zuhause" (Urlaub zu Hause) oder "frei" (freie Tage, Feiertage). */
data class Away(val from: LocalDate, val to: LocalDate, val kind: String = "verreist", val note: String = "") {
    operator fun contains(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
}

/** Tagesart: Arbeitstag, freier Tag, Urlaub zu Hause oder verreist – für den Vergleich in der Auswertung. */
object DayKind {
    val AWAY = linkedMapOf("verreist" to "Urlaub, verreist", "zuhause" to "Urlaub zu Hause", "frei" to "Freie Tage / Feiertag")
    val WORKING = linkedMapOf("" to "keine Angabe", "ja" to "ja, feste Tage", "schicht" to "Schicht / wechselnde Tage", "nein" to "nein (z. B. Rente)")
    /** Befinden-Haken bei Schichtarbeit (höchstens einer pro Eintrag). */
    val SHIFTS = linkedMapOf("s:frueh" to "Frühschicht", "s:spaet" to "Spätschicht", "s:nacht" to "Nachtschicht", "frei" to "Frei")
    val DOW = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    /** Reihenfolge und Beschriftung der Gruppen in der Auswertung. */
    val LABEL = linkedMapOf("arbeit" to "Arbeitstage", "frei" to "Freie Tage", "zuhause" to "Urlaub zu Hause", "verreist" to "Urlaub, verreist", "frueh" to "Frühschicht", "spaet" to "Spätschicht", "nacht" to "Nachtschicht", "alltag" to "Alltag")

    fun of(d: LocalDate, p: Profile, moodFlags: Set<String> = emptySet()): String {
        p.away.firstOrNull { d in it }?.let { return it.kind }
        if ("reise" in moodFlags) return "verreist"
        if ("frei" in moodFlags) return "frei"
        // Nachtschicht zuerst: zählt auch, wenn am selben Tag noch Spät eingetragen ist
        if ("s:nacht" in moodFlags) return "nacht"
        if ("s:spaet" in moodFlags) return "spaet"
        if ("s:frueh" in moodFlags) return "frueh"
        return when (p.working) {
            "", "ja" -> if (d.dayOfWeek.value in p.workDays) "arbeit" else "frei"
            else -> "alltag"
        }
    }

    fun fmt(d: LocalDate) = "%02d.%02d.".format(d.dayOfMonth, d.monthValue)
    fun text(a: Away) = (if (a.from == a.to) fmt(a.from) + a.from.year else "${fmt(a.from)}–${fmt(a.to)}${a.to.year}") + " · " + (AWAY[a.kind] ?: a.kind) + (a.note.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")

    fun toJson(l: List<Away>) = JSONArray(l.map { JSONObject().put("from", it.from.toString()).put("to", it.to.toString()).put("kind", it.kind).put("note", it.note) })
    fun fromJson(a: JSONArray?): List<Away> = a?.let { (0 until it.length()).mapNotNull { i -> runCatching {
        val o = it.getJSONObject(i); Away(LocalDate.parse(o.getString("from")), LocalDate.parse(o.getString("to")), o.optString("kind", "verreist"), o.optString("note"))
    }.getOrNull() } } ?: emptyList()
}
