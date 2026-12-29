package de.bauchgefuehl.app.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/**
 * Regelmäßige Medikamente: wer wann dran ist (aus dem Einnahmeschema des Medikationsplans, z. B. „1/2-0-0-0“,
 * oder vom Nutzer zugeordnet) und ob eine Einnahmezeit heute schon bestätigt ist.
 */
object MedRoutine {
    val SLOTS = listOf("Morgens", "Mittags", "Abends", "Zur Nacht")
    val DEFAULT_TIMES = listOf(9 to 0, 12 to 30, 18 to 0, 22 to 0)
    private const val H = 3_600_000L

    /** Eine Einnahme: Name, Menge („½“, „1“), Dosis für den Tagebucheintrag. */
    data class Dose(val name: String, val amount: String, val dose: String, val pzn: String = "") {
        val label get() = if (amount == "1") name else "$amount $name"
    }

    private fun pretty(a: String) = when (a.trim()) { "1/2", "0,5", "0.5" -> "½"; "1/4", "0,25" -> "¼"; "3/4" -> "¾"; "1/3" -> "⅓"; "1 1/2", "1,5" -> "1½"; else -> a.trim() }
    private fun zero(a: String) = a.trim().let { it.isEmpty() || it == "0" || it == "-" }

    /** Teile des Schemas „morgens-mittags-abends-nachts“; null, wenn kein solches Schema. */
    fun parts(schema: String): List<String>? {
        val p = schema.split('-').map { it.trim() }
        return if (p.size in 3..4 && p.all { it.isEmpty() || Regex("[0-9½¼¾/.,\\s]+").matches(it) }) (p + List(4 - p.size) { "0" }) else null
    }

    /** Vorgeschlagene Einnahmezeiten je Medikament: aus dem Schema, sonst regelmäßige morgens; „bei Bedarf“ nie. */
    fun defaults(p: Profile): Map<String, Set<Int>> {
        val out = linkedMapOf<String, Set<Int>>()
        p.plan.forEach { m ->
            val parts = parts(m.schema)
            out[m.name] = when {
                parts != null -> parts.indices.filter { !zero(parts[it]) }.toSet()
                m.kind == "regelmäßig" -> setOf(0)
                else -> emptySet()
            }
        }
        p.meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() && out.keys.none { k -> k.equals(it, true) } }.forEach { out[it] = setOf(0) }
        // Ergänzungen in der Test-Pause nicht anbieten und nicht erinnern
        p.supps.filter { Supplements.paused(it) }.forEach { s -> out.keys.filter { it.equals(s.name, true) }.forEach { out.remove(it) } }
        return out
    }

    /** Alle regelmäßigen Medikamente mit Zeiten; [overrides] (vom Nutzer geändert) gehen vor. */
    fun slots(p: Profile, overrides: Map<String, Set<Int>>) = defaults(p).mapValues { (k, v) -> overrides[k] ?: v }

    /** Einnahmen zu einer Zeit. */
    fun doses(p: Profile, overrides: Map<String, Set<Int>>, slot: Int): List<Dose> = slots(p, overrides).filter { slot in it.value }.map { (name, _) ->
        val m = p.plan.firstOrNull { it.name == name }
        val amt = m?.let { parts(it.schema) }?.get(slot)?.takeIf { !zero(it) }?.let(::pretty) ?: "1"
        Dose(name, amt, listOf(if (amt == "1") "" else "$amt Stück", m?.strength ?: "").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "1 Stück" }, m?.pzn ?: "")
    }

    fun startMs(day: LocalDate, t: Pair<Int, Int>, zone: ZoneId = ZoneId.systemDefault()) = day.atStartOfDay(zone).toInstant().toEpochMilli() + t.first * H + t.second * 60_000L

    /** Zeitfenster einer Einnahmezeit: 2 Std. vor der Uhrzeit bis 2 Std. vor der nächsten. */
    fun window(day: LocalDate, times: List<Pair<Int, Int>>, slot: Int): LongRange {
        val from = startMs(day, times[slot]) - 2 * H
        val next = (slot + 1 until 4).firstOrNull()?.let { startMs(day, times[it]) - 2 * H } ?: (startMs(day.plusDays(1), times[0]) - 2 * H)
        return from until maxOf(next, from + H)
    }

    /** Noch nicht eingetragene Einnahmen einer Zeit am Tag. */
    fun open(doses: List<Dose>, meds: List<Med>, w: LongRange) = doses.filter { d -> meds.none { it.ts in w && it.name.equals(d.name, true) } }

    fun toMeds(doses: List<Dose>, ts: Long, slot: Int) = doses.map { Med(ts = ts, name = it.name, dose = it.dose, kind = "regelmäßig", note = SLOTS[slot], pzn = it.pzn) }

    fun overridesFromJson(s: String?): Map<String, Set<Int>> = runCatching {
        val o = JSONObject(s ?: "{}"); o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } }
    }.getOrDefault(emptyMap())
    fun overridesToJson(m: Map<String, Set<Int>>) = JSONObject().apply { m.forEach { (k, v) -> put(k, org.json.JSONArray(v.sorted())) } }.toString()
}

/** Wiederkehrende Mahlzeiten: „wie üblich“, „wie letzten Donnerstag“, „wie gestern“. */
object Usual {
    data class Suggestion(val label: String, val meal: Meal, val count: Int = 1) {
        val text get() = meal.items.joinToString(", ") { it.name }
    }
    private fun key(m: Meal) = m.items.map { it.name.lowercase().trim() }.sorted().joinToString("|")
    private val DAY = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

    fun suggestions(meals: List<Meal>, type: String, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): List<Suggestion> {
        fun day(m: Meal) = java.time.Instant.ofEpochMilli(m.ts).atZone(zone).toLocalDate()
        val past = meals.filter { it.meal == type && it.items.isNotEmpty() && day(it).isBefore(today) && !day(it).isBefore(today.minusDays(30)) }.sortedByDescending { it.ts }
        val out = mutableListOf<Suggestion>()
        past.groupBy(::key).filter { it.value.size >= 3 }.maxByOrNull { it.value.size }?.let { (_, l) -> out += Suggestion("Wie üblich (${l.size}× in 30 Tagen)", l.first(), l.size) }
        past.firstOrNull { day(it) == today.minusDays(7) }?.let { out += Suggestion("Wie letzten ${DAY[today.dayOfWeek.value - 1]}", it) }
        past.firstOrNull { day(it) == today.minusDays(1) }?.let { out += Suggestion("Wie gestern", it) }
        return out.distinctBy { key(it.meal) }
    }

    /** Neue Mahlzeit nach Vorlage (neue ID, jetzt). */
    fun copy(src: Meal, ts: Long = System.currentTimeMillis(), type: String = src.meal) =
        Meal(ts = ts, meal = type, items = src.items, tags = src.tags, fatManual = src.fatManual)
}
