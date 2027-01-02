package de.bauchgefuehl.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import de.bauchgefuehl.app.ai.ClaudeAi
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.*
import java.time.LocalDate

@Composable
fun StatsScreen(a: Analysis, prefs: de.bauchgefuehl.app.data.Prefs? = null, onQuestions: ((List<de.bauchgefuehl.app.data.DocQuestion>) -> Unit)? = null,
                onSupps: ((List<de.bauchgefuehl.app.data.Supp>) -> Unit)? = null, onReintro: () -> Unit = {}) {
    val ex = LocalExtra.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Header(a.topTrigger.let { top -> when { a.firstTs == null -> "Noch keine Daten"; top != null -> "Nach ${K.TAGS[top.tag]} geht es deinem Bauch öfter schlechter"; else -> "Noch kein klarer Auslöser" } },
                a.firstTs?.let { "${it.dmy()} bis ${a.lastTs!!.dmy()}" })
        }
        if (a.firstTs == null) { item { Muted("Trage ein paar Tage lang ein, dann erscheinen hier die Zusammenhänge.", Modifier.padding(24.dp)) }; return@LazyColumn }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Kpi("${a.dayCount}", "Tage", Modifier.weight(1f))
                Kpi((a.stools.size.toDouble() / a.dayCount).de(), "Stuhl/Tag", Modifier.weight(1f))
                Kpi(a.avgBristol?.de() ?: "–", "Ø Bristol", Modifier.weight(1f))
                Kpi(pct(a.badShare), "auffällig", Modifier.weight(1f), hot = (a.badShare ?: 0.0) >= 0.3)
            }
        }
        item {
            SectionCard("Mögliche Auslöser") {
                Explain("Auffällige Stuhlgänge danach · Strich: ohne", "Anteil auffälliger Stuhlgänge (Bristol 1–2 oder 6–7, oder Schmerz ab 5) 6 bis 48 Stunden nach Mahlzeiten mit dem Auslöser. Der Strich zeigt den Wert ohne ihn. Tippe auf einen Begriff mit ⓘ für eine Erklärung.")
                if (a.triggers.isEmpty()) Muted("Zu wenige Daten. Jeder Auslöser braucht mindestens 3 Mahlzeiten.", Modifier.padding(top = 8.dp))
                a.triggers.forEach { BarRow(K.TAGS[it.tag] ?: it.tag, "${it.meals} Mahlz.", it.with.r, it.without.r, it.hot, pct(it.with.r), "ohne ${pct(it.without.r)}")
                    if (it.hot) TriggerMeals(a, it.tag) }
                if (a.sickMealsSkipped > 0) Muted("${a.sickMealsSkipped} Mahlzeiten an Infekt- oder Fiebertagen (und dem Tag danach) nicht mitgezählt.", Modifier.padding(top = 6.dp))
            }
        }
        if (a.fodmapRows.isNotEmpty() && de.bauchgefuehl.app.data.Flags.fodmap.value) item {
            SectionCard("FODMAP nach Menge") {
                Explain("Nach mittlerer/großer Menge · Strich: wenig", "Laut FODMAP-Ampel: Anteil auffälliger Stuhlgänge 6 bis 48 Stunden nach Mahlzeiten mit mittlerer oder großer Menge. Der Strich zeigt den Wert bei kleiner oder keiner Menge. Ist der Unterschied klein, verträgst du die Gruppe in üblichen Mengen vermutlich. Tippe auf einen Begriff mit ⓘ für eine Erklärung.")
                a.fodmapRows.forEach { BarRow(it.group.label, "${it.meals} Mahlz." + if (it.redMeals > 0) ", ${it.redMeals}× viel" else "", it.high.r, it.low.r, it.hot, pct(it.high.r), "wenig ${pct(it.low.r)}") }
            }
        }
        item { ReintroResults(a.profile, onReintro) }
        a.mealMedStats.forEach { (mm, e) ->
            item {
                SectionCard("${mm.name}: Dosis-Abgleich") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Kpi("${e.logged}/${e.fatMeals}", "mit Einnahme", Modifier.weight(1f))
                        Kpi(pct(e.coverage), "der Empfehlung", Modifier.weight(1f))
                    }
                    Muted("${e.under}-mal weniger, ${e.over}-mal mehr als empfohlen. ${e.fatMeals - e.logged} Mahlzeiten mit ${mm.b.label} ohne Eintrag.", Modifier.padding(vertical = 8.dp))
                    BarRow("Unterdosiert oder vergessen", null, e.badUnder.r, a.badShare, (e.badUnder.r ?: 0.0) - (e.badOk.r ?: 0.0) >= 0.15, pct(e.badUnder.r))
                    BarRow("Wie empfohlen", null, e.badOk.r, a.badShare, false, pct(e.badOk.r))
                    Muted("Auffällige Stuhlgänge 2–24 h nach der Mahlzeit." + if (mm.basis == "fett") " Fettstuhl danach: ${e.fattyUnder}-mal unterdosiert, ${e.fattyOk}-mal passend." else "", Modifier.padding(top = 6.dp))
                }
            }
        }
        item {
            SectionCard("Stress, Schlaf, Bewegung, Medikamente") {
                Explain("Auffällig in 24 h danach · Strich: Schnitt", "Anteil auffälliger Stuhlgänge in den 24 Stunden danach (Medikamente: 2–48 h). Der Strich zeigt den Durchschnitt.")
                if (a.life.isEmpty()) Muted("Trage Befinden ein oder verbinde Health Connect.", Modifier.padding(top = 8.dp))
                a.life.forEach { BarRow(it.label, "${it.n} ${it.unit}", it.rate.r, a.badShare, a.badShare != null && (it.rate.r ?: 0.0) - a.badShare >= 0.15, pct(it.rate.r)) }
            }
        }
        if (a.practices.isNotEmpty()) item {
            SectionCard("Übungen für Bauch und Kopf") {
                val last28 = a.practices.count { it.ts > System.currentTimeMillis() - 28 * 24 * 3_600_000L }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Kpi("${a.practices.size}", "Übungen", Modifier.weight(1f))
                    Kpi("$last28", "in 4 Wochen", Modifier.weight(1f))
                }
                a.practiceDelta?.let { (b, af) -> Muted("Unruhe im Bauch im Schnitt ${b.de()} vorher, ${af.de()} nachher.", Modifier.padding(top = 8.dp)) }
                a.life.firstOrNull { it.label == "Nach einer Übung" }?.let { BarRow("Auffällig in 24 h danach", "${it.n} Übungen", it.rate.r, a.badShare, false, pct(it.rate.r)) }
                Muted("Darmgerichtete Entspannung wirkt meist erst nach einigen Wochen regelmäßigen Übens.", Modifier.padding(top = 6.dp))
            }
        }
        if (a.factorRows.isNotEmpty() || a.profile.factors.isNotEmpty()) item {
            SectionCard("Eigene Faktoren") {
                Explain("Auffällig in 24 h danach · Strich: Schnitt", "Anteil auffälliger Stuhlgänge (Bristol 1–2 oder 6–7, oder Schmerz ab 5) in den 24 Stunden nach einem Befinden-Eintrag mit diesem Faktor. Rechts der mittlere Bauchschmerz danach. Infekt- und Fiebertage zählen nicht.")
                if (a.factorRows.isEmpty()) Muted("Noch zu wenige Daten. Jeder Faktor braucht mindestens 3 Einträge im Befinden.", Modifier.padding(top = 8.dp))
                a.factorRows.forEach { f -> BarRow(f.name, "${f.n}×", f.rate.r, a.badShare, a.factorHot(f), pct(f.rate.r), f.pain?.let { "Schmerz Ø ${it.de()}" }) }
                a.painAvg?.let { Muted("Sonst: ${pct(a.badShare)} auffällig, Schmerz Ø ${it.de()}.", Modifier.padding(top = 6.dp)) }
            }
        }
        if (a.dayKinds.size >= 2) item {
            SectionCard("Arbeit, Freizeit, Urlaub") {
                Explain("Auffällige Stuhlgänge je Tagesart · Strich: Schnitt", "Vergleicht Tage nach Art: Arbeitstage und freie Tage (laut Profil), Urlaub (im Profil eingetragen oder „Reise“ im Befinden) und Tage mit Haken „Freier Tag“. Krankheitstage zählen nicht mit. Ruhiger im Urlaub spricht für Stress und Alltag, unruhiger auf Reisen eher für Essen, Wasser oder Tagesablauf.")
                a.dayKinds.forEach { r ->
                    BarRow(de.bauchgefuehl.app.data.DayKind.LABEL[r.kind] ?: r.kind, "${r.days} Tage · ${r.perDay.de()} Gänge/Tag", r.rate.r, a.badShare,
                        r.rate.r != null && a.badShare != null && r.rate.n >= 3 && r.rate.r!! - a.badShare >= 0.15, pct(r.rate.r),
                        listOfNotNull(r.pain?.let { "Schmerz Ø ${it.de()}" }, r.stress?.let { "Stress Ø ${it.de()}" }).joinToString(" · ").ifEmpty { null })
                }
            }
        }
        if (a.spotCounts.isNotEmpty()) item {
            SectionCard("Wo es wehtut") {
                Explain("Schmerzort bei Stuhlgängen", "Wie oft du welchen Bereich angetippt hast. Der häufigste Ort hilft der Ärztin bei der Einordnung.")
                val max = a.spotCounts.first().second.toDouble()
                a.spotCounts.forEach { (k, n) -> BarRow(K.SPOTS[k] ?: k, null, n / max, null, false, "$n×") }
            }
        }
        a.outing?.let { o ->
            item {
                SectionCard("Unterwegs und Toilettensorge") {
                    Explain("Toilettengänge pro Tag", "Toilettengänge pro Tag (mit und ohne Erfolg). Trage im Befinden ein, was ansteht und wie groß die Sorge ist.")
                    val mx = maxOf(o.visitsOut, o.visitsHome, 0.1)
                    if (o.outDays > 0) BarRow("Wenn etwas ansteht", "${o.outDays} Tage", o.visitsOut / mx, null, o.visitsOut >= o.visitsHome * 1.3 && o.visitsOut - o.visitsHome >= 0.5, o.visitsOut.de())
                    if (o.homeDays > 0) BarRow("Andere Tage", "${o.homeDays} Tage", o.visitsHome / mx, null, false, o.visitsHome.de())
                    Muted("Davon ohne Erfolg: ${o.emptyOut.de()} vs. ${o.emptyHome.de()} pro Tag · insgesamt ${o.emptyTotal}-mal ohne Erfolg", Modifier.padding(top = 6.dp))
                    if (o.visits3hAnx != null) Muted("In den 3 Stunden nach großer Sorge (5–10): ${o.visits3hAnx.de()} Toilettengänge" +
                        (o.visits3hCalm?.let { " · bei wenig Sorge (0–2): ${it.de()}" } ?: ""), Modifier.padding(top = 4.dp))
                    if ((o.outDays > 0 && o.visitsOut - o.visitsHome >= 0.5) || (o.avgAnx ?: 0.0) >= 5) {
                        Text("Das ist bei Reizdarm häufig", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
                        Text("Darm und Gehirn sind eng verbunden: Schon die Sorge, unterwegs keine Toilette zu finden, macht den Darm unruhig – und das bestätigt die Sorge. " +
                            "Die S3-Leitlinie empfiehlt dafür bauchgerichtete Hypnose und kognitive Verhaltenstherapie, auch als App auf Rezept (DiGA). " +
                            "Praktisch hilft vielen ein fester Ablauf vor dem Losgehen, eine Toiletten-Finder-App und das Wissen: Drang ohne Erfolg ist meist Nervosität, kein „Muss“. Sprich es beim Arzttermin an.",
                            fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        if (a.mind.omens != null) item { BodyCard(a) } // Vorboten weit oben zeigen
        mindItems(a)
        if ((a.mind.body.isNotEmpty() || a.windOmen != null) && a.mind.omens == null) item { BodyCard(a) }
        if (a.cycle.hasData) item { CycleStatsCard(a) }
        item {
            SectionCard("Bristol-Verteilung") {
                val mx = (a.dist.maxOrNull() ?: 1).coerceAtLeast(1)
                a.dist.forEachIndexed { i, n -> BarRow("Typ ${i + 1}", K.BRISTOL[i].third, n.toDouble() / mx, null, i + 1 <= 2 || i + 1 >= 6, "$n") }
                a.mixed?.let { m -> Muted("Wechselnde Form (Beginn → Ende): ${m.n} von ${a.stools.size} Stuhlgängen (${pct(m.share)}), meist " +
                    m.top.joinToString(", ") { "${it.first} (${it.second}×)" } + ". Erst fest, dann weich oder flüssig: ${m.firmToLoose}-mal" + (if (m.hardToLiquid > 0) ", davon erst hart: ${m.hardToLiquid}" else "") + ". In der Verteilung zählt die Form am Anfang.",
                    Modifier.padding(top = 6.dp)) }
                a.avgDrinks?.let { Muted("Getrunken im Schnitt ${(it / 1000).de()} l pro Tag" + (a.drinksBeforeHard?.let { (h, o) -> ", vor/an Tagen mit hartem Stuhl ${(h / 1000).de()} l (sonst ${(o / 1000).de()} l)" } ?: ""), Modifier.padding(top = 6.dp)) }
                a.moreText()?.let { Muted("Optionale Angaben: $it.", Modifier.padding(top = 6.dp)) }
                a.odor?.let { Muted(it.text() + if (it.strongFatty >= 2) " Sehr stark riechender, fettiger Stuhl kann auf zu wenig Verdauungsenzyme hindeuten – ärztlich besprechen." else "", Modifier.padding(top = 6.dp)) }
                a.avgDuration?.let { Muted("Bis wieder Ruhe im Bauch: im Schnitt ${it.toInt()} Min.", Modifier.padding(top = 6.dp)) }
                if (a.calmUrgent != null || a.calmNormal != null) Muted("Nach starkem Drang (7–10) " +
                    (a.calmUrgent?.let { "${it.toInt()} Min." } ?: "–") + ", sonst " + (a.calmNormal?.let { "${it.toInt()} Min." } ?: "–"))
            }
        }
        item { SectionCard("Letzte 14 Tage") { Strip(a) } }
        item {
            SectionCard("Ärztliche Einordnung") {
                Explain("Nach S3-Leitlinie und Rom-IV", "Regelbasiert nach der S3-Leitlinie Reizdarmsyndrom (DGVS) und Rom-IV. Berücksichtigt Profil, Medikamente und Einträge.")
                Text("Warnzeichen und Hinweise", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                a.redFlags().forEach { (lvl, t) -> Text("• $t", color = if (lvl == 2) ex.warn else MaterialTheme.colorScheme.onSurface, fontWeight = if (lvl == 2) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(vertical = 3.dp)) }
                Text("Medikamente und Verdauung", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                val fx = a.medEffects()
                if (fx.isEmpty()) Muted("Keine bekannten Auswirkungen in der Datenbank.")
                fx.forEach { (n, t) -> Text("• $n: $t", modifier = Modifier.padding(vertical = 3.dp)) }
            }
        }
        if (a.supps.isNotEmpty()) item { SuppCard(a, onSupps) }
        a.urineStats?.let { u -> item { UrineCard(u, a.urineFindings) } }
        prefs?.let { p -> item { DoctorReportCard(a, p, onQuestions) } }
        item { StudiesCard(a) }
        item { AiAssessment(a) }
        item { Muted("Die Auswertung zeigt Zusammenhänge, keine Ursachen. Ernährungsumstellungen und Dosisänderungen bitte ärztlich besprechen.", Modifier.padding(16.dp)) }
    }
}

@Composable
private fun Kpi(v: String, l: String, m: Modifier, hot: Boolean = false) {
    Surface(m, shape = RoundedCornerShape(18.dp), color = if (hot) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 1.dp) {
        Column(Modifier.padding(vertical = Space.m, horizontal = Space.s), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(v, MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = if (hot) MaterialTheme.colorScheme.onPrimaryContainer else Color.Unspecified)
            FitText(l, MaterialTheme.typography.labelMedium, color = LocalExtra.current.muted)
        }
    }
}

@Composable
private fun Strip(a: Analysis) {
    val days = (13 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
    val ex = LocalExtra.current
    fun cell(v: Int?, hot: Boolean, mid: Boolean) = when { v == null -> ex.soft; hot -> Apricot; mid -> Color(0xFFC9A36A); else -> SageLight }
    @Composable fun RowOf(label: String, f: (LocalDate) -> Pair<Int?, Color>) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
            Text(label, fontSize = 12.sp, color = ex.muted, modifier = Modifier.width(58.dp))
            days.forEach { d -> val (v, c) = f(d)
                Box(Modifier.weight(1f).padding(1.dp).height(24.dp).clip(RoundedCornerShape(4.dp)).background(c), contentAlignment = Alignment.Center) {
                    if (v != null) Text("$v", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (c == ex.soft) MaterialTheme.colorScheme.onSurface else Color(0xFF1D1418))
                } }
        }
    }
    Row { Spacer(Modifier.width(58.dp)); days.forEach { Text("${it.dayOfMonth}", fontSize = 11.sp, color = ex.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
    RowOf("Stuhl") { d -> val b = a.stools.filter { it.ts.localDate() == d }.groupingBy { it.bristol }.eachCount().maxByOrNull { it.value }?.key; b to cell(b, b != null && (b <= 2 || b >= 6), b == 3 || b == 5) }
    RowOf("Auslöser") { d -> val n = a.meals.filter { it.ts.localDate() == d }.flatMap { it.tags }.toSet().size; (if (n > 0) n else null) to ex.soft }
    RowOf("Stress") { d -> val v = a.moods.filter { it.ts.localDate() == d }.maxOfOrNull { it.stress }; v to cell(v, (v ?: 0) >= 7, (v ?: 0) in 5..6) }
    RowOf("Sorge") { d -> val v = a.moods.filter { it.ts.localDate() == d }.mapNotNull { it.anx }.maxOrNull(); v to cell(v, (v ?: 0) >= 7, (v ?: 0) in 4..6) }
    if (a.cycle.hasData) RowOf("Periode") { d -> val p = a.cycle.phase(d); (if (p == Cycle.Phase.PERIOD) 1 else null) to when (p) { Cycle.Phase.PERIOD -> Color(0xFFC96A7A); Cycle.Phase.BEFORE -> Color(0xFFE8B7BF); else -> ex.soft } }
    RowOf("Schlaf") { d -> val v = a.moods.firstOrNull { it.ts.localDate() == d && it.sleepQ != null }?.sleepQ; v to cell(v, (v ?: 10) <= 4, (v ?: 10) in 5..6) }
    Muted("Stuhl: häufigste Bristol-Stufe. Stress und Schlafqualität 1–10, Toilettensorge 0–10.", Modifier.padding(top = 8.dp))
}

@Composable
private fun AiAssessment(a: Analysis) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var withLit by rememberSaveable { mutableStateOf(true) }
    suspend fun literature() = if (withLit) PubMed.literatureFor(Literature.topics(a)) else ""
    SectionCard("Einschätzung durch die KI") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
            Checkbox(withLit, { withLit = it })
            Text("Passende Studien aus PubMed einbeziehen", fontSize = 15.sp)
        }
        if (!ClaudeAi.enabled(ctx)) {
            Explain("Ausführliche Einschätzung in Worten", "Claude bewertet deine Daten ausführlich in Worten – kostenlos über die Claude-App mit deinem claude.ai-Konto. Gesendet wird die Auswertung ohne Namen.")
            Button(enabled = !busy, onClick = {
                if (de.bauchgefuehl.app.ai.ClaudeShare.installed(ctx)) scope.launch {
                    busy = true; val lit = literature(); busy = false
                    de.bauchgefuehl.app.ai.ClaudeShare.sendText(ctx, ClaudeAi.promptAssessment(a.report(), lit), wantsJson = false)
                } else de.bauchgefuehl.app.ai.ClaudeShare.openStore(ctx)
            }, modifier = Modifier.padding(top = 8.dp)) { Text(if (de.bauchgefuehl.app.ai.ClaudeShare.installed(ctx)) "In der Claude-App bewerten lassen" else "Claude-App holen") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Muted("Mit eigenem API-Schlüssel erscheint die Einschätzung direkt hier.", Modifier.padding(top = 6.dp))
            return@SectionCard
        }
        Muted("Sendet die Auswertung (ohne Namen) an ${de.bauchgefuehl.app.ai.OtherAi.label(ctx)}. Kostet wenige Cent. Keine Diagnose.")
        Button(enabled = !busy, onClick = {
            scope.launch { busy = true; err = null
                runCatching { ClaudeAi.assessment(ctx, a.report(), literature()) }.onSuccess { text = it }.onFailure { err = it.message }
                busy = false }
        }, modifier = Modifier.padding(top = 8.dp)) { Text(if (text == null) "Einschätzung erstellen" else "Neu erstellen") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        err?.let { Text(it, color = LocalExtra.current.warn, modifier = Modifier.padding(top = 8.dp)) }
        text?.let { Text(it, modifier = Modifier.padding(top = 12.dp), lineHeight = 21.sp) }
    }
}

/** Fachliteratur aus PubMed zu den Themen aus den eigenen Daten; lädt erst auf Antippen. */
@Composable
private fun StudiesCard(a: Analysis) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val topics = remember(a) { Literature.topics(a) }
    val loaded = remember { mutableStateMapOf<String, List<PubMed.Paper>>() }
    var busy by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    SectionCard("Studien dazu (PubMed)") {
        Explain("Fachartikel, meist Englisch · keine Daten gesendet", "Fachartikel aus PubMed, der Datenbank der US-Nationalbibliothek für Medizin – meist auf Englisch. Bevorzugt Leitlinien, Übersichtsarbeiten und randomisierte Studien zu Reizdarm. Gesendet wird nur das Thema, keine Daten aus deinem Tagebuch.")
        topics.forEach { t ->
            val papers = loaded[t.key]
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (papers == null) TextButton(enabled = busy == null, onClick = {
                    scope.launch { busy = t.key; err = null
                        runCatching { PubMed.search(t) }.onSuccess { loaded[t.key] = it }.onFailure { err = "PubMed nicht erreichbar. Internet prüfen." }
                        busy = null }
                }) { Text(if (busy == t.key) "Lädt …" else "Studien zeigen") }
            }
            papers?.let { l ->
                if (l.isEmpty()) Muted("Keine passenden Arbeiten gefunden.")
                l.forEach { p ->
                    Column(Modifier.fillMaxWidth().clickable { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(p.url))) }.padding(vertical = 6.dp)) {
                        Text(p.title, fontSize = 14.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.primary)
                        Muted("${p.kind} · ${p.journal} ${p.year} · PMID ${p.id}")
                    }
                }
            }
        }
        err?.let { Text(it, color = LocalExtra.current.warn, modifier = Modifier.padding(top = 8.dp)) }
        Muted("Studien zeigen den Stand der Forschung, nicht, was für dich persönlich gilt. Die Einschätzung durch Claude kann sie einbeziehen (unten).", Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun CycleStatsCard(a: Analysis) {
    val c = a.cycle; val st = a.cycleStats
    SectionCard("Zyklus und Bauch") {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Kpi("${c.spans.size}", "Perioden", Modifier.weight(1f))
            Kpi(if (c.lengthKnown) "${c.length}" else "–", "Tage Zyklus", Modifier.weight(1f))
        }
        c.avgCramps?.let { FitText("Regelschmerz Ø ${it.de()}/10 · Periode ~${c.periodDays} Tage", androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 14.sp), color = LocalExtra.current.muted, modifier = Modifier.padding(top = 8.dp)) }
        if (st == null) {
            Muted("Für den Vergleich braucht es mindestens 3 Periodentage und 5 übrige Tage mit Einträgen.", Modifier.padding(top = 8.dp))
            return@SectionCard
        }
        Explain("Auffällig je Phase · Strich: übrige Tage", "Anteil auffälliger Stuhlgänge je Zyklusphase. Der Strich zeigt die übrigen Tage. Infekt-Tage zählen nicht.", Modifier.padding(top = 10.dp))
        val other = st.firstOrNull { it.phase == Cycle.Phase.OTHER }
        st.forEach { s ->
            val hot = s.phase != Cycle.Phase.OTHER && ((s.bad.r ?: 0.0) - (other?.bad?.r ?: 0.0) >= 0.15)
            BarRow(s.phase.label, "${s.days} Tage", s.bad.r, other?.bad?.r?.takeIf { s.phase != Cycle.Phase.OTHER }, hot, pct(s.bad.r))
            FitText("Durchfall ${pct(s.diarrhea.r)} · Schmerz ${s.pain?.de() ?: "–"} · Blähung ${s.bloat?.de() ?: "–"} · ${s.stoolsPerDay.de()}×/Tag", androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 13.sp), color = LocalExtra.current.muted)
        }
        if (c.worseAround(st)) {
            Text("Rund um die Periode ist dein Bauch unruhiger", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            Text("Das ist bei Reizdarm häufig: Vor und während der Periode sinken die Hormone, und Prostaglandine regen auch den Darm an. " +
                "Helfen kann, in diesen Tagen bekannte Auslöser zu meiden und Termine mit Puffer zu planen. Sprich es gynäkologisch an – " +
                "auch um eine Endometriose auszuschließen, besonders bei starken Regelschmerzen.", fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

/** Körperliche Beschwerden aus dem Befinden; Vorboten (kurz vor auffälligem Stuhlgang) hervorgehoben. */
@Composable
fun BodyCard(a: Analysis) {
    SectionCard("Körperliche Beschwerden") {
        val omens = a.mind.body.filter { it.beforeBad >= 2 }
        val ex = LocalExtra.current
        if (omens.isNotEmpty() || a.windOmen != null) {
            Column(Modifier.fillMaxWidth().padding(bottom = Space.m).clip(RoundedCornerShape(16.dp)).background(ex.warn.copy(alpha = 0.10f)).padding(Space.m)) {
                FitText("⚡ Vorboten", MaterialTheme.typography.titleSmall, color = ex.warn)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.padding(vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    omens.forEach { Pill("${it.label} ${it.beforeBad}×", hot = true) }
                    a.windBefore?.let { (b, _) -> if (a.windOmen != null) Pill("Winde ${b.k} von ${b.n}", hot = true) }
                }
                Explain("bis 1 Std. vor auffälligem Stuhlgang", listOfNotNull(
                    omens.takeIf { it.isNotEmpty() }?.let { "Jeweils kurz (bis 1 Std.) vor einem auffälligen Stuhlgang eingetragen." },
                    a.windOmen?.let { it.replaceFirstChar { c -> c.uppercase() } + "." },
                    "Kündigt sich der Bauch so an, kannst du rechtzeitig eine Toilette ansteuern. Auch fürs Arztgespräch wichtig – steht im Arztbericht.").joinToString("\n\n"))
            }
        }
        Explain("Auffällig am selben Tag · Strich: ohne", "Aus dem Befinden. Anteil auffälliger Stuhlgänge am selben Tag; der Strich zeigt den Wert an Tagen ohne diese Beschwerde.")
        a.mind.body.forEach { b ->
            val hot = (b.bad.r ?: 0.0) - (b.base.r ?: 0.0) >= 0.15
            Column(Modifier.fillMaxWidth().padding(top = Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FitText(b.label, MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    FitText(pct(b.bad.r), MaterialTheme.typography.titleSmall)
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(ex.soft)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((b.bad.r ?: 0.0).coerceIn(0.0, 1.0).toFloat()).clip(RoundedCornerShape(5.dp)).background(if (hot) Apricot else ex.good))
                    b.base.r?.let { base -> Box(Modifier.fillMaxWidth(base.coerceIn(0.0, 1.0).toFloat()).fillMaxHeight()) {
                        Box(Modifier.align(Alignment.CenterEnd).width(2.dp).fillMaxHeight().background(Color.Black.copy(alpha = .7f))) } }
                }
                FitText((listOf("${b.n}× eingetragen") + b.context.split(", ").filter { it.isNotBlank() }).joinToString(" · ")
                    .replace("kurz vor auffälligem Stuhlgang", "vor auffälligem Stuhl").replace("nach dem Essen", "nach Essen").replace("bei viel Stress", "bei Stress"),
                    androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 13.sp), color = ex.muted)
            }
        }
    }
}

/** Nahrungsergänzung: je Präparat Regelmäßigkeit, Vergleiche, bekannte Wirkung und Test-Pause. */
@Composable
private fun SuppCard(a: Analysis, onSupps: ((List<de.bauchgefuehl.app.data.Supp>) -> Unit)?) {
    val S = de.bauchgefuehl.app.data.Supplements
    SectionCard("Nahrungsergänzung") {
        Explain("Wie wird das ausgewertet?", "Was man täglich nimmt, lässt sich nicht „nach der Einnahme“ auswerten. Verglichen werden deshalb Tage mit und ohne Einnahme, " +
            "die Zeit vor und nach dem Beginn und eine Test-Pause. Gezählt werden auffällige Stuhlgänge, Stuhlform (Bristol, 4 = ideal) und Bauchschmerz (0–10). Infekttage zählen nicht mit.")
        S.totals(a.profile).filterKeys { S.INGR[it]?.limit != null }.takeIf { it.isNotEmpty() }?.let { t ->
            Text("Tagesmenge aller Ergänzungen", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            t.forEach { (k, v) -> val lv = S.level(k, v)!!
                Text("• ${S.INGR[k]!!.label}: ${lv.text}", fontSize = 14.sp, color = if (lv.level == 2) LocalExtra.current.warn else MaterialTheme.colorScheme.onSurface) }
            Muted("Richtwerte für Erwachsene (v. a. EFSA). Sie gelten für Ergänzungen; Essen kommt dazu. Gewicht, Alter und Empfindlichkeit verschieben die Grenze – sie ist eine Orientierung, keine Diagnose.")
            HorizontalDivider(Modifier.padding(vertical = 10.dp))
        }
        a.supps.forEachIndexed { i, r ->
            val s = r.supp
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp))
            Text(s.name, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Muted(listOfNotNull(s.amount.takeIf { it.isNotBlank() }, s.since.takeIf { it.isNotBlank() }?.let { "seit " + S.sinceLabel(it) },
                "an ${r.taken30} der letzten 30 Tage eingetragen").joinToString(" · "))
            s.ingr.takeIf { it.isNotEmpty() }?.let { Muted("Enthält u. a.: " + it.mapNotNull { k -> S.INGR[k]?.label }.joinToString(", ")) }
            listOfNotNull(r.pause, r.beforeAfter, r.withWithout).forEach { c -> CmpRows(c) }
            if (r.doses.isNotEmpty()) {
                Text("Nach Menge", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                r.doses.forEach { (k, st) -> Text("• $k: ${statText(st)}", fontSize = 14.sp) }
            }
            if (r.pause == null && r.beforeAfter == null && r.withWithout == null)
                Muted(if (r.first == null) "Noch keine Einnahme eingetragen." else "Noch kein Vergleich möglich: Es fehlen Tage ohne Einnahme oder Einträge von vor dem Beginn. Eine Test-Pause hilft.", Modifier.padding(top = 6.dp))
            r.note?.let { Text(it, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            r.hints.forEach { Text("• $it", fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp)) }
            if (onSupps != null) {
                val now = S.paused(s)
                when {
                    now -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Test-Pause läuft: Tag ${S.pauseDay(s)} von ${S.PAUSE_DAYS}", modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSupps(a.profile.supps.map { if (it.name == s.name) it.copy(pauseFrom = null) else it }) }) { Text("Abbrechen") }
                    }
                    else -> OutlinedButton(onClick = { onSupps(a.profile.supps.map { if (it.name == s.name) it.copy(pauseFrom = System.currentTimeMillis()) else it }) },
                        modifier = Modifier.padding(top = 6.dp)) { Text(if (s.pauseFrom != null) "Neue Test-Pause (${S.PAUSE_DAYS} Tage)" else "Test-Pause starten (${S.PAUSE_DAYS} Tage)") }
                }
                if (!now && s.pauseFrom == null) Muted("Während der Pause erinnert die App nicht daran. Ärztlich verordnete Mittel nur nach Rücksprache weglassen.")
            }
        }
    }
}

private fun statText(s: de.bauchgefuehl.app.data.Supplements.Stat) = listOfNotNull(
    s.bad?.let { "${Math.round(it * 100)} % auffällig" }, s.bristol?.let { "Bristol %.1f".format(it).replace('.', ',') }, s.pain?.let { "Schmerz %.1f".format(it).replace('.', ',') }
).joinToString(" · ") + " (${s.days} Tage)"

@Composable
private fun CmpRows(c: de.bauchgefuehl.app.data.Supplements.Cmp) {
    Text(c.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    Text("• ${c.aName}: ${statText(c.a)}", fontSize = 14.sp)
    Text("• ${c.bName}: ${statText(c.b)}", fontSize = 14.sp)
}

/** Aufklappbar unter einem auffälligen Auslöser: die fettreichsten bzw. letzten Mahlzeiten damit. */
@Composable
private fun TriggerMeals(a: Analysis, tag: String) {
    var open by remember { mutableStateOf(false) }
    val ex = LocalExtra.current
    val fett = tag == "fett"
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = remember { ctx.getSharedPreferences("stats", android.content.Context.MODE_PRIVATE) }
    var byBad by remember { mutableStateOf(sp.getBoolean("trigByBad", false)) }
    Text((if (open) "▴ " else "▾ ") + when { byBad -> "Mahlzeiten, nach Beschwerden sortiert"; fett -> "Die fettreichsten Mahlzeiten"; else -> "Die letzten Mahlzeiten damit" }, color = MaterialTheme.colorScheme.primary,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp).clickable { open = !open }.padding(vertical = 4.dp))
    if (open) {
        ChipsSingle(listOf(if (fett) "Fettreichste" else "Zuletzt", "Danach auffällig"), if (byBad) "Danach auffällig" else if (fett) "Fettreichste" else "Zuletzt") {
            byBad = it == "Danach auffällig"; sp.edit().putBoolean("trigByBad", byBad).apply() }
        val l = remember(a, tag, byBad) { a.triggerMeals(tag, byBad = byBad) }
        val df = java.time.format.DateTimeFormatter.ofPattern("EE dd.MM.", java.util.Locale.GERMAN)
        Surface(shape = RoundedCornerShape(12.dp), color = ex.soft, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Column(Modifier.padding(12.dp)) {
                l.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = ex.line)
                    val m = t.meal
                    val day = java.time.Instant.ofEpochMilli(m.ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    Text("${day.format(df)} · ${m.meal}" + (t.fat?.let { f -> " · ${Math.round(f)} g Fett" } ?: ""), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    val names = m.items.map { it.name }.ifEmpty { listOf(m.note.take(40)) }
                    Text(names.joinToString(", ") { n -> if (n in t.cause) "$n ●" else n } + if (t.cause.isEmpty()) " ○" else "", fontSize = 14.sp)
                    Text(when { t.total == 0 -> "danach kein Stuhlgang eingetragen"; t.bad == 0 -> "danach unauffällig (${t.total} " + (if (t.total == 1) "Stuhlgang)" else "Stuhlgänge)"); else -> "danach auffällig: ${t.bad} von ${t.total}" },
                        fontSize = 13.sp, color = if (t.bad > 0) ex.warn else ex.muted)
                }
                if (l.any { it.cause.isEmpty() }) Muted("○ = Auslöser für die ganze Mahlzeit vermerkt (selbst gewählt oder aus einer Zutatenliste), ohne Zuordnung zu einer Zutat. Neu eingetragene Mahlzeiten merken sich, aus welcher Zutat er kommt.", Modifier.padding(top = 6.dp))
                Muted("● = darin steckt der Auslöser. Zeitraum 6–48 Std. nach der Mahlzeit." + if (fett) " Fett laut Nährwerten der eingetragenen Lebensmittel." else "", Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Wasserlassen: Häufigkeit, nachts, Farbe und Zusammenhang mit Trinken und hartem Stuhl. */
@Composable
private fun UrineCard(u: Analysis.UrineStats, findings: List<de.bauchgefuehl.app.logic.UrineCheck.Finding>) {
    fun d1(v: Double) = "%.1f".format(v).replace('.', ',')
    SectionCard("Wasserlassen") {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Kpi(d1(u.perDay), "pro Tag", Modifier.weight(1f), hot = u.perDay > 8)
            Kpi(d1(u.nightPerDay), "nachts", Modifier.weight(1f), hot = u.nightPerDay >= 2)
            Kpi(u.darkShare?.let { "${Math.round(it * 100)} %" } ?: "–", "dunkel", Modifier.weight(1f), hot = (u.darkShare ?: 0.0) >= 0.3)
        }
        Muted("${u.count}-mal an ${u.days} Tagen eingetragen.", Modifier.padding(top = 8.dp))
        val notes = buildList {
            if (u.perDay > 8) add("Mehr als 8-mal am Tag gilt als häufig. Das kann an viel Trinken, Kaffee oder einer Reizblase liegen – bei Dauer ärztlich ansprechen.")
            if (u.nightPerDay >= 2) add("Zwei- oder mehrmals pro Nacht raus stört den Schlaf. Weniger trinken in den 2 Stunden vor dem Schlafen kann helfen; bei Dauer ärztlich ansprechen.")
            if ((u.darkShare ?: 0.0) >= 0.3) add("Oft dunkler Urin: wahrscheinlich zu wenig getrunken.")
            if (u.drinkDark != null && u.drinkOther != null) add("An Tagen mit dunklem Urin ${Math.round(u.drinkDark)} ml getrunken, sonst ${Math.round(u.drinkOther)} ml.")
            if (u.hardOnDark != null && u.hardOther != null) add("Harter Stuhl (Bristol 1–2) an diesen Tagen und am Tag danach: ${Math.round(u.hardOnDark * 100)} %, sonst ${Math.round(u.hardOther * 100)} %." +
                if (u.hardOnDark - u.hardOther >= 0.15) " Mehr trinken könnte helfen." else "")
            if ((u.urgentShare ?: 0.0) >= 0.3) add("Oft starker Harndrang (ab 7 von 10). Bei Reizdarm ist eine empfindliche Blase nicht selten – ob es mit schlechten Bauchtagen zusammenhängt, zeigt „Starker Harndrang“ unter Stress, Schlaf, Bewegung.")
        }
        notes.forEach { Text("• $it", fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
        val shown = findings.filter { it.key != "trinken" }
        if (shown.isNotEmpty()) {
            Label("Auffälligkeiten")
            Muted("Keine Diagnose – Hinweise, was ärztlich angesprochen werden sollte.")
            shown.forEach { f ->
                Surface(shape = RoundedCornerShape(12.dp), color = if (f.level >= 2) LocalExtra.current.warn.copy(alpha = .12f) else LocalExtra.current.soft, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text((if (f.level >= 2) "⚠ " else "") + f.title, fontWeight = FontWeight.Bold, color = if (f.level >= 2) LocalExtra.current.warn else MaterialTheme.colorScheme.onSurface)
                        Text(f.text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
