package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Item(val name: String, val kcal100: Double, val g: Double, val fat100: Double? = null) {
    val kcal get() = kcal100 * g / 100
    val fat get() = fat100?.let { it * g / 100 }
}

sealed class Entry {
    abstract val id: String
    abstract val ts: Long
    abstract val type: String
}

data class Meal(
    override val id: String = newId(), override val ts: Long,
    val meal: String, val items: List<Item>, val tags: List<String>,
    val ean: String = "", val note: String = "",
    /** Manuell eingegebenes Fett gesamt (g); hat Vorrang vor der Berechnung. */
    val fatManual: Double? = null,
) : Entry() {
    override val type get() = "meal"
    val kcal get() = items.sumOf { it.kcal }
    /** Fett in g: manuell, sonst Summe der bekannten Werte; null nur, wenn bei keinem Lebensmittel Fett bekannt ist. */
    val fat: Double? get() = fatManual ?: if (items.any { it.fat100 != null }) items.sumOf { it.fat ?: 0.0 } else null
    /** Lebensmittel ohne Fettangabe (fehlen in der Summe). */
    val fatUnknown: List<String> get() = if (fatManual != null) emptyList() else items.filter { it.fat100 == null }.map { it.name }
}

data class Stool(
    override val id: String = newId(), override val ts: Long,
    val bristol: Int, val urgency: Int, val pain: Int, val bloating: Int,
    val flags: List<String>, val note: String = "",
    /** Dauer der Sitzung in Minuten. */
    val duration: Int? = null,
    /** Minuten bis wieder Ruhe im Darm (0 = sofort). */
    val calm: Int? = null,
) : Entry() {
    override val type get() = "stool"
    /** Toilettengang ohne Erfolg (nur Drang). */
    val empty get() = "ohne" in flags
    val bad get() = !empty && (bristol <= 2 || bristol >= 6 || pain >= 5)
}

data class Mood(
    override val id: String = newId(), override val ts: Long,
    val stress: Int, val mood: Int, val sleepQ: Int?,
    val sleepH: Double? = null, val steps: Long? = null, val hr: Int? = null, val weight: Double? = null,
    val flags: List<String> = emptyList(), val note: String = "",
    /** Sorge, ob/wann/wo eine Toilette erreichbar ist (0–10), z. B. vor dem Losgehen. */
    val anx: Int? = null,
) : Entry() {
    override val type get() = "mood"
}

data class Med(
    override val id: String = newId(), override val ts: Long,
    val name: String, val dose: String, val kind: String, val note: String = "",
    /** Enzym zur Mahlzeit: zugehörige Mahlzeit, eingenommene und empfohlene Lipase-Einheiten. */
    val mealId: String? = null, val units: Long? = null, val recUnits: Long? = null,
    /** Pharmazentralnummer (PZN8), leer wenn unbekannt. */
    val pzn: String = "",
) : Entry() {
    override val type get() = "med"
}

data class Profile(
    val sex: String = "", val born: Int? = null, val height: Int? = null, val sub: String = "",
    val since: Int? = null, val dx: List<String> = emptyList(), val dxo: String = "",
    val done: List<String> = emptyList(), val fam: List<String> = emptyList(),
    val sym: List<String> = emptyList(), val meds: String = "", val intol: String = "",
    /** Enzymersatz (z. B. Pangrol): Name, Lipase-Einheiten pro Kapsel, Einheiten pro g Fett (ärztlich festgelegt). */
    val enzName: String = "", val enzUnits: Long? = null, val enzPerG: Int? = null,
) {
    val enzymeOn get() = enzName.isNotBlank() && (enzUnits ?: 0) > 0 && (enzPerG ?: 0) > 0
    /** Empfohlene Kapseln für [fat] g Fett: aufgerundet ab einem Viertel Kapsel. */
    fun capsulesFor(fat: Double): Int {
        if (!enzymeOn || fat < 1) return 0
        val caps = fat * enzPerG!! / enzUnits!!
        return kotlin.math.max(1, kotlin.math.ceil(caps - 0.25).toInt())
    }
    val age: Int? get() = born?.let { java.time.LocalDate.now().year - it }
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(14)

/** JSON im selben Format wie der Web-Prototyp, damit dessen Backup eingelesen werden kann. */
object Codec {
    private fun JSONObject.strs(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    private fun JSONObject.dOrNull(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.iOrNull(k: String) = dOrNull(k)?.toInt()
    private fun JSONObject.lOrNull(k: String) = dOrNull(k)?.toLong()
    private fun JSONObject.s(k: String) = if (has(k) && !isNull(k)) optString(k) else ""
    private fun arr(l: List<String>) = JSONArray(l)

    fun parse(o: JSONObject): Entry? = runCatching {
        val id = o.getString("id"); val ts = o.getLong("ts")
        when (o.optString("type")) {
            "meal" -> Meal(id, ts, o.s("meal"),
                (o.optJSONArray("items") ?: JSONArray()).let { a ->
                    (0 until a.length()).map { a.getJSONObject(it) }.map { Item(it.s("name"), it.optDouble("kcal100", 0.0), it.optDouble("g", 0.0), it.dOrNull("fat100")) }
                }, o.strs("tags"), o.s("ean"), o.s("note"), o.dOrNull("fatManual"))
            "stool" -> Stool(id, ts, o.optInt("bristol", 4), o.optInt("urgency"), o.optInt("pain"), o.optInt("bloating"), o.strs("flags"), o.s("note"), o.iOrNull("duration"), o.iOrNull("calm"))
            "mood" -> Mood(id, ts, o.optInt("stress", 5), o.optInt("mood", 5), o.iOrNull("sleepQ"), o.dOrNull("sleepH"),
                o.lOrNull("steps"), o.iOrNull("hr"), o.dOrNull("weight"), o.strs("flags"), o.s("note"), o.iOrNull("anx"))
            "med" -> Med(id, ts, o.s("name"), o.s("dose"), o.s("kind"), o.s("note"), o.s("mealId").ifEmpty { null }, o.lOrNull("units"), o.lOrNull("recUnits"), o.s("pzn"))
            else -> null
        }
    }.getOrNull()

    fun toJson(e: Entry): JSONObject = JSONObject().apply {
        put("id", e.id); put("type", e.type); put("ts", e.ts)
        when (e) {
            is Meal -> {
                put("meal", e.meal); put("kcal", Math.round(e.kcal)); put("tags", arr(e.tags)); put("ean", e.ean); put("note", e.note)
                put("items", JSONArray(e.items.map { JSONObject().put("name", it.name).put("kcal100", it.kcal100).put("g", it.g).put("fat100", it.fat100 ?: JSONObject.NULL) }))
                put("fatManual", e.fatManual ?: JSONObject.NULL); put("fat", e.fat ?: JSONObject.NULL)
            }
            is Stool -> { put("bristol", e.bristol); put("urgency", e.urgency); put("pain", e.pain); put("bloating", e.bloating); put("flags", arr(e.flags)); put("note", e.note)
                put("duration", e.duration ?: JSONObject.NULL); put("calm", e.calm ?: JSONObject.NULL) }
            is Mood -> {
                put("stress", e.stress); put("mood", e.mood); put("sleepQ", e.sleepQ ?: JSONObject.NULL)
                put("sleepH", e.sleepH ?: JSONObject.NULL); put("steps", e.steps ?: JSONObject.NULL); put("hr", e.hr ?: JSONObject.NULL)
                put("weight", e.weight ?: JSONObject.NULL); put("flags", arr(e.flags)); put("note", e.note); put("anx", e.anx ?: JSONObject.NULL)
            }
            is Med -> {
                put("name", e.name); put("dose", e.dose); put("kind", e.kind); put("note", e.note)
                put("mealId", e.mealId ?: JSONObject.NULL); put("units", e.units ?: JSONObject.NULL); put("recUnits", e.recUnits ?: JSONObject.NULL)
                if (e.pzn.isNotBlank()) put("pzn", e.pzn)
            }
        }
    }

    fun parseProfile(o: JSONObject) = Profile(o.s("sex"), o.iOrNull("born"), o.iOrNull("height"), o.s("sub"), o.iOrNull("since"),
        o.strs("dx"), o.s("dxo"), o.strs("done"), o.strs("fam"), o.strs("sym"), o.s("meds"), o.s("intol"),
        o.s("enzName"), o.lOrNull("enzUnits"), o.iOrNull("enzPerG"))

    fun profileJson(p: Profile): JSONObject = JSONObject().apply {
        put("id", "profile"); put("type", "profile"); put("ts", System.currentTimeMillis())
        put("sex", p.sex); put("born", p.born ?: JSONObject.NULL); put("height", p.height ?: JSONObject.NULL); put("sub", p.sub)
        put("since", p.since ?: JSONObject.NULL); put("dx", arr(p.dx)); put("dxo", p.dxo); put("done", arr(p.done))
        put("fam", arr(p.fam)); put("sym", arr(p.sym)); put("meds", p.meds); put("intol", p.intol)
        put("enzName", p.enzName); put("enzUnits", p.enzUnits ?: JSONObject.NULL); put("enzPerG", p.enzPerG ?: JSONObject.NULL)
    }
}
