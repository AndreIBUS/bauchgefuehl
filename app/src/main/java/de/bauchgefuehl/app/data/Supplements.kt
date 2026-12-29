package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Nahrungsergänzungsmittel: als Präparat eingetragen (wie ein Medikament), dazu optional die für den Darm
 * wichtigen Inhaltsstoffe, „nehme ich seit“, übliche Menge und eine laufende Test-Pause.
 * Ausgewertet wird nicht 2–48 Std. nach jeder Einnahme (bei Täglichem sinnlos), sondern
 * Tage mit gegen ohne, vorher/nachher und Pause gegen Einnahme.
 */
data class Supp(
    val name: String,
    /** Schlüssel aus [Supplements.INGR]. */
    val ingr: List<String> = emptyList(),
    /** Nehme ich seit, z. B. "2025-12" (Monat genügt), leer = unbekannt. */
    val since: String = "",
    /** Übliche Menge, z. B. "1 Portion" oder "400 mg". */
    val amount: String = "",
    /** Beginn einer Test-Pause (Millisekunden), null = keine. */
    val pauseFrom: Long? = null,
)

object Supplements {
    /** Inhaltsstoff mit bekannter Wirkung auf den Darm. dir: +1 macht den Stuhl eher weicher, -1 eher fester, 0 anderes. */
    data class Ingr(val label: String, val rx: Regex, val dir: Int, val hint: String)

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    val INGR: Map<String, Ingr> = linkedMapOf(
        "magnesium" to Ingr("Magnesium", r("magnesium"), 1, "Magnesium kann den Stuhl weicher machen, in höherer Dosis bis zum Durchfall."),
        "eisen" to Ingr("Eisen", r("\\beisen|ferro|eisen\\(ii\\)|eisenbisglycinat"), -1, "Eisen macht eher Verstopfung und färbt den Stuhl dunkel bis schwarz (harmlos)."),
        "calcium" to Ingr("Calcium", r("calcium|kalzium"), -1, "Calcium kann den Stuhl fester machen und Verstopfung fördern."),
        "zink" to Ingr("Zink", r("\\bzink|zinc"), 0, "Zink kann auf nüchternen Magen Übelkeit oder Bauchgrummeln machen – besser zum Essen."),
        "vitc" to Ingr("Vitamin C", r("vitamin c|ascorbin"), 1, "Vitamin C in hoher Dosis (ab etwa 1 g) kann den Stuhl weicher machen."),
        "vitd" to Ingr("Vitamin D", r("vitamin d|cholecalciferol|\\bd3\\b"), 0, "Vitamin D macht in üblicher Dosis kaum Bauchbeschwerden."),
        "omega3" to Ingr("Omega-3 / Fischöl", r("omega|fischöl|epa|dha|krillöl"), 1, "Fischöl kann Aufstoßen und etwas weicheren Stuhl machen, besonders in hoher Dosis."),
        "probiotika" to Ingr("Probiotika", r("probiot|lactobac|bifido|milchsäurebakt|saccharomyces"), 0, "Probiotika können in den ersten 1–2 Wochen Blähungen machen; danach zeigt sich, ob sie helfen."),
        "flohsamen" to Ingr("Flohsamen / Ballaststoffe", r("flohsamen|psyllium|inulin|ballaststoff|akazienfaser"), 0, "Ballaststoffe regulieren den Stuhl, können anfangs Blähungen machen; viel trinken."),
        "q10" to Ingr("Coenzym Q10", r("q10|coenzym|ubiquin"), 0, "Q10 macht selten leichte Magenbeschwerden."),
        "ginkgo" to Ingr("Ginkgo", r("ginkgo|gingobeta|tebonin"), 0, "Ginkgo macht selten Magenbeschwerden; zusammen mit blutverdünnenden Mitteln ärztlich absprechen."),
        "carnitin" to Ingr("L-Carnitin", r("carnitin"), 1, "L-Carnitin kann in höherer Dosis Übelkeit, weichen Stuhl und Fischgeruch machen."),
        "selen" to Ingr("Selen", r("\\bselen"), 0, "Selen macht in üblicher Dosis kaum Beschwerden."),
        "bvit" to Ingr("B-Vitamine / Folsäure", r("folsäure|folat|vitamin b|biotin|cobalamin|niacin|riboflavin|thiamin"), 0, "B-Vitamine machen kaum Bauchbeschwerden; Urin kann gelb werden (harmlos)."),
        "kurkuma" to Ingr("Kurkuma", r("kurkuma|curcum"), 0, "Kurkuma kann den Magen reizen und den Stuhl etwas weicher machen."),
        "kollagen" to Ingr("Kollagen / Eiweiß", r("kollagen|collagen|protein|whey"), 0, "Eiweißpulver kann Blähungen machen; Whey enthält oft Laktose."),
        "suessstoff" to Ingr("Zuckeraustausch (Sorbit, Xylit …)", r("sorbit|xylit|maltit|mannit|isomalt|erythrit"), 1, "Zuckeralkohole (z. B. in Kautabletten und Brausetabletten) können Blähungen und Durchfall machen."),
    )

    /** Typische Wörter, an denen die App ein Nahrungsergänzungsmittel erkennt. */
    private val SUPP_RX = r("vitamin|magnesium|zink|eisen|calcium|kalzium|omega|fischöl|q10|coenzym|ginkgo|gingobeta|orthomol|doppelherz|centrum|abtei|" +
        "probiot|flohsamen|selen|folsäure|biotin|multivit|kurkuma|carnitin|kollagen|ballaststoff|inulin|nahrungserg|kapseln?\\s+mit|d3\\b")

    fun looksLikeSupp(name: String) = name.isNotBlank() && SUPP_RX.containsMatchIn(name)

    /** Inhaltsstoffe aus einem Text (Name, Zutatenliste von der Packung oder aus Open Food Facts). */
    fun detect(text: String): List<String> = INGR.filter { it.value.rx.containsMatchIn(text) }.keys.toList()

    fun find(p: Profile, name: String) = p.supps.firstOrNull { it.name.equals(name.trim(), true) }
    fun isSupp(p: Profile, name: String) = find(p, name) != null

    /** Ergänzung speichern oder ersetzen (Schlüssel: Name). */
    fun upsert(p: Profile, s: Supp) = p.copy(supps = p.supps.filterNot { it.name.equals(s.name, true) } + s)
    fun remove(p: Profile, name: String) = p.copy(supps = p.supps.filterNot { it.name.equals(name, true) })

    const val PAUSE_DAYS = 14
    private fun Long.day() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Pausiert am Tag [d]? */
    fun paused(s: Supp, d: LocalDate = LocalDate.now()) = s.pauseFrom?.let { val f = it.day(); !d.isBefore(f) && d.isBefore(f.plusDays(PAUSE_DAYS.toLong())) } ?: false
    fun pauseDay(s: Supp, d: LocalDate = LocalDate.now()) = s.pauseFrom?.let { java.time.temporal.ChronoUnit.DAYS.between(it.day(), d).toInt() + 1 }

    /** "2025-12" → "12/2025". */
    fun sinceLabel(s: String) = Regex("(\\d{4})-(\\d{1,2})").matchEntire(s)?.let { "%02d/%s".format(it.groupValues[2].toInt(), it.groupValues[1]) } ?: s
    /** Eingabe "12.2025", "12/25", "2025-12" → "2025-12"; null wenn unlesbar. */
    fun parseSince(t: String): String? {
        val s = t.trim(); if (s.isEmpty()) return ""
        Regex("(\\d{4})-(\\d{1,2})").matchEntire(s)?.let { return "%s-%02d".format(it.groupValues[1], it.groupValues[2].toInt()) }
        Regex("(\\d{1,2})\\s*[./]\\s*(\\d{2,4})").matchEntire(s)?.let { m ->
            val mo = m.groupValues[1].toInt(); var y = m.groupValues[2].toInt(); if (y < 100) y += 2000
            if (mo in 1..12 && y in 1990..2100) return "%d-%02d".format(y, mo)
        }
        Regex("(\\d{4})").matchEntire(s)?.let { return it.value }
        return null
    }

    /** Menge aus einem Dosis-Text: Zahl und Einheit, z. B. "400 mg", "2 Kapseln" → (400.0, "mg"). */
    fun amountOf(dose: String): Pair<Double, String>? {
        val m = Regex("(\\d+(?:[.,]\\d+)?)\\s*(mg|µg|mcg|g|ml|i\\.?e\\.?|kapsel\\w*|tabl\\w*|stück|portion\\w*|beutel\\w*|tropfen|messlöffel\\w*)?", RegexOption.IGNORE_CASE).find(dose) ?: return null
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val u = m.groupValues[2].lowercase().let { when {
            it.startsWith("kapsel") -> "Kapseln"; it.startsWith("tabl") -> "Tabletten"; it.startsWith("portion") -> "Portionen"
            it.startsWith("beutel") -> "Beutel"; it.startsWith("messl") -> "Messlöffel"; it == "mcg" -> "µg"; it.startsWith("i") -> "I.E."; it.isEmpty() -> "Stück"; else -> it } }
        return v to u
    }

    // ---------- Auswertung ----------

    /** Kennzahlen einer Gruppe von Tagen: Tage mit Stuhl-Einträgen, auffällige Stuhlgänge, Bristol im Schnitt, Bauchschmerz im Schnitt. */
    data class Stat(val days: Int, val stools: Int, val bad: Double?, val bristol: Double?, val pain: Double?)
    data class Cmp(val label: String, val aName: String, val a: Stat, val bName: String, val b: Stat) {
        val ok get() = a.days >= 3 && b.days >= 3
    }
    data class Result(val supp: Supp, val taken30: Int, val first: LocalDate?, val withWithout: Cmp?, val beforeAfter: Cmp?, val pause: Cmp?,
                      val doses: List<Pair<String, Stat>>, val hints: List<String>, val note: String?)

    fun stat(days: Set<LocalDate>, stools: List<Stool>): Stat {
        val s = stools.filter { it.ts.day() in days }
        val withStool = s.map { it.ts.day() }.toSet().size
        return Stat(withStool, s.size, s.takeIf { it.isNotEmpty() }?.let { l -> l.count { it.bad }.toDouble() / l.size },
            s.takeIf { it.isNotEmpty() }?.map { (it.bristol + (it.bristolEnd ?: it.bristol)) / 2.0 }?.average(), s.takeIf { it.isNotEmpty() }?.map { it.pain.toDouble() }?.average())
    }

    /**
     * Wertet eine Ergänzung aus. [stools] ohne Infekttage, [logged] = Tage mit irgendeinem Eintrag (nur dort ist „ohne“ glaubwürdig).
     */
    fun analyze(s: Supp, meds: List<Med>, stools: List<Stool>, logged: Set<LocalDate>, today: LocalDate = LocalDate.now()): Result {
        val mine = meds.filter { it.name.trim().equals(s.name.trim(), true) }
        val taken = mine.map { it.ts.day() }.toSet()
        val first = taken.minOrNull()
        val taken30 = taken.count { !it.isBefore(today.minusDays(29)) }
        val pauseDays = s.pauseFrom?.let { p -> val f = p.day(); (0 until PAUSE_DAYS).map { f.plusDays(it.toLong()) }.filter { !it.isAfter(today) }.toSet() } ?: emptySet()

        // Tage mit gegen ohne (ab der ersten Einnahme, ohne Test-Pause)
        val ww = first?.let { f ->
            val span = logged.filter { !it.isBefore(f) && !it.isAfter(today) && it !in pauseDays }.toSet()
            val without = span - taken
            Cmp("Tage mit und ohne Einnahme", "mit", stat(span intersect taken, stools), "ohne", stat(without, stools)).takeIf { it.ok }
        }
        // Vorher/nachher: je bis zu 14 erfasste Tage vor und ab der ersten Einnahme
        val ba = first?.let { f ->
            val before = logged.filter { it.isBefore(f) && !it.isBefore(f.minusDays(28)) }.sortedDescending().take(14).toSet()
            val after = logged.filter { !it.isBefore(f) && it.isBefore(f.plusDays(28)) }.sorted().take(14).toSet()
            Cmp("Vor und nach dem Beginn", "vorher", stat(before, stools), "nachher", stat(after, stools)).takeIf { it.ok }
        }
        // Test-Pause gegen die 14 Tage davor
        val pa = s.pauseFrom?.let { p ->
            val f = p.day()
            val before = logged.filter { it.isBefore(f) && !it.isBefore(f.minusDays(14)) && it in taken }.toSet()
            Cmp("Test-Pause", "mit Einnahme", stat(before, stools), "in der Pause", stat(pauseDays intersect logged, stools)).takeIf { it.a.days >= 3 && it.b.days >= 3 }
        }
        // Mengen vergleichen, wenn sie sich unterscheiden
        val byAmount = mine.mapNotNull { m -> amountOf(m.dose)?.let { (v, u) -> "${if (v % 1.0 == 0.0) v.toInt().toString() else v.toString().replace('.', ',')} $u" to m.ts.day() } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
        val doses = if (byAmount.size >= 2) byAmount.map { (k, d) -> k to stat(d, stools) }.filter { it.second.days >= 3 }.takeIf { it.size >= 2 } ?: emptyList() else emptyList()

        val ingr = s.ingr.ifEmpty { detect(s.name) }
        val hints = ingr.mapNotNull { INGR[it]?.hint }
        // Passt die bekannte Wirkung zu den eigenen Daten? (Bristol im Schnitt deutlich verschoben)
        val dir = ingr.mapNotNull { INGR[it]?.dir }.filter { it != 0 }.distinct().singleOrNull()
        val cmp = listOfNotNull(pa?.let { Triple(it.a, it.b, true) }, ba?.let { Triple(it.b, it.a, false) }, ww?.let { Triple(it.a, it.b, false) }).firstOrNull()
        val note = if (dir != null && cmp != null) {
            val on = cmp.first.bristol; val off = cmp.second.bristol
            if (on != null && off != null) {
                val d = on - off
                when {
                    dir > 0 && d >= 0.7 -> "Passt zu deinen Daten: Mit Einnahme ist dein Stuhl im Schnitt weicher (Bristol %.1f statt %.1f).".format(on, off).replace('.', ',')
                    dir < 0 && d <= -0.7 -> "Passt zu deinen Daten: Mit Einnahme ist dein Stuhl im Schnitt fester (Bristol %.1f statt %.1f).".format(on, off).replace('.', ',')
                    else -> null
                }
            } else null
        } else null
        return Result(s, taken30, first, ww, ba, pa, doses, hints, note)
    }

    // ---------- Speichern ----------
    fun toJson(l: List<Supp>) = JSONArray(l.map { s -> JSONObject().put("name", s.name).put("ingr", JSONArray(s.ingr)).put("since", s.since).put("amount", s.amount)
        .apply { s.pauseFrom?.let { put("pauseFrom", it) } } })
    fun fromJson(a: JSONArray?): List<Supp> = a?.let { (0 until it.length()).mapNotNull { i -> it.optJSONObject(i) }.map { o ->
        Supp(o.optString("name"), o.optJSONArray("ingr")?.let { x -> (0 until x.length()).map { x.optString(it) } } ?: emptyList(),
            o.optString("since"), o.optString("amount"), if (o.has("pauseFrom")) o.optLong("pauseFrom") else null)
    }.filter { it.name.isNotBlank() } } ?: emptyList()
}
