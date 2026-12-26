package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Ein ausgefüllter Fragebogen: [kind] "sev" (Beschwerde-Check) oder "phq" (Stimmungs-Check), Antworten in [v]. */
data class Check(val ts: Long, val kind: String, val v: List<Int>)

/** Freiwillige Fragebögen fürs Arztgespräch, mit Quellenangabe. */
object Checks {
    const val DUE_DAYS = 28

    val SEV_Q = listOf(
        "Wie stark waren deine Bauchschmerzen in den letzten 10 Tagen?" to ("keine" to "sehr stark"),
        "An wie vielen der letzten 10 Tage hattest du Bauchschmerzen?" to ("0 Tage" to "10 Tage"),
        "Wie stark waren Blähbauch und Völlegefühl?" to ("keine" to "sehr stark"),
        "Wie unzufrieden bist du mit deinem Stuhlgang?" to ("zufrieden" to "sehr unzufrieden"),
        "Wie stark schränkt dich der Bauch im Alltag ein – Arbeit, Freizeit, Essen gehen?" to ("gar nicht" to "sehr stark"),
    )
    const val SEV_SRC = "Angelehnt an den IBS Severity Scoring System (IBS-SSS): Francis CY, Morris J, Whorwell PJ. Aliment Pharmacol Ther 1997;11:395–402. " +
        "Eigene Formulierung mit 0–10-Skalen, nicht der Originalbogen; Punkte 0–500, Grenzen 75 / 175 / 300 wie im Original nur zur Orientierung."

    val PHQ_Q = listOf(
        "Nervosität, Ängstlichkeit oder Anspannung",
        "Nicht in der Lage sein, Sorgen zu stoppen oder zu kontrollieren",
        "Wenig Interesse oder Freude an deinen Tätigkeiten",
        "Niedergeschlagenheit, Schwermut oder Hoffnungslosigkeit",
    )
    val PHQ_A = listOf("Überhaupt nicht", "An einzelnen Tagen", "An mehr als der Hälfte der Tage", "Beinahe jeden Tag")
    const val PHQ_SRC = "PHQ-4 (Gesundheitsfragebogen für Patienten, Kurzform): Kroenke K et al. Psychosomatics 2009;50:613–621; " +
        "deutsche Fassung: Löwe B et al. J Affect Disord 2010;122:86–95. Frei verwendbar; hier in Du-Form."
    const val ROME_SRC = "Rom-IV-Kriterien: Lacy BE et al. Bowel Disorders. Gastroenterology 2016;150:1393–1407. " +
        "S3-Leitlinie Reizdarmsyndrom (DGVS): Layer P et al. Z Gastroenterol 2021;59:1323–1415."

    fun sevScore(v: List<Int>) = v.sum() * 10
    fun sevLabel(s: Int) = when { s < 75 -> "kaum Beschwerden"; s < 175 -> "leicht"; s < 300 -> "mittel"; else -> "stark" }
    fun phqLabel(t: Int) = when { t <= 2 -> "unauffällig"; t <= 5 -> "leicht"; t <= 8 -> "mittel"; else -> "stark" }
    /** Angst- (erste zwei) oder Stimmungs-Teil (letzte zwei) ab 3 Punkten auffällig. */
    fun phqFlag(v: List<Int>) = v.size == 4 && (v[0] + v[1] >= 3 || v[2] + v[3] >= 3)

    fun text(c: Check): String = when (c.kind) {
        "sev" -> sevScore(c.v).let { "Beschwerde-Check ${it} von 500 (${sevLabel(it)})" }
        else -> c.v.sum().let { t -> "Stimmungs-Check (PHQ-4) $t von 12 (${phqLabel(t)})" + if (phqFlag(c.v)) ", Angst ${c.v[0] + c.v[1]}/6, Stimmung ${c.v[2] + c.v[3]}/6" else "" }
    }

    fun last(l: List<Check>, kind: String) = l.filter { it.kind == kind }.maxByOrNull { it.ts }
    fun due(l: List<Check>, kind: String, now: Long = System.currentTimeMillis()) =
        last(l, kind)?.let { now - it.ts >= DUE_DAYS * 86_400_000L } ?: false

    fun toJson(l: List<Check>) = JSONArray().apply { l.forEach { put(JSONObject().put("ts", it.ts).put("kind", it.kind).put("v", JSONArray(it.v))) } }
    fun fromJson(a: JSONArray?): List<Check> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { o -> val v = o.optJSONArray("v") ?: return@let null; Check(o.optLong("ts"), o.optString("kind"), (0 until v.length()).map { v.optInt(it) }) } }
}
