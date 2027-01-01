package de.bauchgefuehl.app.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Arztbericht als mehrseitiges PDF: Profil, Medikation, Warnzeichen, Kennzahlen, Grafiken, Auslöser,
 * FODMAP, Medikamente zur Mahlzeit, Lebensstil und ein Tagesprotokoll.
 */
class DoctorReport(allEntries: List<Entry>, allDays: List<HealthDay>, private val profile: Profile,
                   /** Zeitraum in Tagen bis heute; null = alles. */
                   private val periodDays: Int? = 90, private val name: String = "",
                   private val today: LocalDate = LocalDate.now(), private val version: String = "") {
    private val from: LocalDate? = periodDays?.let { today.minusDays(it.toLong() - 1) }
    private val entries = allEntries.filter { from == null || it.ts.localDate() >= from }
    private val days = allDays.filter { from == null || LocalDate.parse(it.date) >= from }
    val a = Analysis(entries, days, profile)
    private val dmy = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val dm = DateTimeFormatter.ofPattern("dd.MM.")

    /** Erster und letzter Tag des Berichts. */
    private val firstDay: LocalDate? = entries.filter { it !is Menses }.minOfOrNull { it.ts }?.localDate()
    val start: LocalDate get() = from?.let { f -> firstDay?.let { if (it > f) it else f } ?: f } ?: (firstDay ?: today)
    private val spanDays get() = java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt() + 1
    val end: LocalDate get() = today

    fun fileName() = "Bauchgefuehl-Arztbericht-${today}.pdf"

    fun blocks(): List<Block> {
        val b = mutableListOf<Block>()
        header(b)
        overview(b)
        if (a.firstTs == null) { b += TextBlock("Im gewählten Zeitraum gibt es noch keine Einträge.", before = 10f); return b }
        stool(b)
        course(b)
        triggers(b)
        fodmap(b)
        mealMeds(b)
        nutrition(b)
        urine(b)
        lifestyle(b)
        mindCycle(b)
        protocol(b)
        b += Gap(10f)
        b += TextBlock("Hinweis: Die Angaben stammen aus dem Tagebuch der Patientin / des Patienten (App „Bauchgefühl“). Zusammenhänge sind beobachtet und statistisch einfach ausgewertet (Anteil auffälliger Stuhlgänge 6–48 Std. nach einer Mahlzeit mit bzw. ohne Merkmal); sie ersetzen keine Diagnose. Warnzeichen-Prüfung regelbasiert nach S3-Leitlinie Reizdarmsyndrom (DGVS) und Rom-IV.", Pdf.small)
        return b
    }

    fun footer() = "Bauchgefühl · Verdauungstagebuch" + (name.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") + " · ${start.format(dmy)}–${end.format(dmy)}"

    // ---------- Kopf und Überblick ----------

    private fun header(b: MutableList<Block>) {
        b += Chart(64f) { c, r ->
            c.drawRoundRect(r, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pdf.PLUM })
            c.drawText("Verdauungstagebuch – Bericht für die ärztliche Sprechstunde", r.left + 14f, r.top + 25f, Pdf.paint(14f, true, Color.WHITE))
            val sub = (listOfNotNull(name.takeIf { it.isNotBlank() }, profile.born?.let { "Jg. $it" }).joinToString(", ").let { if (it.isEmpty()) "" else "$it  ·  " }) +
                "Zeitraum ${start.format(dmy)} bis ${end.format(dmy)} (${spanDays} Tage)  ·  erstellt am ${today.format(dmy)}"
            c.drawText(sub, r.left + 14f, r.top + 44f, Pdf.paint(9f, color = Color.rgb(0xF3, 0xDF, 0xE8)))
            c.drawRect(r.left, r.bottom - 4f, r.right, r.bottom, Paint().apply { color = Pdf.APRICOT })
        }
        b += Gap(8f)
    }

    private fun overview(b: MutableList<Block>) {
        val p = profile
        b += Heading("Auf einen Blick")
        if (a.firstTs != null) {
            val perDay = a.stools.size.toDouble() / max(1, spanDays)
            val bad = a.badShare
            b += Tiles(listOf(
                Triple("${entries.filter { it !is Menses }.map { it.ts.localDate() }.distinct().size}", "Tage mit Einträgen", null),
                Triple(perDay.de(), "Stuhlgänge pro Tag", null),
                Triple(a.avgBristol?.de() ?: "–", "Bristol im Schnitt (4 = normal)", null),
                Triple(pct(bad), "auffällig (Bristol 1–2/6–7 oder Schmerz ≥ 5)", bad?.let { if (it >= 0.4) Pdf.BAD else if (it >= 0.2) Pdf.WARN else Pdf.GOOD }),
                Triple(a.stools.map { it.pain }.takeIf { it.isNotEmpty() }?.average()?.de() ?: "–", "Schmerz im Schnitt (0–10)", null),
            ))
        }
        if (a.firstTs != null) findings().takeIf { it.isNotEmpty() }?.let { b += BoxBlock("Kernaussagen aus dem Tagebuch", it, Pdf.PLUM) }
        questions(b)
        beliefs(b)
        // Profil als zweispaltige Tabelle
        val sx = mapOf("w" to "weiblich", "m" to "männlich", "d" to "divers")[p.sex]
        val weight = a.lastWeight
        val bmi = a.bmi
        val rows = listOfNotNull(
            "Person" to listOfNotNull(sx, p.age?.let { "$it Jahre" }, p.height?.let { "$it cm" }, weight?.let { "${it.de()} kg" }, bmi?.let { "BMI ${it.de(1)} (${de.bauchgefuehl.app.logic.Weight.bmiClass(it)})" }).joinToString(", ").ifEmpty { "keine Angaben" },
            a.weightChange?.takeIf { kotlin.math.abs(it.pct) >= 0.02 }?.let { c -> "Gewichtsverlauf" to "${c.from.de(1)} kg (${c.fromDate.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))}) → ${c.to.de(1)} kg (${c.toDate.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))}), ${if (c.pct > 0) "+" else "−"}${Math.round(kotlin.math.abs(c.pct) * 1000) / 10.0} %".replace('.', ',') + if (p.dieting) ", bewusst abgenommen" else "" },
            subtypeText(p.sub, de.bauchgefuehl.app.logic.Subtype.of(a.stools))?.let { "Reizdarm-Typ" to it },
            de.bauchgefuehl.app.data.History.startText(p)?.let { "Beschwerden seit" to it },
            de.bauchgefuehl.app.data.History.treatText(p.tried)?.let { "Bisherige Behandlungen" to it },
            (p.dx.map { K.DX[it] ?: it } + listOf(p.dxo).filter { it.isNotBlank() }).takeIf { it.isNotEmpty() }?.let { "Vorerkrankungen" to it.joinToString(", ") },
            "Bereits abgeklärt" to (p.done.map { K.DONE[it] ?: it }.joinToString(", ").ifEmpty { "nichts angegeben" }),
            p.fam.takeIf { it.isNotEmpty() }?.let { "Familie" to it.joinToString(", ") { k -> K.FAM[k] ?: k } },
            History.smokeText(p)?.let { "Rauchen" to it },
            a.bpValues.takeIf { it.isNotEmpty() }?.let { l -> "Blutdruck" to "Ø ${l.map { it.first }.average().roundToInt()}/${l.map { it.second }.average().roundToInt()} mmHg" +
                " (${l.size} ${if (l.size == 1) "Messung" else "Messungen"}" + (if (l.size > 1) ", ${l.minOf { it.first }}–${l.maxOf { it.first }} systolisch" else "") + ")" },
            a.glucoseValues.takeIf { it.isNotEmpty() }?.let { l -> "Blutzucker" to "Ø ${l.average().roundToInt()} mg/dl, höchster ${l.max().roundToInt()} (${l.size} Werte)" },
            mapOf("wechsel" to "Wechseljahre, keine Periode mehr", "aus" to "keine Periode")[p.cycle]?.takeIf { p.sex != "m" }?.let { "Zyklus" to it },
            p.sym.takeIf { it.isNotEmpty() }?.let { "Aktuell bemerkt" to it.joinToString(", ") { k -> K.SYM[k] ?: k } },
            p.intol.takeIf { it.isNotBlank() }?.let { "Unverträglichkeiten" to it },
        )
        b += Heading("Profil")
        rows.forEachIndexed { i, (k, v) -> b += Row(listOf("**$k**", v), listOf(0.28f, 0.72f), zebra = i % 2 == 0) }
        Rome.of(a.stools, p.since)?.let { r ->
            b += Heading("Abgleich mit den Rom-IV-Kriterien", "Aus ${r.weeks} Wochen Tagebuch; ersetzt keine Diagnose. Quelle: ${Checks.ROME_SRC}")
            r.lines.forEach { l -> b += TextBlock((if (l.ok) "✓ " else "– ") + l.text, after = 1.5f) }
            b += TextBlock(if (r.fits) "**Das Tagebuch passt zu den Rom-IV-Kriterien.**" else "Das Tagebuch erfüllt die Rom-IV-Kriterien (noch) nicht vollständig.", after = 3f)
        }
        val inPeriod = p.checks.filter { a.firstTs.let { f -> f == null || it.ts >= f } }.sortedBy { it.ts }
        if (inPeriod.isNotEmpty()) {
            b += Heading("Fragebögen", listOfNotNull(Checks.SEV_SRC.takeIf { inPeriod.any { it.kind == "sev" } }, Checks.PHQ_SRC.takeIf { inPeriod.any { it.kind == "phq" } }).joinToString(" "))
            inPeriod.forEach { c -> b += TextBlock("${java.time.Instant.ofEpochMilli(c.ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) }}: ${Checks.text(c)}", bullet = "•", after = 1.5f) }
        }

        // Medikation
        b += Heading("Medikation", "Aus dem Medikationsplan und den Angaben im Profil; Einnahmen im Zeitraum laut Tagebuch.")
        val head = Row(listOf("Medikament", "Stärke", "Schema", "Hinweis", "eingetragen"), listOf(0.34f, 0.15f, 0.13f, 0.24f, 0.14f), header = true)
        val count = a.meds.groupBy { it.name.trim().lowercase() }.mapValues { it.value.size }
        fun taken(n: String) = count.entries.filter { (k, _) -> k == n.trim().lowercase() || k.startsWith(n.trim().lowercase().substringBefore(' ')) }.sumOf { it.value }
        val medRows = mutableListOf<List<String>>()
        p.plan.forEach { m -> medRows += listOf(m.name, m.strength, m.schema.ifBlank { if (m.kind.contains("Bedarf")) "bei Bedarf" else "" }, listOf(m.note, m.kind.takeIf { it != "regelmäßig" && m.schema.isNotBlank() }.orEmpty()).filter { it.isNotBlank() }.joinToString(", "), taken(m.name).takeIf { it > 0 }?.let { "$it×" } ?: "") }
        p.meds.split(',', ';').map { it.trim() }.filter { n -> n.isNotEmpty() && p.plan.none { pm -> pm.name.equals(n, true) || n.lowercase().startsWith(pm.name.lowercase().substringBefore(' ')) } }
            .forEach { n -> medRows += listOf(n, "", "", "Angabe im Profil", taken(n).takeIf { it > 0 }?.let { "$it×" } ?: "") }
        p.mealMeds.forEach { mm -> medRows += listOf(mm.name, mm.unitsPiece?.let { "${fmtInt(it)} E." } ?: "", "zur Mahlzeit", mm.summary(), a.meds.count { mm.matches(it) }.takeIf { it > 0 }?.let { "$it×" } ?: "") }
        // Sonstige im Tagebuch eingetragene Mittel (z. B. bei Bedarf)
        val known = medRows.map { it[0].lowercase() }
        a.meds.filter { it.mealId == null }.groupBy { it.name.trim().lowercase() }.filter { (k, _) -> known.none { kn -> kn == k || kn.startsWith(k.substringBefore(' ')) } }
            .forEach { (_, g) -> medRows += listOf(g.first().name, g.first().dose, "", g.first().kind, "${g.size}×") }
        // Nahrungsergänzung steht in einer eigenen Liste
        medRows.removeAll { Supplements.isSupp(p, it[0]) }
        if (medRows.isEmpty()) b += TextBlock("Keine Medikamente angegeben.")
        else { b += head; medRows.forEachIndexed { i, r -> b += Row(r, listOf(0.34f, 0.15f, 0.13f, 0.24f, 0.14f), zebra = i % 2 == 1, repeatHeader = head) } }
        a.medEffects().takeIf { it.isNotEmpty() }?.let { fx ->
            b += Gap(3f)
            fx.forEach { (n, t) -> b += TextBlock("**$n:** $t", Pdf.small, bullet = "•") }
        }
        if (a.supps.isNotEmpty()) {
            b += Heading("Nahrungsergänzung", "Präparate laut Angabe; Vergleich auffälliger Stuhlgänge, Stuhlform (Bristol) und Bauchschmerz an Tagen mit und ohne Einnahme bzw. vor/nach Beginn.")
            val w = listOf(0.3f, 0.16f, 0.12f, 0.14f, 0.28f)
            val sh = Row(listOf("Präparat", "Menge", "seit", "eingetragen", "enthält u. a."), w, header = true)
            b += sh
            a.supps.forEachIndexed { i, r -> b += Row(listOf(r.supp.name, r.supp.amount, Supplements.sinceLabel(r.supp.since),
                "${r.taken30} von 30 Tagen", r.supp.ingr.mapNotNull { Supplements.INGR[it]?.label }.joinToString(", ")), w, zebra = i % 2 == 1, repeatHeader = sh) }
            Supplements.totals(p).filterKeys { Supplements.INGR[it]?.limit != null }.takeIf { it.isNotEmpty() }?.let { t ->
                b += Gap(3f)
                b += TextBlock("**Tagesmenge aller Ergänzungen** (Richtwert EFSA u. a.): " + t.entries.joinToString("; ") { (k, v) -> val i = Supplements.INGR[k]!!
                    "${i.label} ${Supplements.fmt(v)} ${i.unit} (Richtwert ${Supplements.fmt(i.limit!!)} ${i.unit})" }, Pdf.small)
            }
            fun st(x: Supplements.Stat) = listOfNotNull(x.bad?.let { "${Math.round(it * 100)} % auffällig" }, x.bristol?.let { "Bristol %.1f".format(it) }, x.pain?.let { "Schmerz %.1f".format(it) }).joinToString(", ") + " (${x.days} Tage)"
            a.supps.forEach { r ->
                listOfNotNull(r.pause, r.beforeAfter, r.withWithout).forEach { c -> b += TextBlock("**${r.supp.name} – ${c.label}:** ${c.aName} ${st(c.a)}; ${c.bName} ${st(c.b)}", Pdf.small, bullet = "•") }
                r.note?.let { b += TextBlock("**${r.supp.name}:** $it", Pdf.small, bullet = "•") }
            }
        }

        // Warnzeichen
        b += Gap(8f)
        val flags = a.redFlags()
        val col = when (flags.maxOfOrNull { it.first }) { 2 -> Pdf.BAD; 1 -> Pdf.WARN; else -> Pdf.GOOD }
        b += BoxBlock("Warnzeichen und Hinweise (S3-Leitlinie Reizdarm, vereinfacht)", flags.map { (l, t) -> l to t.replace("Deine ", "Die ").replace(" deine ", " die ").replace(" dein ", " das ") }, col)
    }

    /** Eigene Fragen mit Kästchen zum Abhaken und Platz für Notizen; fehlt, wenn keine gewählt sind. */
    private fun questions(b: MutableList<Block>) {
        val q = profile.questions.filter { it.on }
        if (q.isEmpty()) return
        b += Heading("Meine Fragen für das Gespräch", "Von der Patientin / dem Patienten vorbereitet. Platz für kurze Notizen.")
        q.forEachIndexed { i, it -> b += QuestionBlock(i + 1, it.text) }
    }

    private fun beliefs(b: MutableList<Block>) {
        val l = profile.beliefs
        if (l.isEmpty()) return
        b += Heading("Eigene Erfahrungen – mit dem Tagebuch abgeglichen", "Was die Patientin / der Patient an sich beobachtet. Daneben, was die Einträge im Zeitraum zeigen (auffällige Stuhlgänge danach – bei Essen 2–24 Std., bei Schlaf und Stress am selben Tag – mit gegenüber ohne).")
        val w = listOf(0.42f, 0.58f)
        val head = Row(listOf("Erfahrung", "Laut Tagebuch"), w, header = true)
        b += head
        l.forEachIndexed { i, be ->
            val c = a.check(be)
            b += Row(listOf("„${be.text}“", c?.verdict ?: "nur notiert, nicht automatisch prüfbar"), w, zebra = i % 2 == 1, repeatHeader = head,
                colors = listOf(null, if (c?.level == 2) Pdf.BAD else Pdf.GRAY))
        }
    }

    /** Die wichtigsten Beobachtungen in wenigen Sätzen (Stufe wie bei den Warnzeichen). */
    fun findings(): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        if (a.stools.isNotEmpty()) {
            val hard = a.dist.take(2).sum(); val soft = a.dist.drop(5).sum(); val n = a.stools.size
            val form = when { soft > n * 0.25 && hard > n * 0.25 -> "wechselnd hart und weich"; soft > n * 0.25 -> "häufig weich bis flüssig (${pct(soft.toDouble() / n)})"; hard > n * 0.25 -> "häufig hart (${pct(hard.toDouble() / n)})"; else -> "überwiegend normal geformt" }
            out += (if ((a.badShare ?: 0.0) >= 0.4) 1 else 0) to "**${(n.toDouble() / max(1, spanDays)).de()} Stuhlgänge pro Tag**, $form; ${pct(a.badShare)} auffällig."
        }
        a.triggers.filter { it.hot && it.meals >= 3 }.take(4).takeIf { it.isNotEmpty() }?.let { l ->
            out += 1 to "**Mögliche Auslöser:** " + l.joinToString(", ") { "${K.TAGS[it.tag]} (${pct(it.with.r)} statt ${pct(it.without.r)} auffällig)" } + "."
        }
        a.fodmapRows.filter { it.high.r != null && it.low.r != null && it.high.r!! - it.low.r!! >= 0.15 && it.meals >= 3 }.takeIf { it.isNotEmpty() }?.let { l ->
            out += 1 to "**FODMAP:** mehr Beschwerden nach größeren Mengen " + l.joinToString(", ") { it.group.label } + "."
        }
        val re = Reintro.latest(profile.reintro)
        Reintro.TESTS.mapNotNull { t -> re[t.key]?.let { t to it } }.takeIf { it.isNotEmpty() }?.let { l ->
            out += 0 to "**Wiedereinführung:** " + l.joinToString("; ") { (t, c) -> "${t.title}: ${Reintro.result(c).substringBefore('.')}" } + "."
        }
        a.mealMedStats.forEach { (mm, e) ->
            if (e.coverage != null && e.coverage < 0.85) out += 1 to "**${mm.name}:** im Schnitt nur ${pct(e.coverage)} der rechnerischen Menge eingenommen (${e.under} von ${e.logged} Mahlzeiten zu wenig)" + (if (e.badUnder.r != null && e.badOk.r != null && e.badUnder.r!! - e.badOk.r!! >= 0.15) "; danach öfter Beschwerden (${pct(e.badUnder.r)} statt ${pct(e.badOk.r)})." else ".")
        }
        if (profile.sex == "w" && profile.cycleOn && a.cycle.hasData && a.cycle.worseAround(a.cycleStats)) out += 1 to "**Zyklus:** Beschwerden rund um die Periode deutlich stärker."
        a.life.filter { a.badShare != null && it.rate.r != null && it.rate.r!! - a.badShare >= 0.15 && it.n >= 3 }.take(3).takeIf { it.isNotEmpty() }?.let { l ->
            out += 0 to "**Alltag:** mehr auffällige Stuhlgänge – " + l.joinToString("; ") { "${it.label}: ${pct(it.rate.r)}" } + " (sonst ${pct(a.badShare)})."
        }
        if (a.practices.isNotEmpty()) out += 0 to "**Übungen für Bauch und Kopf:** ${a.practices.size}× (Ø ${a.practices.map { it.minutes }.average().roundToInt()} Min.)" +
            (a.practiceDelta?.let { (b, af) -> ", Unruhe im Bauch Ø ${b.de()} → ${af.de()}" } ?: "") + "."
        a.dayKinds.takeIf { it.size >= 2 && it.any { r -> r.kind == "verreist" || r.kind == "zuhause" || r.kind == "frei" } }?.let { l ->
            out += 0 to "**Arbeit, Freizeit, Urlaub:** " + l.joinToString("; ") { "${de.bauchgefuehl.app.data.DayKind.LABEL[it.kind]} ${it.perDay.de()} Gänge/Tag, ${pct(it.rate.r)} auffällig" + (it.stress?.let { s -> ", Stress Ø ${s.de()}" } ?: "") } + "."
        }
        a.spotCounts.takeIf { it.isNotEmpty() }?.let { l -> out += 0 to "**Schmerzort:** " + l.take(3).joinToString(", ") { (k, n) -> "${K.SPOTS[k] ?: k} (${n}×)" } + "." }
        a.factorRows.filter { a.factorHot(it) }.take(3).takeIf { it.isNotEmpty() }?.let { l ->
            out += 0 to "**Eigene Beobachtungen:** mehr Beschwerden nach " + l.joinToString("; ") { "${it.name}: ${pct(it.rate.r)} auffällig" + (it.pain?.let { p -> ", Schmerz Ø ${p.de()}" } ?: "") } + " (sonst ${pct(a.badShare)}" + (a.painAvg?.let { ", Schmerz Ø ${it.de()}" } ?: "") + ")."
        }
        a.outing?.takeIf { it.outDays >= 3 && it.visitsOut - it.visitsHome >= 0.5 }?.let { o -> out += 0 to "**Erwartungsangst:** an Tagen mit Terminen ${o.visitsOut.de()} statt ${o.visitsHome.de()} Toilettengänge." }
        a.mind.omens?.let { out += 1 to "**Vorboten:** $it." }
        return out
    }

    private fun MealMed.summary(): String = when {
        basis == "keine" -> "jede Mahlzeit"
        unitsPerG != null -> "${fmtInt(unitsPerG.toLong())} E. je ${b.noun}"
        perPiece != null -> "1 $form je ${perPiece!!.de()} ${b.noun}"
        else -> b.label
    }

    private fun fmtInt(n: Long) = "%,d".format(Locale.GERMANY, n)

    // ---------- Stuhlgang ----------

    private fun stool(b: MutableList<Block>) {
        b += Heading("Stuhlgang", "${a.stools.size} Stuhlgänge" + (if (a.attempts.isNotEmpty()) ", dazu ${a.attempts.size} Toilettengänge ohne Erfolg" else "") + ". Bristol-Stuhlformen-Skala: 1–2 hart, 3–5 normal, 6–7 weich bis flüssig.")
        b += Chart(118f) { c, r -> bristolChart(c, r) }
        val facts = mutableListOf<String>()
        a.stools.count { "blut" in it.flags }.takeIf { it > 0 }?.let { facts += "**Blut im Stuhl** notiert: $it-mal" }
        K.SFLAGS.filterKeys { it != "ohne" && it != "blut" }.forEach { (k, l) -> a.stools.count { k in it.flags }.takeIf { it > 0 }?.let { facts += "$l: $it-mal" } }
        a.mixed?.let { m -> facts += "**Wechselnde Form** während des Stuhlgangs: ${m.n}-mal (${pct(m.share)}), meist ${m.top.joinToString(", ") { "${it.first} (${it.second}×)" }}; erst fest, dann weich/flüssig ${m.firmToLoose}-mal" + (if (m.hardToLiquid > 0) ", davon erst hart ${m.hardToLiquid}-mal" else "") + ". In der Verteilung oben zählt die Form am Anfang." }
        val urgent = a.stools.count { it.urgency >= 7 }
        if (a.stools.isNotEmpty()) facts += "Starker Drang (≥ 7/10): $urgent von ${a.stools.size} (${pct(urgent.toDouble() / a.stools.size)})"
        a.stools.map { it.bloating }.takeIf { it.isNotEmpty() }?.average()?.let { facts += "Blähungen im Schnitt ${it.de()}/10" }
        a.odor?.let { facts += it.text() }
        a.moreText()?.let { facts += "Optionale Angaben: $it" }
        a.windBefore?.let { (b, o) -> facts += "Vorher vermehrt Winde: bei ${pct(b.r)} der auffälligen, ${pct(o.r)} der übrigen Stuhlgänge" }
        val night = a.stools.count { java.time.Instant.ofEpochMilli(it.ts).atZone(java.time.ZoneId.systemDefault()).hour < 5 }
        if (night > 0) facts += "Nachts (0–5 Uhr): $night-mal"
        a.avgDuration?.let { facts += "Bis wieder Ruhe im Bauch: im Schnitt ${it.roundToInt()} Min." + (a.calmUrgent?.let { u -> " (nach starkem Drang ${u.roundToInt()} Min.)" } ?: "") }
        facts.forEach { b += TextBlock(it, bullet = "•", after = 1.5f) }
    }

    private fun bristolChart(c: Canvas, r: RectF) {
        val n = a.dist; val maxN = max(1, n.maxOrNull() ?: 1)
        val left = r.left + 4f; val bottom = r.bottom - 26f; val top = r.top + 12f
        val bw = (r.width() - 8f) / 7f
        val names = listOf("harte Klumpen", "klumpig, hart", "rissig", "glatt, weich", "weiche Stücke", "breiig", "flüssig")
        n.forEachIndexed { i, v ->
            val col = when (i + 1) { 1, 2 -> Pdf.WARN; 6, 7 -> Pdf.BAD; else -> Pdf.GOOD }
            val h = (bottom - top) * v / maxN
            val x = left + i * bw
            c.drawRoundRect(RectF(x + 8f, bottom - h, x + bw - 8f, bottom), 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            val lab = "$v"; val lp = Pdf.paint(8.5f, true)
            c.drawText(lab, x + bw / 2 - lp.measureText(lab) / 2, bottom - h - 3f, lp)
            val t = "Typ ${i + 1}"; val tp = Pdf.paint(8.5f, true)
            c.drawText(t, x + bw / 2 - tp.measureText(t) / 2, bottom + 11f, tp)
            val sp = Pdf.paint(7f, color = Pdf.GRAY)
            c.drawText(names[i], x + bw / 2 - sp.measureText(names[i]) / 2, bottom + 21f, sp)
        }
        c.drawLine(r.left, bottom, r.right, bottom, Paint().apply { color = Pdf.LINE })
    }

    // ---------- Verlauf ----------

    private val chartDays: List<LocalDate> get() {
        val s = maxOf(start, today.minusDays(89)); val out = mutableListOf<LocalDate>()
        var d = s; while (!d.isAfter(end)) { out += d; d = d.plusDays(1) }
        return out
    }

    private fun course(b: MutableList<Block>) {
        val ds = chartDays
        b += Heading("Verlauf", "Tag für Tag" + (if (ds.size < a.dayCount) " (letzte ${ds.size} Tage)" else "") + ". Balken: Stuhlgänge nach Form; Linien: stärkster Schmerz, Stimmung und Stress (0–10).")
        b += Chart(150f) { c, r -> courseChart(c, r, ds) }
        b += Chart(16f) { c, r ->
            var x = r.left
            fun key(col: Int, t: String, line: Boolean = false) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 1.6f }
                if (line) c.drawLine(x, r.top + 7f, x + 12f, r.top + 7f, p) else c.drawRect(x, r.top + 3f, x + 9f, r.top + 11f, p)
                val tp = Pdf.paint(7.5f, color = Pdf.GRAY); c.drawText(t, x + 15f, r.top + 10f, tp); x += 15f + tp.measureText(t) + 12f
            }
            key(Pdf.WARN, "hart (1–2)"); key(Pdf.GOOD, "normal (3–5)"); key(Pdf.BAD, "weich/flüssig (6–7)"); key(Pdf.LINE, "ohne Erfolg")
            key(Pdf.PLUM, "Schmerz", true); key(Color.rgb(0x3A, 0x7C, 0xC4), "Stimmung", true); key(Pdf.GRAY, "Stress", true)
        }
    }

    private fun courseChart(c: Canvas, r: RectF, ds: List<LocalDate>) {
        val plotL = r.left + 20f; val plotR = r.right - 20f; val top = r.top + 6f; val bottom = r.bottom - 16f
        val n = ds.size; val step = (plotR - plotL) / n
        val byDay = a.stools.groupBy { it.ts.localDate() }; val emptyDay = a.attempts.groupBy { it.ts.localDate() }
        val maxCount = max(3, ds.maxOf { (byDay[it]?.size ?: 0) + (emptyDay[it]?.size ?: 0) })
        val grid = Paint().apply { color = Pdf.LINE; strokeWidth = 0.4f }
        val ax = Pdf.paint(7f, color = Pdf.GRAY)
        // Gitter: links Anzahl, rechts 0–10
        for (k in 0..maxCount) { val y = bottom - (bottom - top) * k / maxCount; if (k % max(1, maxCount / 4) == 0) { c.drawLine(plotL, y, plotR, y, grid); c.drawText("$k", r.left + 4f, y + 3f, ax) } }
        listOf(0, 5, 10).forEach { v -> val y = bottom - (bottom - top) * v / 10f; c.drawText("$v", plotR + 5f, y + 3f, ax) }
        // Krankheitstage schraffiert
        ds.forEachIndexed { i, d -> if (d in a.sickDays) c.drawRect(plotL + i * step, top, plotL + (i + 1) * step, bottom, Paint().apply { color = Color.argb(25, 200, 60, 60) }) }
        ds.forEachIndexed { i, d ->
            val x = plotL + i * step; var y = bottom
            val seg = (bottom - top) / maxCount
            val list = (byDay[d] ?: emptyList()).sortedBy { it.bMax }
            fun seg(col: Int) { c.drawRect(x + step * 0.15f, y - seg + 0.6f, x + step * 0.85f, y, Paint().apply { color = col }); y -= seg }
            list.forEach { s -> seg(when { s.bMax >= 6 -> Pdf.BAD; s.bMin <= 2 -> Pdf.WARN; else -> Pdf.GOOD }) }
            repeat(emptyDay[d]?.size ?: 0) { seg(Pdf.LINE) }
            // Datumsbeschriftung: Montag bzw. jeder 7. Tag
            val label = n <= 21 || d.dayOfWeek == java.time.DayOfWeek.MONDAY
            if (label && (n <= 21 || i < n - 2)) c.drawText(d.format(dm), x + step / 2 - ax.measureText(d.format(dm)) / 2, bottom + 10f, ax)
        }
        fun line(col: Int, values: List<Double?>, dash: Boolean = false) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 1.4f; style = Paint.Style.STROKE; if (dash) pathEffect = DashPathEffect(floatArrayOf(3f, 2f), 0f) }
            val path = Path(); var open = false
            values.forEachIndexed { i, v ->
                if (v == null) { open = false; return@forEachIndexed }
                val x = plotL + (i + 0.5f) * step; val y = bottom - (bottom - top) * (v / 10.0).toFloat()
                if (open) path.lineTo(x, y) else path.moveTo(x, y); open = true
                c.drawCircle(x, y, 1.3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            }
            c.drawPath(path, p)
        }
        val moodBy = a.moods.groupBy { it.ts.localDate() }
        line(Color.rgb(0x3A, 0x7C, 0xC4), ds.map { d -> moodBy[d]?.map { it.mood.toDouble() }?.average() })
        line(Pdf.GRAY, ds.map { d -> moodBy[d]?.map { it.stress.toDouble() }?.average() }, dash = true)
        line(Pdf.PLUM, ds.map { d -> byDay[d]?.maxOf { it.pain }?.toDouble() })
        c.drawLine(plotL, bottom, plotR, bottom, Paint().apply { color = Pdf.GRAY; strokeWidth = 0.6f })
    }

    // ---------- Auslöser ----------

    private fun triggers(b: MutableList<Block>) {
        val t = a.triggers.filter { it.meals >= 2 }
        b += Heading("Mögliche Auslöser", "Anteil auffälliger Stuhlgänge 6–48 Std. nach Mahlzeiten mit dem Merkmal gegenüber ohne. Infekt-Tage sind ausgenommen. Ab 15 Prozentpunkten Unterschied hervorgehoben.")
        if (t.isEmpty()) { b += TextBlock("Noch zu wenige Mahlzeiten mit Auslösern eingetragen."); return }
        b += Chart(18f * t.take(10).size + 18f) { c, r -> pairChart(c, r, t.take(10).map { Quad(K.TAGS[it.tag] ?: it.tag, it.with.r, it.without.r, it.hot) to it.meals }) }
    }

    private data class Quad<A, B, C>(val label: A, val with: B, val without: C, val hot: Boolean)

    /** Zwei Balken je Zeile: mit (Farbe) und ohne (grau), 0–100 %. */
    private fun pairChart(c: Canvas, r: RectF, rows: List<Pair<Quad<String, Double?, Double?>, Int>>) {
        run { val kp = Pdf.paint(7f, color = Pdf.GRAY); var x = r.left
            c.drawRect(x, r.top + 1f, x + 8f, r.top + 6f, Paint().apply { color = Pdf.APRICOT }); c.drawText("mit", x + 11f, r.top + 7f, kp); x += 30f
            c.drawRect(x, r.top + 1f, x + 8f, r.top + 6f, Paint().apply { color = Color.rgb(0xBB, 0xB2, 0xB8) }); c.drawText("ohne", x + 11f, r.top + 7f, kp) }
        val labelW = 150f; val x0 = r.left + labelW; val x1 = r.right - 100f
        val ax = Pdf.paint(7f, color = Pdf.GRAY)
        listOf(0, 25, 50, 75, 100).forEach { v ->
            val x = x0 + (x1 - x0) * v / 100f
            c.drawLine(x, r.top + 10f, x, r.bottom, Paint().apply { color = Pdf.LINE; strokeWidth = 0.4f })
            c.drawText("$v %", x - ax.measureText("$v %") / 2, r.top + 7f, ax)
        }
        rows.forEachIndexed { i, (q, meals) ->
            val y = r.top + 14f + i * 18f
            c.drawText(q.label, r.left, y + 10f, Pdf.paint(8.5f, q.hot, if (q.hot) Pdf.BAD else Pdf.TEXT))
            q.with?.let { c.drawRect(x0, y + 2f, x0 + (x1 - x0) * it.toFloat(), y + 7.5f, Paint().apply { color = if (q.hot) Pdf.BAD else Pdf.APRICOT }) }
            q.without?.let { c.drawRect(x0, y + 8f, x0 + (x1 - x0) * it.toFloat(), y + 12.5f, Paint().apply { color = Color.rgb(0xBB, 0xB2, 0xB8) }) }
            val vp = Pdf.paint(8f, true); val v = "${pct(q.with)} / ${pct(q.without)}"
            c.drawText(v, x1 + 14f, y + 10f, vp)
            c.drawText("  $meals Mahlz.", x1 + 14f + vp.measureText(v), y + 10f, ax)
        }
    }

    // ---------- FODMAP ----------

    private fun fodmap(b: MutableList<Block>) {
        val rows = a.fodmapRows
        val re = Reintro.latest(profile.reintro)
        if (rows.isEmpty() && re.isEmpty()) return
        b += Heading("FODMAP", "Nach Menge geschätzt aus den eingetragenen Lebensmitteln (Schwellen nach veröffentlichten Portionsangaben, vereinfacht).")
        if (rows.isNotEmpty()) {
            b += Chart(18f * rows.size + 18f) { c, r -> pairChart(c, r, rows.map { Quad(it.group.label + " (viel: ${it.redMeals})", it.high.r, it.low.r, it.high.r != null && it.low.r != null && it.high.r!! - it.low.r!! >= 0.15) to it.meals }) }
            b += TextBlock("Farbig: Mahlzeiten mit mittlerer/großer Menge, grau: kleine oder keine Menge.", Pdf.small)
        }
        if (re.isNotEmpty()) {
            b += TextBlock("**Geführte Wiedereinführung** (eigene Bewertung, 3 steigende Portionen):", before = 6f)
            val head = Row(listOf("Gruppe", "Testlebensmittel", "Ergebnis"), listOf(0.22f, 0.25f, 0.53f), header = true)
            b += head
            var i = 0
            Reintro.TESTS.forEach { t -> re[t.key]?.let { ch -> b += Row(listOf(t.title, t.food, Reintro.result(ch)), listOf(0.22f, 0.25f, 0.53f), zebra = i++ % 2 == 1, repeatHeader = head) } }
        }
    }

    // ---------- Medikamente zur Mahlzeit ----------

    private fun mealMeds(b: MutableList<Block>) {
        if (a.mealMedStats.isEmpty()) return
        b += Heading("Medikamente zur Mahlzeit", "Empfehlung nach eingetragener Menge (z. B. Fett) und ärztlich festgelegter Dosis; Beschwerden 2–24 Std. danach.")
        val w = listOf(0.26f, 0.15f, 0.15f, 0.14f, 0.3f)
        val head = Row(listOf("Medikament", "Mahlzeiten mit Bedarf", "mit Einnahme", "Abdeckung", "auffällig danach: zu wenig / passend"), w, header = true)
        b += head
        a.mealMedStats.forEachIndexed { i, (mm, e) ->
            b += Row(listOf("**${mm.name}**\n${mm.summary()}", "${e.fatMeals}", "${e.logged} (${e.under} zu wenig)", pct(e.coverage), "${pct(e.badUnder.r)} / ${pct(e.badOk.r)}" + if (e.fattyUnder + e.fattyOk > 0) "\nFettstuhl: ${e.fattyUnder} / ${e.fattyOk}" else ""),
                w, zebra = i % 2 == 1, repeatHeader = head, colors = listOf(null, null, null, e.coverage?.let { if (it < 0.8) Pdf.BAD else null }, null))
        }
    }

    // ---------- Ernährung ----------

    private fun nutrition(b: MutableList<Block>) {
        val mDays = a.meals.filter { !it.id.startsWith("water-") && it.items.isNotEmpty() }.groupBy { it.ts.localDate() }
        val lines = mutableListOf<String>()
        if (mDays.size >= 3) {
            val ms = mDays.values.map { Macros.of(it.flatMap { m -> m.items }) }
            fun avg(f: (Macros) -> Double?) = ms.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()?.roundToInt()
            lines += "Im Schnitt pro Tag (${mDays.size} Tage): **${avg { it.kcal }} kcal**, Kohlenhydrate ${avg { it.carb } ?: "–"} g (davon Zucker ${avg { it.sugar } ?: "–"} g), Eiweiß ${avg { it.protein } ?: "–"} g, Fett ${avg { it.fat } ?: "–"} g"
        }
        a.avgDrinks?.let { lines += "Getrunken im Schnitt **${(it / 1000).de()} l** pro Tag (${a.drinksByDay.size} Tage erfasst)" }
        a.drinksBeforeHard?.let { (h, o) -> lines += "Vor/an Tagen mit hartem Stuhl: ${(h / 1000).de()} l, sonst ${(o / 1000).de()} l" }
        a.intakeOver().takeIf { it.isNotBlank() }?.let { lines += "Über dem Richtwert: $it" }
        Intake.day(a.meals).let { d -> if (a.dayCount > 0 && (d.caffeineMg > 0 || d.alcoholG > 0)) lines += "Koffein im Schnitt ${(d.caffeineMg / a.dayCount).roundToInt()} mg/Tag, Alkohol ${(d.alcoholG / a.dayCount).de()} g/Tag" + if (d.sweetener.isNotEmpty()) ", Süßstoff ${d.sweetener.size}-mal" else "" }
        val freq = a.meals.filter { it.meal != "Getränk" }.flatMap { m -> m.items.map { it.name.trim() } }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(12)
        if (lines.isEmpty() && freq.isEmpty()) return
        b += Heading("Ernährung")
        lines.forEach { b += TextBlock(it, bullet = "•", after = 1.5f) }
        if (freq.isNotEmpty()) b += TextBlock("**Am häufigsten gegessen:** " + freq.joinToString(", ") { "${it.key} (${it.value}×)" }, before = 3f)
    }

    // ---------- Wasserlassen (optional) ----------

    private fun urine(b: MutableList<Block>) {
        val u = a.urineStats ?: return
        fun d1(v: Double) = "%.1f".format(v).replace('.', ',')
        b += Heading("Wasserlassen", "Selbst erfasst an ${u.days} Tagen (Miktionstagebuch ohne Mengenmessung).")
        b += TextBlock("Im Schnitt **${d1(u.perDay)}-mal pro Tag**, davon **${d1(u.nightPerDay)}-mal nachts**" +
            (u.darkShare?.let { ", dunkler Urin (Farbstufe 6–8 von 8) bei ${Math.round(it * 100)} %" } ?: "") +
            (u.urgentShare?.let { ", starker Harndrang (ab 7/10) bei ${Math.round(it * 100)} %" } ?: "") + ".", bullet = "•", after = 1.5f)
        if (u.drinkDark != null && u.drinkOther != null) b += TextBlock("Getrunken an Tagen mit dunklem Urin ${Math.round(u.drinkDark)} ml, sonst ${Math.round(u.drinkOther)} ml.", bullet = "•", after = 1.5f)
        if (u.hardOnDark != null && u.hardOther != null) b += TextBlock("Harter Stuhl an/nach Tagen mit dunklem Urin ${Math.round(u.hardOnDark * 100)} %, sonst ${Math.round(u.hardOther * 100)} %.", bullet = "•", after = 1.5f)
        if (u.burn > 0) b += TextBlock("**${u.burn}-mal Brennen/Schmerz beim Wasserlassen angegeben.**", bullet = "•", after = 1.5f)
        a.urines.flatMap { it.flags }.groupingBy { it }.eachCount().takeIf { it.isNotEmpty() }?.let { m ->
            b += TextBlock("Angaben: " + de.bauchgefuehl.app.data.UrineScale.FLAGS.entries.filter { it.key in m }.joinToString(", ") { "${it.value} (${m[it.key]}×)" }, bullet = "•", after = 1.5f) }
        a.urineFindings.filter { it.key != "trinken" }.takeIf { it.isNotEmpty() }?.let { l ->
            b += TextBlock("**Auffällig (letzte 30 Tage, automatisch aus den Angaben, keine Diagnose):** " + l.joinToString("; ") { it.title }, bullet = "•", after = 1.5f) }
    }

    // ---------- Lebensstil, Uhr ----------

    private fun lifestyle(b: MutableList<Block>) {
        val life = a.life
        val watch = a.watchSummary()
        val out = a.outing
        if (life.isEmpty() && watch == null && out == null && a.eating == null) return
        b += Heading("Lebensstil, Medikamente und Alltag", "Anteil auffälliger Stuhlgänge in den 24 Std. danach (bei Medikamenten 2–48 Std.). Gesamt: ${pct(a.badShare)}.")
        if (life.isNotEmpty()) {
            val w = listOf(0.55f, 0.2f, 0.25f)
            val head = Row(listOf("Situation", "auffällig", "Grundlage"), w, header = true)
            b += head
            life.forEachIndexed { i, l ->
                val hot = l.rate.r != null && a.badShare != null && l.rate.r!! - a.badShare >= 0.15
                b += Row(listOf(l.label, pct(l.rate.r), "${l.n} ${l.unit}"), w, zebra = i % 2 == 1, repeatHeader = head, colors = listOf(null, if (hot) Pdf.BAD else null, Pdf.GRAY))
            }
        }
        out?.let { o ->
            b += Gap(4f)
            if (o.outDays > 0) b += TextBlock("**Erwartungsangst:** an ${o.outDays} Tagen mit Terminen/Unterwegs ${o.visitsOut.de()} Toilettengänge pro Tag (${o.emptyOut.de()} ohne Erfolg), an anderen Tagen ${o.visitsHome.de()} (${o.emptyHome.de()}).", bullet = "•")
            o.avgAnx?.let { b += TextBlock("Sorge, ob eine Toilette erreichbar ist: im Schnitt ${it.de()}/10" + (o.visits3hAnx?.let { v -> "; 3 Std. nach großer Sorge ${v.de()} Toilettengänge" } ?: "") + (o.visits3hCalm?.let { v -> " vs. ${v.de()} bei wenig Sorge" } ?: "") + ".", bullet = "•") }
        }
        a.eating?.let { (share, hasty) ->
            b += TextBlock("**Anlass der Mahlzeiten:** " + K.WHY.entries.filter { share[it.key] != null }.sortedByDescending { share[it.key] }
                .joinToString(", ") { "${it.value} ${pct(share[it.key])}" } + (if (hasty > 0) "; hastig gegessen: ${hasty}×" else ""), before = 4f)
        }
        watch?.let { b += TextBlock(it.replace("Uhr/Health Connect:", "**Uhr (Health Connect, letzte 30 Tage):**"), before = 4f, bullet = "•") }
        if (a.sickDays.isNotEmpty()) b += TextBlock("Infekt/Fieber an ${a.moods.filter { it.sick }.map { it.ts.localDate() }.distinct().size} Tagen notiert (im Verlauf rot hinterlegt); diese Tage und jeweils der Folgetag zählen nicht zur Auslöser-Suche.", bullet = "•")
    }

    private fun mindCycle(b: MutableList<Block>) {
        val m = a.mind.report(); val cy = a.cycle.report(a)
        if (m.isEmpty() && cy.isEmpty()) return
        b += Heading("Befinden" + if (cy.isNotEmpty()) " und Zyklus" else "")
        a.mind.omens?.let { b += TextBlock("**Vorboten:** $it.", bullet = "•", after = 1.5f) }
        (m.lines() + cy.lines()).map { it.trim() }.filter { it.isNotEmpty() && !it.endsWith(":") }.forEach { b += TextBlock(it, bullet = "•", after = 1.5f) }
    }

    // ---------- Tagesprotokoll ----------

    private fun protocol(b: MutableList<Block>) {
        val byDay = entries.groupBy { it.ts.localDate() }
        val ds = byDay.keys.sortedDescending().take(42)
        if (ds.isEmpty()) return
        b += PageBreak
        b += Heading("Tagesprotokoll", "Neueste zuerst" + (if (byDay.size > ds.size) ", die letzten ${ds.size} Tage mit Einträgen" else "") + ". Stuhl: Uhrzeit, Bristol-Typ (B), Schmerz (S), Besonderheiten.")
        val w = listOf(0.11f, 0.44f, 0.25f, 0.20f)
        val head = Row(listOf("Tag", "Essen und Trinken", "Stuhlgang", "Befinden, Medikamente"), w, header = true)
        b += head
        ds.forEachIndexed { i, d ->
            val es = byDay[d]!!.sortedBy { it.ts }
            val meals = es.filterIsInstance<Meal>()
            val food = meals.filter { it.meal != "Getränk" }.joinToString("\n") { m ->
                "**${m.ts.hm()} ${m.meal}:** " + m.items.joinToString(", ") { it.name.trim() }.ifEmpty { "–" } +
                    (if (m.tags.isNotEmpty()) " [" + m.tags.joinToString(", ") { K.TAGS[it] ?: it } + "]" else "")
            }
            val ml = meals.filter { it.meal == "Getränk" }.sumOf { m -> m.items.sumOf { it.g } }
            val drinks = if (ml > 0) "\nGetrunken: ${(ml / 1000).de()} l" else ""
            val stools = es.filterIsInstance<Stool>().joinToString("\n") { s ->
                if (s.empty) "${s.ts.hm()} ohne Erfolg"
                else "${s.ts.hm()} B${s.bLabel.replace(" ", "")} S${s.pain}" + s.flags.filter { it != "ohne" }.takeIf { it.isNotEmpty() }?.let { f -> " " + f.joinToString(", ") { K.SFLAGS[it] ?: it } }.orEmpty() +
                    (s.odor?.takeIf { it >= 2 }?.let { ", Geruch " + K.ODOR[it] } ?: "") +
                    (s.color?.takeIf { it != "braun" }?.let { ", " + K.COLOR[it] } ?: "") + (if (s.amount == 3) ", viel" else if (s.amount == 1) ", wenig" else "")
            }
            val moods = es.filterIsInstance<Mood>().joinToString("\n") { mo ->
                "Stimmung ${mo.mood}, Stress ${mo.stress}" + (mo.sleepH?.let { ", Schlaf ${it.de()} h" } ?: "") + (mo.wakes?.let { if (it == 0) ", durchgeschlafen" else ", $it× wach" } ?: "") + (mo.sleepScore?.let { ", Schlafwert $it" } ?: "") + (if (mo.bed != null && mo.up != null) ", ${mo.bed}–${mo.up}" else "") + (mo.bpSys?.let { ", RR $it/${mo.bpDia}" } ?: "") + (mo.glucose?.let { ", BZ $it" } ?: "") + (if (mo.sick) ", krank" else "") + (mo.temp?.let { ", ${it.de()} °C" } ?: "") +
                    mo.flags.mapNotNull { K.BODY[it] }.takeIf { it.isNotEmpty() }?.joinToString(", ", ", ").orEmpty()
            }
            val meds = es.filterIsInstance<Med>().groupBy { it.name }.map { (n, g) ->
                val pcs = profile.mealMeds.firstOrNull { mm -> g.all { mm.matches(it) } }?.let { mm -> g.sumOf { mm.taken(it) ?: 0 }.let { k -> " ($k ${(if (k == 1) mm.form else MealMeds.plural(mm.form))})" } }
                (if (g.size > 1) "$n ${g.size}×" else n) + (pcs ?: g.first().dose.takeIf { it.isNotBlank() && g.size == 1 }?.let { " $it" }.orEmpty()) }.joinToString(", ")
            val periods = es.filterIsInstance<Menses>().takeIf { it.isNotEmpty() }?.let { "Periode" }
            val right = listOf(moods, meds.takeIf { it.isNotEmpty() }?.let { "Med.: $it" }.orEmpty(), periods.orEmpty()).filter { it.isNotEmpty() }.joinToString("\n")
            val hasBad = es.filterIsInstance<Stool>().any { it.bad }
            b += Row(listOf("**${d.format(dm)}**\n${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN)}", (food + drinks).trim().ifEmpty { "–" }, stools.ifEmpty { "–" }, right.ifEmpty { "–" }),
                w, zebra = i % 2 == 1, repeatHeader = head, colors = listOf(null, null, if (hasBad) Pdf.BAD else null, null))
        }
    }
}


/** „angegeben RDS-D · laut Tagebuch RDS-D: 32 % Typ 6–7, 3 % Typ 1–2 (85 Stuhlgänge)“. */
internal fun subtypeText(sub: String, calc: de.bauchgefuehl.app.logic.Subtype.Result?): String? {
    val own = sub.takeIf { it.isNotEmpty() }?.let { (if (calc != null) "angegeben " else "") + (K.SUBTYPES[it] ?: it) }
    val c = calc?.let { "laut Tagebuch ${it.label}: ${it.detail}" }
    return listOfNotNull(own, c).joinToString(" · ").ifEmpty { null }
}
