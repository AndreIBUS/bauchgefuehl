package de.bauchgefuehl.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class Repo(ctx: Context) {
    private val dao = AppDb.get(ctx).dao()

    val entries: Flow<List<Entry>> = dao.entries().map { rows -> rows.mapNotNull { if (it.type == "profile" || it.type == "dish") null else Codec.parse(JSONObject(it.json)) } }
    val dishes: Flow<List<Dish>> = dao.entries().map { rows -> rows.filter { it.type == "dish" }.mapNotNull { Codec.parseDish(JSONObject(it.json)) }.sortedBy { it.name.lowercase() } }
    val profile: Flow<Profile> = dao.entries().map { rows -> rows.firstOrNull { it.type == "profile" }?.let { Codec.parseProfile(JSONObject(it.json)) } ?: Profile() }
    val days: Flow<List<HealthDay>> = dao.days()

    suspend fun save(e: Entry) = dao.put(EntryRow(e.id, e.type, e.ts, Codec.toJson(e).toString()))
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun saveProfile(p: Profile) = dao.put(EntryRow("profile", "profile", System.currentTimeMillis(), Codec.profileJson(p).toString()))
    suspend fun saveDish(d: Dish) = dao.put(EntryRow(d.id, "dish", d.ts, Codec.dishJson(d).toString()))
    suspend fun saveDays(d: List<HealthDay>) = dao.putDays(d)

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
