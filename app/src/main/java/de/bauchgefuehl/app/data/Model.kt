package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Item(val name: String, val kcal100: Double, val g: Double, val fat100: Double? = null,
                val carb100: Double? = null, val sugar100: Double? = null, val protein100: Double? = null,
                /** Süßstoffe/Zuckeralkohole laut Zutatenliste, z. B. Aspartam, Sorbit. */
                val sweet: List<String> = emptyList(),
                /** Mehrwertige Alkohole (Zuckeraustauschstoffe) g pro 100 g laut Nährwerttabelle, falls angegeben. */
                val polyol100: Double? = null,
                /** Auslöser, die beim Hinzufügen für dieses Lebensmittel erkannt wurden (z. B. aus der Zutatenliste). */
                val tags: List<String> = emptyList()) {
    val polyol get() = polyol100?.let { it * g / 100 }
    val kcal get() = kcal100 * g / 100
    val fat get() = fat100?.let { it * g / 100 }
    val carb get() = carb100?.let { it * g / 100 }
    val sugar get() = sugar100?.let { it * g / 100 }
    val protein get() = protein100?.let { it * g / 100 }
}

/** Summe eines Nährwerts; null, wenn er bei keinem Lebensmittel bekannt ist. */
fun List<Item>.sumOrNull(f: (Item) -> Double?): Double? = mapNotNull(f).takeIf { it.isNotEmpty() }?.sum()

/** Nährwerte einer Mahlzeit oder eines Tages. */
data class Macros(val kcal: Double, val carb: Double?, val sugar: Double?, val protein: Double?, val fat: Double?) {
    companion object {
        fun of(items: List<Item>) = Macros(items.sumOf { it.kcal }, items.sumOrNull { it.carb }, items.sumOrNull { it.sugar }, items.sumOrNull { it.protein }, items.sumOrNull { it.fat })
    }
}

/** Eigenes Lebensmittel oder Gericht aus Zutaten, im Profil gespeichert. */
data class Dish(val id: String = newId(), val name: String, val items: List<Item>, val tags: List<String> = emptyList(), val ts: Long = System.currentTimeMillis()) {
    val grams get() = items.sumOf { it.g }
    /** Als ein Lebensmittel mit Werten pro 100 g und der ganzen Menge als Portion. */
    fun asItem(): Item {
        val g = grams.takeIf { it > 0 } ?: 100.0
        fun per100(f: (Item) -> Double?) = items.sumOrNull(f)?.let { it / g * 100 }
        return Item(name, items.sumOf { it.kcal } / g * 100, g, per100 { it.fat }, per100 { it.carb }, per100 { it.sugar }, per100 { it.protein },
            items.flatMap { it.sweet }.distinct(), tags = (items.flatMap { it.tags } + tags).distinct())
    }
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
    /** Warum gegessen (freiwillig): hunger, gewohnheit, lust, stress, gesellschaft. */
    val why: String? = null,
    /** Hastig gegessen (schnell, wenig gekaut). */
    val hasty: Boolean = false,
) : Entry() {
    override val type get() = "meal"
    val kcal get() = items.sumOf { it.kcal }
    /** Fett in g: manuell, sonst Summe der bekannten Werte; null nur, wenn bei keinem Lebensmittel Fett bekannt ist. */
    val fat: Double? get() = fatManual ?: if (items.any { it.fat100 != null }) items.sumOf { it.fat ?: 0.0 } else null
    /** Lebensmittel ohne Fettangabe (fehlen in der Summe). */
    val fatUnknown: List<String> get() = if (fatManual != null) emptyList() else items.filter { it.fat100 == null }.map { it.name }
    val macros get() = Macros.of(items).let { if (fatManual != null) it.copy(fat = fatManual) else it }
}

data class Stool(
    override val id: String = newId(), override val ts: Long,
    val bristol: Int, val urgency: Int, val pain: Int, val bloating: Int,
    val flags: List<String>, val note: String = "",
    /** Minuten vom Toilettengang, bis wieder Ruhe im Bauch ist. */
    val duration: Int? = null,
    /** Form am Ende, wenn sie sich während des Stuhlgangs ändert (z. B. Beginn 3, Ende 6); sonst null. */
    val bristolEnd: Int? = null,
    /** Geruch: 1 wie üblich, 2 deutlich unangenehm, 3 sehr stark/faulig; null = nicht angegeben. */
    val odor: Int? = null,
    /** Optionale Angaben: Farbe (Schlüssel aus K.COLOR) und Menge (1 wenig, 2 normal, 3 viel). */
    val color: String? = null,
    val amount: Int? = null,
    /** Wo der Bauch wehtut (Schlüssel aus K.SPOTS), nur bei Schmerz. */
    val spots: List<String> = emptyList(),
) : Entry() {
    override val type get() = "stool"
    /** Toilettengang ohne Erfolg (nur Drang). */
    val empty get() = "ohne" in flags
    /** Form wechselt während des Stuhlgangs. */
    val mixed get() = bristolEnd != null && bristolEnd != bristol
    val bMin get() = minOf(bristol, bristolEnd ?: bristol)
    val bMax get() = maxOf(bristol, bristolEnd ?: bristol)
    /** Kurzform, z. B. „3“ oder „3 → 6“. */
    val bLabel get() = if (mixed) "$bristol → $bristolEnd" else "$bristol"
    val bad get() = !empty && (bMin <= 2 || bMax >= 6 || pain >= 5)
}

data class Mood(
    override val id: String = newId(), override val ts: Long,
    val stress: Int, val mood: Int, val sleepQ: Int?,
    val sleepH: Double? = null, val steps: Long? = null, val hr: Int? = null, val weight: Double? = null,
    val flags: List<String> = emptyList(), val note: String = "",
    /** Sorge, ob/wann/wo eine Toilette erreichbar ist (0–10), z. B. vor dem Losgehen. */
    val anx: Int? = null,
    /** Körpertemperatur in °C, wenn gemessen. */
    val temp: Double? = null,
    /** Wie oft nachts aufgewacht (5 = 5 oder öfter). */
    val wakes: Int? = null,
    /** Schlafwert von Ring oder Uhr (0–100), von Hand übertragen. */
    val sleepScore: Int? = null,
    /** Eingeschlafen und aufgewacht („HH:mm“), von Hand. */
    val bed: String? = null, val up: String? = null,
    /** Von Hand gemessen: Blutdruck (mmHg) und Blutzucker (mg/dl). */
    val bpSys: Int? = null, val bpDia: Int? = null, val glucose: Int? = null,
) : Entry() {
    override val type get() = "mood"
    /** Infekt oder Fieber (ab 38 °C): solche Tage verfälschen die Auslöser-Suche. */
    val sick get() = "krank" in flags || "fieber" in flags || (temp ?: 0.0) >= 38.0
    val fever get() = "fieber" in flags || (temp ?: 0.0) >= 38.0
}

/**
 * Periode: [ts] ist der Beginn (Tagesanfang), [end] der letzte Tag (Tagesanfang), null = läuft noch.
 * [flow] Stärke 1–3, [cramps] Regelschmerz 0–10 (getrennt vom Bauchschmerz). [src] "hc" = aus Health Connect übernommen.
 */
data class Menses(
    override val id: String = newId(), override val ts: Long, val end: Long? = null,
    val flow: Int? = null, val cramps: Int? = null, val note: String = "", val src: String = "",
) : Entry() {
    override val type get() = "period"
    val start: java.time.LocalDate get() = java.time.Instant.ofEpochMilli(ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val last: java.time.LocalDate? get() = end?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
}

/** Geführte Übung für Bauch und Kopf; before/after: Unruhe im Bauch 0–10. */
/** Wasserlassen (optional, in den Einstellungen einschaltbar). [color] 1–8 nach Urinfarbskala (1 = fast klar, 8 = dunkelbraun). */
data class Urine(
    override val id: String = newId(), override val ts: Long,
    val urgency: Int? = null, val color: Int? = null, val night: Boolean = false, val burn: Boolean = false,
    /** wenig, normal, viel */
    val amount: String? = null, val note: String = "",
    /** Zusätzliche Angaben, Schlüssel siehe [UrineScale.FLAGS]. */
    val flags: List<String> = emptyList(),
) : Entry() {
    override val type get() = "urine"
    val dark get() = (color ?: 0) >= 6
}

data class Practice(
    override val id: String = newId(), override val ts: Long,
    val kind: String, val minutes: Int, val before: Int? = null, val after: Int? = null, val note: String = "",
) : Entry() {
    override val type get() = "practice"
}

data class Med(
    override val id: String = newId(), override val ts: Long,
    val name: String, val dose: String, val kind: String, val note: String = "",
    /** Enzym zur Mahlzeit: zugehörige Mahlzeit, eingenommene und empfohlene Lipase-Einheiten. */
    val mealId: String? = null, val units: Long? = null, val recUnits: Long? = null,
    /** Pharmazentralnummer (PZN8), leer wenn unbekannt. */
    val pzn: String = "",
    /** Medikament zur Mahlzeit: welches ([MealMed.id]), eingenommene und empfohlene Stückzahl. */
    val medId: String? = null, val count: Int? = null, val recCount: Int? = null,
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
    /** Aus dem Medikationsplan übernommen (Data-Matrix-Code). */
    val plan: List<PlanMed> = emptyList(),
    /** Geführtes Wiedereinführen der FODMAPs (laufender und abgeschlossene Tests). */
    val reintro: List<Reintro.Challenge> = emptyList(),
    /** Medikamente zur Mahlzeit (z. B. Pankreatin nach Fett, Laktase nach Laktose). Ersetzt die Enzym-Felder. */
    val mealMeds: List<MealMed> = emptyList(),
    /** Eigene Fragen fürs Arztgespräch (optional, erscheinen im Arztbericht). */
    val questions: List<DocQuestion> = emptyList(),
    /** Favoriten der Lebensmittelsuche (Herz). */
    val favs: List<Fav> = emptyList(),
    /** Eigene Erfahrungen, die die App mit den Einträgen abgleicht. */
    val beliefs: List<Belief> = emptyList(),
    /** Womit die Beschwerden begannen ([History.START]). */
    val start: List<String> = emptyList(),
    /** Bisherige Behandlungen und ihre Wirkung. */
    val tried: List<Tried> = emptyList(),
    /** Freiwillige Fragebögen (Beschwerde-Check, Stimmungs-Check). */
    val checks: List<Check> = emptyList(),
    /** Näheres zum Beginn, z. B. „Heimreise aus dem Türkei-Urlaub“. */
    val startNote: String = "",
    /** Rauchen und E-Zigarette: "" keine Angabe, "nie", "frueher", "aktuell". */
    val smoke: String = "", val vape: String = "",
    /** Rauchen: von–bis (Jahr) und Zigaretten pro Tag; E-Zigarette: von–bis und ob mit Nikotin ("ja", "nein", ""). */
    val smokeFrom: Int? = null, val smokeTo: Int? = null, val smokePerDay: Int? = null,
    val vapeFrom: Int? = null, val vapeTo: Int? = null, val vapeNic: String = "",
    /** Zyklus erfassen: "" = ja, "wechsel" = nein, Wechseljahre, "aus" = nein, anderer Grund. */
    val cycle: String = "",
    /** Eigene Faktoren, die im Befinden angehakt werden (als Flag "x:Name"). */
    val factors: List<String> = emptyList(),
    /** Berufstätig: "" keine Angabe, "ja", "schicht", "nein"; Arbeitstage 1 = Montag … 7 = Sonntag. */
    val working: String = "", val workDays: List<Int> = listOf(1, 2, 3, 4, 5),
    /** Urlaube und freie Zeiten. */
    val away: List<Away> = emptyList(),
    /** Nahrungsergänzungsmittel (Präparate mit Inhaltsstoffen, seit wann, Menge, Test-Pause). */
    val supps: List<Supp> = emptyList(),
    /** Nimmt gerade bewusst ab: dann keine Warnung bei Gewichtsverlust. */
    val dieting: Boolean = false,
) {
    /** Zyklus-Funktionen (Karte, Periode-Haken, Hinweise) anzeigen? */
    val cycleOn get() = cycle.isEmpty() && sex != "m"
    /** Medikamente zur Mahlzeit, die eine Menge vorschlagen. */
    val dosedMeds get() = mealMeds.filter { it.recommends }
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

    fun item(it: JSONObject) = Item(it.s("name"), it.optDouble("kcal100", 0.0), it.optDouble("g", 0.0), it.dOrNull("fat100"),
        it.dOrNull("carb100"), it.dOrNull("sugar100"), it.dOrNull("protein100"), it.strs("sweet"), it.dOrNull("polyol100"), it.strs("tags"))
    fun itemJson(it: Item): JSONObject = JSONObject().put("name", it.name).put("kcal100", it.kcal100).put("g", it.g).put("fat100", it.fat100 ?: JSONObject.NULL).apply {
        it.carb100?.let { v -> put("carb100", v) }; it.sugar100?.let { v -> put("sugar100", v) }; it.protein100?.let { v -> put("protein100", v) }
        if (it.sweet.isNotEmpty()) put("sweet", arr(it.sweet))
        it.polyol100?.let { v -> put("polyol100", v) }
        if (it.tags.isNotEmpty()) put("tags", arr(it.tags))
    }

    fun parseDish(o: JSONObject): Dish? = runCatching {
        Dish(o.getString("id"), o.s("name"), (o.optJSONArray("items") ?: JSONArray()).let { a -> (0 until a.length()).map { item(a.getJSONObject(it)) } }, o.strs("tags"), o.optLong("ts"))
    }.getOrNull()
    fun dishJson(d: Dish): JSONObject = JSONObject().put("id", d.id).put("type", "dish").put("ts", d.ts).put("name", d.name)
        .put("items", JSONArray(d.items.map(::itemJson))).put("tags", arr(d.tags))

    fun parse(o: JSONObject): Entry? = runCatching {
        val id = o.getString("id"); val ts = o.getLong("ts")
        when (o.optString("type")) {
            "meal" -> Meal(id, ts, o.s("meal"),
                (o.optJSONArray("items") ?: JSONArray()).let { a ->
                    (0 until a.length()).map { a.getJSONObject(it) }.map(::item)
                }, o.strs("tags"), o.s("ean"), o.s("note"), o.dOrNull("fatManual"),
                o.optString("why").ifBlank { null }, o.optBoolean("hasty"))
            "stool" -> Stool(id, ts, o.optInt("bristol", 4), o.optInt("urgency"), o.optInt("pain"), o.optInt("bloating"), o.strs("flags"), o.s("note"), o.iOrNull("duration") ?: o.iOrNull("calm"), o.iOrNull("bristolEnd"), o.iOrNull("odor"), o.optString("color").ifEmpty { null }, o.iOrNull("amount"), o.strs("spots"))
            "mood" -> Mood(id, ts, o.optInt("stress", 5), o.optInt("mood", 5), o.iOrNull("sleepQ"), o.dOrNull("sleepH"),
                o.lOrNull("steps"), o.iOrNull("hr"), o.dOrNull("weight"), o.strs("flags"), o.s("note"), o.iOrNull("anx"), o.dOrNull("temp"), o.iOrNull("wakes"), o.iOrNull("sleepScore"), o.optString("bed").ifEmpty { null }, o.optString("up").ifEmpty { null }, o.iOrNull("bpSys"), o.iOrNull("bpDia"), o.iOrNull("glucose"))
            "urine" -> Urine(id, ts, o.iOrNull("urgency"), o.iOrNull("color"), o.optBoolean("night"), o.optBoolean("burn"), o.optString("amount").ifBlank { null }, o.s("note"), o.strs("flags"))
            "practice" -> Practice(id, ts, o.s("kind"), o.optInt("minutes"), o.iOrNull("before"), o.iOrNull("after"), o.s("note"))
            "period" -> Menses(id, ts, o.lOrNull("end"), o.iOrNull("flow"), o.iOrNull("cramps"), o.s("note"), o.s("src"))
            "med" -> Med(id, ts, o.s("name"), o.s("dose"), o.s("kind"), o.s("note"), o.s("mealId").ifEmpty { null }, o.lOrNull("units"), o.lOrNull("recUnits"), o.s("pzn"),
                o.s("medId").ifEmpty { null }, o.iOrNull("count"), o.iOrNull("recCount"))
            else -> null
        }
    }.getOrNull()

    fun toJson(e: Entry): JSONObject = JSONObject().apply {
        put("id", e.id); put("type", e.type); put("ts", e.ts)
        when (e) {
            is Meal -> {
                put("meal", e.meal); put("kcal", Math.round(e.kcal)); put("tags", arr(e.tags)); put("ean", e.ean); put("note", e.note)
                put("items", JSONArray(e.items.map(::itemJson)))
                put("fatManual", e.fatManual ?: JSONObject.NULL); put("fat", e.fat ?: JSONObject.NULL)
                e.why?.let { put("why", it) }; if (e.hasty) put("hasty", true)
            }
            is Stool -> { put("bristol", e.bristol); put("urgency", e.urgency); put("pain", e.pain); put("bloating", e.bloating); put("flags", arr(e.flags)); put("note", e.note); if (e.spots.isNotEmpty()) put("spots", arr(e.spots))
                put("duration", e.duration ?: JSONObject.NULL); e.bristolEnd?.let { put("bristolEnd", it) }; e.odor?.let { put("odor", it) }; e.color?.let { put("color", it) }; e.amount?.let { put("amount", it) } }
            is Mood -> {
                put("stress", e.stress); put("mood", e.mood); put("sleepQ", e.sleepQ ?: JSONObject.NULL)
                put("sleepH", e.sleepH ?: JSONObject.NULL); put("steps", e.steps ?: JSONObject.NULL); put("hr", e.hr ?: JSONObject.NULL)
                put("weight", e.weight ?: JSONObject.NULL); put("flags", arr(e.flags)); put("note", e.note); put("anx", e.anx ?: JSONObject.NULL)
                e.temp?.let { put("temp", it) }; e.wakes?.let { put("wakes", it) }; e.sleepScore?.let { put("sleepScore", it) }; e.bed?.let { put("bed", it) }; e.up?.let { put("up", it) }; e.bpSys?.let { put("bpSys", it) }; e.bpDia?.let { put("bpDia", it) }; e.glucose?.let { put("glucose", it) }
            }
            is Menses -> {
                put("end", e.end ?: JSONObject.NULL); put("flow", e.flow ?: JSONObject.NULL); put("cramps", e.cramps ?: JSONObject.NULL)
                put("note", e.note); if (e.src.isNotBlank()) put("src", e.src)
            }
            is Urine -> { e.urgency?.let { put("urgency", it) }; e.color?.let { put("color", it) }; if (e.night) put("night", true); if (e.burn) put("burn", true); e.amount?.let { put("amount", it) }; put("note", e.note); if (e.flags.isNotEmpty()) put("flags", arr(e.flags)) }
            is Practice -> { put("kind", e.kind); put("minutes", e.minutes); e.before?.let { put("before", it) }; e.after?.let { put("after", it) }; put("note", e.note) }
            is Med -> {
                put("name", e.name); put("dose", e.dose); put("kind", e.kind); put("note", e.note)
                put("mealId", e.mealId ?: JSONObject.NULL); put("units", e.units ?: JSONObject.NULL); put("recUnits", e.recUnits ?: JSONObject.NULL)
                if (e.pzn.isNotBlank()) put("pzn", e.pzn)
                if (e.medId != null) put("medId", e.medId)
                if (e.count != null) put("count", e.count)
                if (e.recCount != null) put("recCount", e.recCount)
            }
        }
    }

    fun parseProfile(o: JSONObject) = Profile(o.s("sex"), o.iOrNull("born"), o.iOrNull("height"), o.s("sub"), o.iOrNull("since"),
        o.strs("dx"), o.s("dxo"), o.strs("done"), o.strs("fam"), o.strs("sym"), o.s("meds"), o.s("intol"),
        "", null, null, MedPlan.fromJson(o.optJSONArray("plan")?.toString() ?: "[]"),
        Reintro.fromJson(o.optJSONArray("reintro")),
        // Ab 0.22: Medikamente zur Mahlzeit; ältere Profile haben nur das Enzym
        o.optJSONArray("mealMeds")?.let { MealMeds.fromJson(it) } ?: listOfNotNull(MealMeds.fromLegacy(o.s("enzName"), o.lOrNull("enzUnits"), o.iOrNull("enzPerG"))),
        Questions.fromJson(o.optJSONArray("questions")), Favorites.fromJson(o.optJSONArray("favs")), Beliefs.fromJson(o.optJSONArray("beliefs")),
        o.strs("start"), History.fromJson(o.optJSONArray("tried")), Checks.fromJson(o.optJSONArray("checks")),
        o.s("startNote"), o.s("smoke"), o.s("vape"),
        o.iOrNull("smokeFrom"), o.iOrNull("smokeTo"), o.iOrNull("smokePerDay"), o.iOrNull("vapeFrom"), o.iOrNull("vapeTo"), o.s("vapeNic"), o.s("cycle"), o.strs("factors"),
        o.s("working"), o.optJSONArray("workDays")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: listOf(1, 2, 3, 4, 5), DayKind.fromJson(o.optJSONArray("away")))
        .copy(supps = Supplements.fromJson(o.optJSONArray("supps")), dieting = o.optBoolean("dieting"))

    fun profileJson(p: Profile): JSONObject = JSONObject().apply {
        put("id", "profile"); put("type", "profile"); put("ts", System.currentTimeMillis())
        put("sex", p.sex); put("born", p.born ?: JSONObject.NULL); put("height", p.height ?: JSONObject.NULL); put("sub", p.sub)
        put("since", p.since ?: JSONObject.NULL); put("dx", arr(p.dx)); put("dxo", p.dxo); put("done", arr(p.done))
        put("fam", arr(p.fam)); put("sym", arr(p.sym)); put("meds", p.meds); put("intol", p.intol)
        // Für ältere Versionen und den Web-Prototyp: erstes Medikament nach Fett als Enzym
        val enz = p.mealMeds.firstOrNull { it.basis == "fett" && it.unitsPiece != null }
        put("enzName", enz?.name ?: ""); put("enzUnits", enz?.unitsPiece ?: JSONObject.NULL); put("enzPerG", enz?.unitsPerG?.toInt() ?: JSONObject.NULL)
        if (p.plan.isNotEmpty()) put("plan", org.json.JSONArray(MedPlan.toJson(p.plan)))
        if (p.reintro.isNotEmpty()) put("reintro", Reintro.toJson(p.reintro))
        put("mealMeds", MealMeds.toJson(p.mealMeds))
        if (p.supps.isNotEmpty()) put("supps", Supplements.toJson(p.supps))
        if (p.dieting) put("dieting", true)
        if (p.questions.isNotEmpty()) put("questions", Questions.toJson(p.questions))
        if (p.beliefs.isNotEmpty()) put("beliefs", Beliefs.toJson(p.beliefs))
        if (p.favs.isNotEmpty()) put("favs", Favorites.toJson(p.favs))
        if (p.start.isNotEmpty()) put("start", arr(p.start))
        if (p.tried.isNotEmpty()) put("tried", History.toJson(p.tried))
        if (p.checks.isNotEmpty()) put("checks", Checks.toJson(p.checks))
        if (p.startNote.isNotBlank()) put("startNote", p.startNote)
        if (p.smoke.isNotEmpty()) put("smoke", p.smoke)
        if (p.vape.isNotEmpty()) put("vape", p.vape)
        p.smokeFrom?.let { put("smokeFrom", it) }; p.smokeTo?.let { put("smokeTo", it) }; p.smokePerDay?.let { put("smokePerDay", it) }
        p.vapeFrom?.let { put("vapeFrom", it) }; p.vapeTo?.let { put("vapeTo", it) }; if (p.vapeNic.isNotEmpty()) put("vapeNic", p.vapeNic)
        if (p.cycle.isNotEmpty()) put("cycle", p.cycle)
        if (p.factors.isNotEmpty()) put("factors", JSONArray(p.factors))
        if (p.working.isNotEmpty()) put("working", p.working)
        if (p.workDays != listOf(1, 2, 3, 4, 5)) put("workDays", JSONArray(p.workDays))
        if (p.away.isNotEmpty()) put("away", DayKind.toJson(p.away))
    }
}
