package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.PubMed

/** Passende PubMed-Themen zu den eigenen Daten: auffällige Auslöser, Medikamente, Stress, Sorge, Zyklus. */
object Literature {
    fun topics(a: Analysis): List<PubMed.Topic> {
        val out = mutableListOf<PubMed.Topic>()
        a.triggers.filter { it.hot }.take(3).forEach { t -> PubMed.TAG_TOPICS[t.tag]?.let { out += PubMed.Topic("tag-${t.tag}", K.TAGS[t.tag] ?: t.tag, it) } }
        a.medNames().forEach { n -> PubMed.medQuery(n)?.let { q -> if (out.none { it.query == q }) out += PubMed.Topic("med-$q", n, q) } }
        a.profile.mealMeds.forEach { mm -> PubMed.medQuery(mm.name)?.let { q -> if (out.none { it.query == q }) out += PubMed.Topic("mm-${mm.id}", mm.name, q) } }
        a.profile.mealMeds.firstOrNull { it.basis == "fett" }?.let { mm -> if (out.none { it.query.contains("pancrea") }) PubMed.medQuery("pankreatin")?.let { out += PubMed.Topic("enzym", mm.name, it) } }
        val m = a.mind
        if (m.headToGut.any { it.notable && it.factor != "Schlaf" } || a.life.any { it.label.startsWith("Stress hoch") && (it.rate.r ?: 0.0) - (a.badShare ?: 0.0) >= 0.15 })
            out += PubMed.Topic("stress", "Stress und Bauch", "psychological stress OR anxiety OR gut-brain axis")
        if (m.body.any { it.key in setOf("kreislauf", "schwindel", "schwitzen", "kaltschweiss", "herzrasen", "zittern") })
            out += PubMed.Topic("vegetativ", "Kreislauf, Schwitzen und Bauch", "autonomic nervous system OR heart rate variability OR vasovagal OR extraintestinal symptoms")
        if ((a.outing?.avgAnx ?: 0.0) >= 4 || (m.worryCheck?.n ?: 0) >= 3)
            out += PubMed.Topic("psycho", "Hypnose und Verhaltenstherapie", "gut-directed hypnotherapy OR cognitive behavioral therapy")
        if (a.cycle.hasData && a.cycle.worseAround(a.cycleStats)) out += PubMed.Topic("zyklus", "Zyklus und Periode", "menstrual cycle OR menstruation OR premenstrual")
        if (a.days.any { (it.exerciseMin ?: 0) > 0 } || a.life.any { it.label.contains("Schritte") }) out += PubMed.Topic("sport", "Bewegung", "physical activity OR exercise OR yoga")
        // Ohne Auffälligkeiten: die Grundlagen der Leitlinie.
        if (out.size < 2) {
            out += PubMed.Topic("fodmap", "Low-FODMAP-Ernährung", "FODMAP")
            out += PubMed.Topic("flohsamen", "Flohsamen und Ballaststoffe", "psyllium OR soluble fiber")
        }
        return out.distinctBy { it.key }.take(6)
    }
}
