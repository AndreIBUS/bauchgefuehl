package de.bauchgefuehl.app.data

import de.bauchgefuehl.app.logic.Analysis
import org.json.JSONArray
import org.json.JSONObject

/** Eigene Frage fürs Arztgespräch; [on] = kommt in den nächsten Bericht. */
data class DocQuestion(val text: String, val on: Boolean = true)

object Questions {
    /** Allgemeine Vorschläge, die fast immer passen. */
    val GENERAL = listOf(
        "Welche Untersuchungen sind bei mir noch sinnvoll?",
        "Was kann ich bei akuten Bauchschmerzen oder Durchfall nehmen?",
        "Kommt eine Ernährungsberatung für mich infrage?",
        "Können meine Medikamente die Beschwerden verstärken?",
        "Würde Bauchhypnose oder psychologische Unterstützung helfen?",
        "Wann soll ich wiederkommen, und bei welchen Anzeichen früher?",
    )

    /** Vorschläge passend zum Tagebuch (höchstens einige). */
    fun suggestions(a: Analysis): List<String> {
        val p = a.profile; val out = mutableListOf<String>()
        if (a.stools.any { "blut" in it.flags }) out += "Ich hatte Blut im Stuhl – was muss abgeklärt werden?"
        if ("zoel" !in p.done && "zoeliakie" !in p.dx) out += "Sollte ich auf Zöliakie getestet werden?"
        if (p.sub in listOf("D", "M") && "calpro" !in p.done) out += "Ist ein Calprotectin-Test im Stuhl sinnvoll?"
        if ("infekt" in p.start || "reise" in p.start) out += "Kann mein Reizdarm nach einem Infekt entstanden sein, und was hilft dann?"
        if (("infekt" in p.start || "reise" in p.start) && "erreger" !in p.done) out += "Sollte mein Stuhl auf Erreger und Parasiten untersucht werden?"
        if ("antibio" in p.start) out += "Die Beschwerden begannen nach Antibiotika – kann die Darmflora die Ursache sein?"
        if (p.tried.isNotEmpty() && p.tried.none { it.res == "gut" }) out += "Bisher hat nichts richtig geholfen – welche Behandlung käme als Nächstes infrage?"
        val calc = de.bauchgefuehl.app.logic.Subtype.of(a.stools)
        if (calc != null && p.sub.isNotEmpty() && calc.sub != p.sub && calc.sub != "U") out += "Mein Tagebuch passt eher zu ${calc.label} – ändert das die Behandlung?"
        if ((p.age ?: 0) >= 50 && "spiegel" !in p.done) out += "Ist eine Darmspiegelung (Vorsorge) bei mir fällig?"
        a.mealMedStats.forEach { (mm, e) ->
            if (e.coverage != null && e.coverage < 0.85 || (e.badUnder.r ?: 0.0) > 0.4 || (e.badOk.r ?: 0.0) > 0.4) out += "Passt meine Dosis von ${mm.name}, oder soll sie angepasst werden?"
        }
        if (a.stools.any { "fettig" in it.flags } && p.mealMeds.none { it.basis == "fett" }) out += "Mein Stuhl ist manchmal fettig – sollte die Bauchspeicheldrüse untersucht werden (Elastase)?"
        a.triggers.filter { it.hot && it.meals >= 3 }.take(2).forEach { out += "Soll ich ${K.TAGS[it.tag]} weglassen oder reduzieren?" }
        if (a.fodmapRows.any { it.high.r != null && it.low.r != null && it.high.r!! - it.low.r!! >= 0.15 }) out += "Ist eine begleitete Low-FODMAP-Ernährung für mich sinnvoll?"
        if (a.cycle.hasData && a.cycle.worseAround(a.cycleStats)) out += "Meine Beschwerden sind rund um die Periode stärker – könnte eine Endometriose dahinterstecken?"
        if ((a.moods.map { it.stress }.takeIf { it.size >= 3 }?.average() ?: 0.0) >= 6) out += "Wie hängen Stress und mein Bauch zusammen, und was hilft dagegen?"
        if (a.outing?.let { it.outDays >= 3 && it.visitsOut - it.visitsHome >= 0.5 } == true) out += "Was hilft gegen die Angst, unterwegs keine Toilette zu finden?"
        if (a.days.count { (it.spo2Min ?: 100.0) < 90.0 } >= 3) out += "Meine Uhr misst nachts niedrige Sauerstoffwerte – sollte ich das abklären lassen?"
        return out.distinct()
    }

    fun toJson(l: List<DocQuestion>) = JSONArray().apply { l.forEach { put(JSONObject().put("t", it.text).put("on", it.on)) } }
    fun fromJson(a: JSONArray?): List<DocQuestion> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { o -> o.optString("t").takeIf { it.isNotBlank() }?.let { DocQuestion(it, o.optBoolean("on", true)) } }
    }
}
