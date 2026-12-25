package de.bauchgefuehl.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.logic.*
import java.time.format.DateTimeFormatter

/** Reihenfolge fest: Stimmung, Stress, Sorge (geprüft auf Farbsehschwäche-Abstand, hell und dunkel). */
private data class Series(val label: String, val light: Color, val dark: Color)
private val SERIES = listOf(
    Series("Stimmung", Color(0xFF257DE0), Color(0xFF338CED)),
    Series("Stress", Color(0xFFF47230), Color(0xFFE76624)),
    Series("Sorge", Color(0xFF00B894), Color(0xFF00A888)),
)

@Composable
private fun seriesColor(i: Int): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.3f) SERIES[i].dark else SERIES[i].light

/** Karten der vertieften Auswertung „Befinden und Sorgen“. */
fun LazyListScope.mindItems(a: Analysis) {
    val m = a.mind
    if (!m.hasData) {
        item { SectionCard("Befinden und Sorgen") { Muted("Trage ein paar Tage lang dein Befinden ein (Stimmung, Stress, Sorge), dann erscheinen hier Verlauf und Zusammenhänge mit dem Bauch.") } }
        return
    }
    if (m.weeks.size >= 2 || m.trends.isNotEmpty()) item { TrendCard(m) }
    if (m.headToGut.isNotEmpty() || m.correlations.isNotEmpty() || m.gutToHead != null) item { HeadGutCard(m) }
    if (m.worryCheck != null || m.occasions.isNotEmpty()) item { WorryCard(m) }
    if (m.dayTime.isNotEmpty()) item { TimeCard(m) }
}

@Composable
private fun TrendCard(m: Mind) {
    SectionCard("Befinden im Verlauf") {
        if (m.weeks.size >= 2) {
            Muted("Wochenmittel der letzten 8 Wochen, Skala 0–10.")
            WeekChart(m.weeks)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SERIES.forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(seriesColor(i), CircleShape)); Text(" ${s.label}", fontSize = 13.sp)
                    }
                }
            }
        }
        if (m.trends.isNotEmpty()) {
            Text("Letzte 2 Wochen gegenüber den 4 Wochen davor", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
            m.trends.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.label, Modifier.weight(1f), fontSize = 15.sp)
                    Text("${t.before.de()} → ${t.now.de()}", fontSize = 15.sp, modifier = Modifier.padding(end = 10.dp))
                    Text(when (t.verdict) { "besser" -> "▲ besser"; "schlechter" -> "▼ schlechter"; else -> "= gleich" },
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(96.dp), textAlign = TextAlign.End,
                        color = when (t.verdict) { "besser" -> LocalExtra.current.good; "schlechter" -> LocalExtra.current.warn; else -> LocalExtra.current.muted })
                }
            }
        }
    }
}

@Composable
private fun WeekChart(weeks: List<Mind.Week>) {
    val ex = LocalExtra.current
    val colors = SERIES.indices.map { seriesColor(it) }
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val ink = MaterialTheme.colorScheme.onSurface
    val tm = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = ink)
    val values: List<(Mind.Week) -> Double?> = listOf({ it.mood }, { it.stress }, { it.anx })
    val gutter = 90.dp
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column(Modifier.height(140.dp).width(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf("10", "5", "0").forEach { Text(it, fontSize = 11.sp, color = ex.muted) }
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(140.dp).padding(vertical = 7.dp)) {
                val w = size.width - gutter.toPx(); val h = size.height
                fun x(i: Int) = if (weeks.size == 1) w / 2 else w * i / (weeks.size - 1)
                fun y(v: Double) = h - (v / 10.0).toFloat() * h
                listOf(0.0, 5.0, 10.0).forEach { drawLine(ex.line, Offset(0f, y(it)), Offset(w, y(it)), 1.dp.toPx()) }
                val ends = mutableListOf<Pair<Int, Offset>>()
                values.forEachIndexed { s, f ->
                    val pts = weeks.mapIndexedNotNull { i, wk -> f(wk)?.let { Offset(x(i), y(it)) } }
                    pts.zipWithNext().forEach { (p, q) -> drawLine(colors[s], p, q, 2.dp.toPx(), StrokeCap.Round) }
                    pts.forEach { p -> drawCircle(surface, 6.dp.toPx(), p); drawCircle(colors[s], 4.dp.toPx(), p) }
                    pts.lastOrNull()?.let { ends += s to it }
                }
                // Direkte Beschriftung am Linienende, ohne Überlappung.
                val lh = 14.sp.toPx(); var prev = -1e9f
                ends.sortedBy { it.second.y }.forEach { (s, p) ->
                    val txt = "${SERIES[s].label} ${values[s](weeks.last { values[s](it) != null })!!.de()}"
                    val ty = maxOf(p.y - lh / 2, prev + lh).coerceIn(-7.dp.toPx(), h + 7.dp.toPx() - lh); prev = ty
                    drawText(tm, txt, Offset(w + 8.dp.toPx(), ty), labelStyle)
                }
            }
            Row(Modifier.fillMaxWidth().padding(end = gutter)) {
                val fmt = DateTimeFormatter.ofPattern("d.M.")
                weeks.forEachIndexed { i, wk ->
                    Text(if (weeks.size <= 5 || i % 2 == 0 || i == weeks.lastIndex) wk.start.format(fmt) else "", fontSize = 10.sp, color = ex.muted,
                        modifier = Modifier.weight(1f), textAlign = when (i) { 0 -> TextAlign.Start; weeks.lastIndex -> TextAlign.End; else -> TextAlign.Center })
                }
            }
        }
    }
}

@Composable
private fun HeadGutCard(m: Mind) {
    SectionCard("Kopf und Bauch") {
        Explain("Bauchschmerz in 12 h danach · Strich: entspannt", "Bauchschmerz (0–10) in den 12 Stunden nach einem Befinden-Eintrag. Der Strich zeigt den Wert der entspannteren Gruppe.")
        m.headToGut.forEach { c ->
            Text(c.factor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            BarRow(c.highLabel, "${c.high.n} Einträge", (c.high.pain ?: 0.0) / 10, (c.low.pain ?: 0.0) / 10, c.notable, c.high.pain?.de() ?: "–", "Schmerz")
            BarRow(c.lowLabel, "${c.low.n} Einträge", (c.low.pain ?: 0.0) / 10, null, false, c.low.pain?.de() ?: "–", "Schmerz")
            Muted("Blähungen ${c.high.bloat?.de() ?: "–"} vs. ${c.low.bloat?.de() ?: "–"} · Toilettengänge ${c.high.visits.de()} vs. ${c.low.visits.de()} · auffälliger Stuhl ${pct(c.high.bad.r)} vs. ${pct(c.low.bad.r)}")
        }
        if (m.correlations.isNotEmpty()) {
            Text("Zusammenhang Tag für Tag", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            m.correlations.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(c.label, Modifier.weight(1f), fontSize = 15.sp)
                    Text(c.words.replace(" Zusammenhang", "").replace(" ein", ""), fontSize = 14.sp, fontWeight = if (kotlin.math.abs(c.r) >= 0.4) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
            Muted("Befinden und Beschwerden am selben Tag, ab 7 Tagen. Ein Zusammenhang zeigt nicht, was Ursache ist.", Modifier.padding(top = 2.dp))
        }
        m.gutToHead?.let { (b, g) ->
            Text("Und umgekehrt: Bauch → Kopf", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            Muted("Befinden am Tag nach einem schlechten Bauch-Tag (${b.days}) und nach einem guten (${g.days}).")
            listOf(Triple("Stimmung", b.mood, g.mood), Triple("Stress", b.stress, g.stress), Triple("Sorge", b.anx, g.anx)).forEach { (l, x, y) ->
                if (x != null && y != null) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(l, Modifier.weight(1f), fontSize = 15.sp); Text("${x.de()} nach schlechtem · ${y.de()} nach gutem", fontSize = 14.sp)
                }
            }
            val vicious = (b.anx != null && g.anx != null && b.anx - g.anx >= 1.5) || (b.mood != null && g.mood != null && g.mood - b.mood >= 1.5)
            if (vicious) Text("Ein schlechter Bauch-Tag drückt bei dir am nächsten Tag auf Stimmung oder Sorge. Kopf und Bauch schaukeln sich dann leicht gegenseitig hoch. " +
                "Genau hier setzen bauchgerichtete Hypnose und Verhaltenstherapie an.", fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun WorryCard(m: Mind) {
    SectionCard("Sorge im Realitätscheck") {
        m.worryCheck?.let { c ->
            Muted("Was in den 4 Stunden nach einem Eintrag mit großer Toilettensorge (5–10) tatsächlich passiert ist, ${c.n}-mal.")
            fun share(k: Int) = k.toDouble() / c.n
            BarRow("Dringender Stuhlgang", null, share(c.urgent), null, true, "${c.urgent}×")
            BarRow("Normaler Stuhlgang", null, share(c.normal), null, false, "${c.normal}×")
            BarRow("Nur Drang, ohne Erfolg", null, share(c.emptyOnly), null, false, "${c.emptyOnly}×")
            BarRow("Nichts", null, share(c.nothing), null, false, "${c.nothing}×")
            Text("In ${c.notUrgent} von ${c.n} Fällen (${pct(share(c.notUrgent))}) kam es nicht zu einem dringenden Stuhlgang." +
                (c.urgentCalm?.let { " Bei wenig Sorge waren es ${pct(it)} mit dringendem Stuhlgang." } ?: ""),
                fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
            if (share(c.notUrgent) >= 0.6) Muted("Die Sorge ist meist größer als das, was dann passiert. Das darfst du dir vor dem nächsten Losgehen ruhig sagen.", Modifier.padding(top = 4.dp))
        }
        if (m.occasions.isNotEmpty()) {
            Text("Je Anlass", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            Muted("Sorge im Schnitt (Balken, 0–10) und Toilettengänge in den 4 Stunden danach.")
            m.occasions.forEach { o ->
                BarRow(o.label, "${o.n}×, ${o.visits.de()} Gänge, ${pct(o.urgent)} dringend", (o.anx ?: 0.0) / 10, null, (o.anx ?: 0.0) >= 6, o.anx?.de() ?: "–")
            }
        }
    }
}

@Composable
private fun TimeCard(m: Mind) {
    SectionCard("Tageszeit und Wochentag") {
        Muted("Toilettengänge (mit und ohne Erfolg) nach Tageszeit.")
        val mx = (m.dayTime.maxOfOrNull { it.visits } ?: 1).coerceAtLeast(1)
        val top = m.busiestSlot
        m.dayTime.forEach { s ->
            BarRow(s.label, s.anx?.let { "Sorge ${it.de()}" }, s.visits.toDouble() / mx, null, s == top && s.visits >= 3, "${s.visits}",
                if (s.urgent + s.empty > 0) listOfNotNull(s.urgent.takeIf { it > 0 }?.let { "$it dringend" }, s.empty.takeIf { it > 0 }?.let { "$it ohne" }).joinToString(", ") else null)
        }
        m.stressDay?.let { d -> Text("Stressigster Wochentag: ${d.name} (Stress ${d.stress!!.de()})" + (d.bad?.let { ", auffälliger Stuhl ${pct(it)}" } ?: ""), fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp)) }
        if (top != null && top.label.startsWith("Morgens") && top.visits >= 3)
            Muted("Morgens ist der Darm von Natur aus am aktivsten. Wer vor dem Losgehen Zeit einplant, nimmt oft schon viel Druck raus.", Modifier.padding(top = 6.dp))
    }
}
