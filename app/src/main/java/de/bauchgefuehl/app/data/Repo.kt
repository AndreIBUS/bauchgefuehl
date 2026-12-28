package de.bauchgefuehl.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class Repo(private val ctx: Context) {
    private val dao = AppDb.get(ctx).dao()

    val entries: Flow<List<Entry>> = dao.entries().map { rows -> rows.mapNotNull { if (it.type == "profile" || it.type == "dish") null else Codec.parse(JSONObject(it.json)) } }
    val dishes: Flow<List<Dish>> = dao.entries().map { rows -> rows.filter { it.type == "dish" }.mapNotNull { Codec.parseDish(JSONObject(it.json)) }.sortedBy { it.name.lowercase() } }
    val profile: Flow<Profile> = dao.entries().map { rows -> rows.firstOrNull { it.type == "profile" }?.let { Codec.parseProfile(JSONObject(it.json)) } ?: Profile() }
    val days: Flow<List<HealthDay>> = dao.days()

    /** Einträge einmalig lesen (für Hintergrund-Erinnerungen). */
    suspend fun entriesOnce(): List<Entry> = dao.entriesOnce().mapNotNull { if (it.type == "profile" || it.type == "dish") null else Codec.parse(JSONObject(it.json)) }
    suspend fun profileOnce(): Profile = dao.entriesOnce().firstOrNull { it.type == "profile" }?.let { Codec.parseProfile(JSONObject(it.json)) } ?: Profile()
    suspend fun save(e: Entry) = dao.put(EntryRow(e.id, e.type, e.ts, Codec.toJson(e).toString()))
    suspend fun delete(id: String) {
        dao.delete(id)
        // Läuft die Stoppuhr „Ruhe im Bauch“ für diesen Eintrag, mit ihm beenden
        if (CalmTimer.load(ctx)?.stoolId == id) CalmTimer.clear(ctx)
    }
    suspend fun saveProfile(p: Profile) = dao.put(EntryRow("profile", "profile", System.currentTimeMillis(), Codec.profileJson(p).toString()))
    suspend fun saveDish(d: Dish) = dao.put(EntryRow(d.id, "dish", d.ts, Codec.dishJson(d).toString()))
    /**
     * Gespeicherte Tage behalten ihre Werte, wenn Health Connect sie nicht mehr liefert
     * (z. B. nachdem eine Uhr-App getrennt wurde und Health Connect ihre Daten gelöscht hat).
     */
    suspend fun saveDays(d: List<HealthDay>) {
        var old = dao.daysOnce().associateBy { it.date }
        // Einmalig (0.42.8): Ruhepuls/Puls der letzten Wochen verwerfen – sie konnten aus Trainings-Pulswerten
        // zu hoch geschätzt sein. Der nächste Abgleich liefert sie neu.
        val sp = ctx.getSharedPreferences("health", Context.MODE_PRIVATE)
        if (!sp.getBoolean("hrfix1", false)) {
            val since = java.time.LocalDate.now().minusDays(35).toString()
            old = old.mapValues { (k, v) -> if (k >= since) v.copy(restHr = null, hrAvg = null, hrMax = null) else v }
            sp.edit().putBoolean("hrfix1", true).apply()
        }
        dao.putDays(d.map { n -> old[n.date]?.let { HealthDay.merge(it, n) } ?: n })
    }

    /** Perioden aus Health Connect übernehmen, ohne selbst eingetragene oder bearbeitete zu überschreiben. */
    suspend fun mergePeriods(hc: List<Menses>): Int {
        if (!profileOnce().cycleOn) return 0 // Zyklus im Profil abgeschaltet (z. B. Wechseljahre)
        val have = dao.entriesOnce().filter { it.type == "period" }.mapNotNull { Codec.parse(JSONObject(it.json)) as? Menses }
        var n = 0
        for (p in hc) {
            val mine = have.filter { it.src != "hc" }
            if (mine.any { it.id == p.id }) continue
            val pEnd = p.last ?: p.start.plusDays(6)
            if (mine.any { m -> !m.start.isAfter(pEnd) && !(m.last ?: m.start.plusDays(6)).isBefore(p.start) }) continue
            if (have.any { it.id == p.id && it == p }) continue
            // Ältere Übernahme derselben Periode mit anderem Beginn ersetzen.
            have.filter { it.src == "hc" && it.id != p.id && !it.start.isAfter(pEnd) && !(it.last ?: it.start.plusDays(6)).isBefore(p.start) }.forEach { delete(it.id) }
            save(p); n++
        }
        return n
    }

    suspend fun exportJson(): String {
        val arr = JSONArray(dao.entriesOnce().map { JSONObject(it.json) })
        return JSONObject().put("app", "darmonie").put("v", 1).put("entries", arr).toString(1)
    }

    /** Liest ein Backup aus der App oder dem Web-Prototyp. Vorhandene Einträge bleiben, Duplikate werden übersprungen. */
    suspend fun importJson(text: String): Int {
        val root = text.trim()
        val arr = if (root.startsWith("[")) JSONArray(root) else JSONObject(root).getJSONArray("entries")
        val have = dao.entriesOnce().map { it.id }.toSet()
        var n = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id"); if (id.isEmpty() || id in have) continue
            if (o.optString("type") == "profile") { dao.put(EntryRow("profile", "profile", o.optLong("ts"), o.toString())); n++; continue }
            if (o.optString("type") == "dish") { Codec.parseDish(o)?.let { saveDish(it); n++ }; continue }
            val e = Codec.parse(o) ?: continue
            save(e); n++
        }
        return n
    }
}
