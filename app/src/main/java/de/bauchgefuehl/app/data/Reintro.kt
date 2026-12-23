package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Geführtes Wiedereinführen (Phase 2 der FODMAP-Ernährung): eine FODMAP-Gruppe nach der anderen testen.
 * Ablauf je Test: drei Testtage mit steigender Menge, danach drei Tage Pause mit FODMAP-armem Essen.
 * Deutliche Beschwerden beenden die Steigerung; dann beginnt gleich die Pause.
 */
object Reintro {
    /** Ein Test: Testlebensmittel und drei steigende Mengen (g bzw. ml) mit Klartext. */
    data class Test(val key: String, val title: String, val group: Fodmap.Group, val food: String, val doses: List<Double>,
                    val doseText: List<String>, val tag: String, val tip: String, val item: (Double) -> Item)

    private fun base(name: String) = K.FOODS.first { it.name == name }
    private fun fromBase(name: String, label: String = name): (Double) -> Item = { g -> base(name).item().copy(name = label, g = g) }

    val TESTS = listOf(
        Test("laktose", "Laktose", Fodmap.Group.LAKTOSE, "Milch", listOf(60.0, 125.0, 250.0),
            listOf("½ Glas Milch (60 ml)", "1 Glas Milch (125 ml)", "1 großes Glas Milch (250 ml)"), "laktose",
            "Normale Kuhmilch, pur oder im Kaffee/Müsli.", fromBase("Milch 1,5 %")),
        Test("fruktose", "Fruktose", Fodmap.Group.FRUKTOSE, "Honig", listOf(7.0, 14.0, 21.0),
            listOf("1 TL Honig (7 g)", "2 TL Honig (14 g)", "3 TL Honig (21 g)"), "fruktose",
            "Honig pur, im Tee oder auf FODMAP-armem Brot (z. B. Dinkel-Sauerteig).", fromBase("Honig")),
        Test("sorbit", "Polyole: Sorbit", Fodmap.Group.POLYOLE, "Avocado", listOf(30.0, 60.0, 90.0),
            listOf("⅙ Avocado (30 g)", "⅓ Avocado (60 g)", "½ Avocado (90 g)"), "polyole",
            "Reife Avocado, z. B. aufs Brot.", { g -> Item("Avocado", 160.0, g, 14.7, 1.9, 0.7, 2.0) }),
        Test("mannit", "Polyole: Mannit", Fodmap.Group.POLYOLE, "Champignons", listOf(40.0, 75.0, 150.0),
            listOf("3 Champignons (40 g)", "6 Champignons (75 g)", "12 Champignons (150 g)"), "polyole",
            "Champignons gebraten oder roh im Salat.", { g -> Item("Champignons", 22.0, g, 0.3, 0.6, 0.2, 3.1) }),
        Test("gos", "GOS (Hülsenfrüchte)", Fodmap.Group.GOS, "Kichererbsen", listOf(40.0, 80.0, 120.0),
            listOf("2 EL Kichererbsen (40 g)", "4 EL Kichererbsen (80 g)", "6 EL Kichererbsen (120 g)"), "gos",
            "Kichererbsen aus der Dose, gut abgespült (z. B. im Salat).", fromBase("Kichererbsen")),
        Test("weizen", "Fruktane: Weizen", Fodmap.Group.FRUKTAN, "Toastbrot", listOf(25.0, 50.0, 75.0),
            listOf("1 Scheibe Toast (25 g)", "2 Scheiben Toast (50 g)", "3 Scheiben Toast (75 g)"), "weizen",
            "Weißes Weizentoast, mit FODMAP-armem Belag.", fromBase("Toastbrot")),
        Test("zwiebel", "Fruktane: Zwiebel", Fodmap.Group.FRUKTAN, "Zwiebel", listOf(10.0, 20.0, 40.0),
            listOf("1 EL gedünstete Zwiebel (10 g)", "2 EL Zwiebel (20 g)", "¼–½ Zwiebel (40 g)"), "fruktan",
            "Gedünstet in einem sonst FODMAP-armen Gericht.", fromBase("Zwiebel")),
        Test("knoblauch", "Fruktane: Knoblauch", Fodmap.Group.FRUKTAN, "Knoblauch", listOf(1.5, 3.0, 6.0),
            listOf("½ Zehe Knoblauch", "1 Zehe Knoblauch", "2 Zehen Knoblauch"), "fruktan",
            "Fein gehackt in einem sonst FODMAP-armen Gericht.", fromBase("Knoblauch")),
    )

    fun test(key: String) = TESTS.first { it.key == key }

    /** Bewertung eines Testtags. */
    const val GOOD = 0; const val MILD = 1; const val STRONG = 2
    val RATING = listOf("Gut", "Leichte Beschwerden", "Deutliche Beschwerden")

    const val PAUSE = 3

    data class Challenge(
        val id: String = newId(), val test: String, val start: Long /* epochDay */,
        val ratings: List<Int?> = listOf(null, null, null), val meals: List<String?> = listOf(null, null, null),
        val cancelled: Boolean = false,
    ) {
        val t get() = test(test)
        val startDate: LocalDate get() = LocalDate.ofEpochDay(start)
        /** Testtag, an dem deutliche Beschwerden kamen (0–2), sonst null. */
        val stopAt get() = ratings.indexOfFirst { it == STRONG }.takeIf { it >= 0 }
        /** Letzter Testtag (danach Pause). */
        val lastDose get() = stopAt ?: 2
        val endDay get() = lastDose + PAUSE
        fun dayIndex(today: LocalDate) = (today.toEpochDay() - start).toInt()
        fun finished(today: LocalDate) = cancelled || dayIndex(today) > endDay
        /** Alle Testtage bewertet (bis zum Abbruch bzw. bis Tag 3). */
        val rated get() = (0..lastDose).all { ratings[it] != null }
    }

    sealed interface Today {
        data class Dose(val day: Int, val text: String) : Today
        data class Pause(val day: Int) : Today
        object Done : Today
    }

    fun today(c: Challenge, d: LocalDate = LocalDate.now()): Today {
        val i = c.dayIndex(d)
        return when {
            c.cancelled || i > c.endDay -> Today.Done
            i <= c.lastDose -> Today.Dose(i.coerceAtLeast(0), c.t.doseText[i.coerceIn(0, 2)])
            else -> Today.Pause(i - c.lastDose)
        }
    }

    /** Testtag, der noch bewertet werden sollte: heute nach der Testportion oder ein vergangener Testtag. */
    fun toRate(c: Challenge, d: LocalDate = LocalDate.now()): Int? {
        val i = c.dayIndex(d)
        return (0..minOf(c.lastDose, i)).firstOrNull { c.ratings[it] == null && (it < i || c.meals[it] != null) }
    }

    fun rate(c: Challenge, day: Int, r: Int): Challenge {
        val rs = c.ratings.toMutableList(); rs[day] = r
        // nach deutlichen Beschwerden keine weiteren Testtage
        if (r == STRONG) for (k in day + 1..2) rs[k] = null
        return c.copy(ratings = rs)
    }

    fun taken(c: Challenge, day: Int, mealId: String) = c.copy(meals = c.meals.toMutableList().also { it[day] = mealId })

    /** Ergebnis in Worten, z. B. „Verträgst du bis 1 Glas Milch (125 ml)“. */
    fun result(c: Challenge): String {
        val t = c.t
        if (c.cancelled && c.ratings.all { it == null }) return "Abgebrochen"
        val r = c.ratings
        val d = t.doseText
        val last = (0..2).lastOrNull { r[it] != null } ?: return "Noch kein Ergebnis"
        val firstMild = (0..last).firstOrNull { r[it] == MILD }
        val stop = c.stopAt
        return when {
            r[0] == STRONG -> "Schon die kleine Menge (${d[0]}) machte deutliche Beschwerden – eher meiden"
            stop != null -> "Verträglich bis ${d[stop - 1]}" + (if (firstMild != null && firstMild < stop) " (mit leichten Beschwerden)" else "") + "; ${d[stop]} war zu viel"
            firstMild == null && last == 2 -> "Gut verträglich, auch ${d[2]}"
            firstMild == null -> "Gut verträglich bis ${d[last]} (größere Menge nicht getestet)"
            firstMild == 0 -> "Leichte Beschwerden schon bei ${d[0]}" + if (last > 0) ", getestet bis ${d[last]}" else ""
            else -> "Gut bis ${d[firstMild - 1]}, leichte Beschwerden ab ${d[firstMild]}"
        }
    }

    /** Ampel des Ergebnisses: GREEN gut, YELLOW in Maßen, RED meiden, null offen. */
    fun resultLevel(c: Challenge): Fodmap.Level? = when {
        c.ratings[0] == STRONG -> Fodmap.Level.RED
        c.ratings.all { it == GOOD } -> Fodmap.Level.GREEN
        c.ratings.any { it != null } -> Fodmap.Level.YELLOW
        else -> null
    }

    /** Laufender Test (höchstens einer). */
    fun running(list: List<Challenge>, d: LocalDate = LocalDate.now()) = list.lastOrNull { !it.finished(d) && it.dayIndex(d) >= 0 }

    /** Neuester abgeschlossener Test je Testart. */
    fun latest(list: List<Challenge>, d: LocalDate = LocalDate.now()) =
        list.filter { it.finished(d) && it.ratings.any { r -> r != null } }.groupBy { it.test }.mapValues { it.value.last() }

    /**
     * Andere FODMAPs an einem Test- oder Pausentag verfälschen das Ergebnis: Gruppen (außer der getesteten am Testtag)
     * mit mittlerer oder großer Menge, mit den Lebensmitteln.
     */
    fun conflicts(c: Challenge, meals: List<Meal>, d: LocalDate = LocalDate.now()): List<String> {
        val today = today(c, d)
        val own = c.meals.filterNotNull().toSet()
        val res = Fodmap.meal(meals.filter { it.id !in own }.flatMap { it.items })
            .filter { it.level >= Fodmap.Level.YELLOW && !(today is Today.Dose && it.group == c.t.group) }
        return res.map { "${it.group.label} ${it.level.label} (${it.sources.joinToString(", ")})" }
    }

    fun toJson(l: List<Challenge>) = JSONArray().apply {
        l.forEach { c -> put(JSONObject().put("id", c.id).put("test", c.test).put("start", c.start).put("cancelled", c.cancelled)
            .put("ratings", JSONArray(c.ratings.map { it ?: JSONObject.NULL })).put("meals", JSONArray(c.meals.map { it ?: JSONObject.NULL }))) }
    }

    fun fromJson(a: JSONArray?): List<Challenge> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val key = o.optString("test"); if (TESTS.none { it.key == key }) return@mapNotNull null
        fun list(k: String) = o.optJSONArray(k)?.let { r -> (0 until 3).map { j -> if (r.isNull(j)) null else r.opt(j) } } ?: listOf(null, null, null)
        Challenge(o.optString("id"), key, o.optLong("start"), list("ratings").map { (it as? Number)?.toInt() }, list("meals").map { it as? String }, o.optBoolean("cancelled"))
    }
}
