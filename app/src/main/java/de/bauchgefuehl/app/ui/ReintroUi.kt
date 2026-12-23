package de.bauchgefuehl.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.data.Reintro.Challenge
import de.bauchgefuehl.app.logic.localDate
import java.time.LocalDate

/** Was das Tagebuch an einem Testtag zeigt: Stuhlgänge und stärkster Schmerz/Blähbauch bis zum nächsten Morgen. */
internal fun dayNote(c: Challenge, day: Int, entries: List<Entry>): String? {
    val d = c.startDate.plusDays(day.toLong())
    val st = entries.filterIsInstance<Stool>().filter { it.ts.localDate() == d }
    val mo = entries.filterIsInstance<Mood>().filter { it.ts.localDate() == d }
    if (st.isEmpty() && mo.isEmpty()) return null
    val pain = st.maxOfOrNull { it.pain }
    val bloat = st.maxOfOrNull { it.bloating }
    return "Laut Tagebuch an dem Tag: " + listOfNotNull(
        if (st.isNotEmpty()) "${st.count { !it.empty }} Stuhlgänge, davon ${st.count { it.bad }} auffällig" else null,
        pain?.let { "Schmerz bis $it" }, bloat?.let { "Blähungen bis $it" }).joinToString(" · ")
}

@Composable
private fun RatingRow(onRate: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Reintro.RATING.forEachIndexed { i, l ->
            OutlinedButton(onClick = { onRate(i) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                FodmapDot(when (i) { 0 -> Fodmap.Level.GREEN; 1 -> Fodmap.Level.YELLOW; else -> Fodmap.Level.RED }, 10.dp); Text("  $l")
            }
        }
    }
}

/** Karte im Tagebuch: was heute dran ist, Testportion eintragen, Bauch bewerten. */
@Composable
fun ReintroCard(profile: Profile, entries: List<Entry>, onChange: (Challenge, Meal?) -> Unit, onOpen: () -> Unit) {
    val today = LocalDate.now()
    val c = Reintro.running(profile.reintro, today)
        ?: profile.reintro.lastOrNull { !it.cancelled && it.dayIndex(today) in it.endDay + 1..it.endDay + 2 }?.let { done ->
            // Ergebnis noch zwei Tage im Tagebuch zeigen
            SectionCard("FODMAP-Test: ${done.t.title} – fertig") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Reintro.resultLevel(done)?.let { FodmapDot(it, 12.dp) }
                    Text("  " + Reintro.result(done), fontWeight = FontWeight.SemiBold)
                }
                Button(onClick = onOpen, modifier = Modifier.padding(top = 8.dp)) { Text("Nächsten Test wählen") }
            }
            return
        } ?: return
    val t = c.t
    val todayMeals = entries.filterIsInstance<Meal>().filter { it.ts.localDate() == today }
    SectionCard("FODMAP-Test: ${t.title}") {
        when (val td = Reintro.today(c, today)) {
            is Reintro.Today.Dose -> {
                Muted("Testtag ${td.day + 1} von 3 · danach 3 Tage Pause")
                Text("Heute: ${td.text}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 4.dp))
                Muted(t.tip)
                if (c.meals[td.day] == null) Button(onClick = {
                    val m = Meal(ts = System.currentTimeMillis(), meal = "Snack", items = listOf(t.item(t.doses[td.day])), tags = listOf(t.tag),
                        note = "FODMAP-Test ${t.title}, Tag ${td.day + 1}")
                    onChange(Reintro.taken(c, td.day, m.id), m)
                }, modifier = Modifier.padding(top = 8.dp)) { Text("Testportion gegessen – eintragen") }
                else Muted("✓ Testportion eingetragen. Bewerte deinen Bauch heute Abend oder morgen früh.", Modifier.padding(top = 6.dp))
            }
            is Reintro.Today.Pause -> {
                Text("Pause, Tag ${td.day} von ${Reintro.PAUSE}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Muted("Weiter FODMAP-arm essen, damit sich der Bauch beruhigt. Danach kannst du den nächsten Test starten.")
            }
            Reintro.Today.Done -> {}
        }
        Reintro.toRate(c, today)?.let { d ->
            Text(if (d == c.dayIndex(today)) "Wie geht es deinem Bauch seit der Testportion?" else "Wie war dein Bauch an Testtag ${d + 1} (${t.doseText[d]})?",
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            dayNote(c, d, entries)?.let { Muted(it, Modifier.padding(bottom = 4.dp)) }
            RatingRow { r -> onChange(Reintro.rate(c, d, r), null) }
            Muted("Deutliche Beschwerden beenden die Steigerung – dann beginnt gleich die Pause.", Modifier.padding(top = 2.dp))
        }
        Reintro.conflicts(c, todayMeals, today).takeIf { it.isNotEmpty() }?.let {
            Text("⚠ Heute auch: ${it.joinToString("; ")}. Das kann das Ergebnis verfälschen – möglichst FODMAP-arm essen.",
                color = LocalExtra.current.warn, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
        TextButton(onClick = onOpen, contentPadding = PaddingValues(0.dp)) { Text("Alle Tests und Ergebnisse") }
    }
}

/** Übersicht: Erklärung, laufender Test, alle Testarten mit Ergebnis und Start. */
@Composable
fun ReintroScreen(profile: Profile, entries: List<Entry>, onSave: (List<Challenge>) -> Unit, onClose: () -> Unit) {
    val today = LocalDate.now()
    val list = profile.reintro
    val running = Reintro.running(list, today) ?: list.lastOrNull { !it.finished(today) && it.dayIndex(today) < 0 }
    val latest = Reintro.latest(list, today)
    var start by remember { mutableStateOf<Reintro.Test?>(null) }
    var cancel by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(onBack = onClose)
    Scaffold(topBar = {
        Row(Modifier.fillMaxWidth().background(LocalExtra.current.header).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Schließen", tint = Color(0xFFFBEEE4)) }
            Text("FODMAP wieder einführen", color = Color(0xFFFBEEE4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }, contentWindowInsets = WindowInsets(0)) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("So geht's", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Nach einigen Wochen FODMAP-arm testest du eine Gruppe nach der anderen. So findest du heraus, was – und wie viel davon – du verträgst.", modifier = Modifier.padding(top = 4.dp))
            listOf(
                "Test wählen und starten. Ein Test dauert 6 Tage.",
                "Tag 1–3: jeden Tag die Testportion essen, jeden Tag etwas mehr. Sonst weiter FODMAP-arm.",
                "Bauch bewerten: abends oder am nächsten Morgen „Gut“, „Leichte“ oder „Deutliche Beschwerden“.",
                "Bei deutlichen Beschwerden nicht weiter steigern – die Pause beginnt sofort.",
                "Tag 4–6: Pause, FODMAP-arm essen. Danach den nächsten Test.",
            ).forEachIndexed { i, s -> Row(Modifier.padding(top = 6.dp)) { Text("${i + 1}", fontWeight = FontWeight.Bold, color = Apricot, modifier = Modifier.width(22.dp)); Text(s) } }
            Muted("Am besten mit einer Ernährungsfachkraft. Nicht bei Warnzeichen wie Blut im Stuhl, Fieber oder starkem Gewichtsverlust – dann erst ärztlich abklären. Die Reihenfolge ist frei; viele beginnen mit Laktose oder Polyolen.", Modifier.padding(top = 8.dp))

            running?.let { c ->
                SectionCard("Laufender Test: ${c.t.title}", Modifier.padding(top = 12.dp)) {
                    Muted(when (val td = Reintro.today(c, today)) {
                        is Reintro.Today.Dose -> if (c.dayIndex(today) < 0) "Beginnt am ${c.startDate.dayOfMonth}.${c.startDate.monthValue}." else "Testtag ${td.day + 1} von 3: ${td.text}"
                        is Reintro.Today.Pause -> "Pause, Tag ${td.day} von ${Reintro.PAUSE}"
                        Reintro.Today.Done -> "Fertig"
                    })
                    (0..2).forEach { d -> c.ratings[d]?.let { r -> Muted("Tag ${d + 1} (${c.t.doseText[d]}): ${Reintro.RATING[r]}") } }
                    TextButton(onClick = { cancel = true }) { Text("Test abbrechen") }
                }
            }

            Text("Tests", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp))
            Reintro.TESTS.forEach { t ->
                val res = latest[t.key]
                Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = LocalExtra.current.soft, contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            res?.let { Reintro.resultLevel(it) }?.let { FodmapDot(it, 12.dp); Spacer(Modifier.width(8.dp)) }
                            Text(t.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (running?.test == t.key) Text("läuft", color = Apricot, fontWeight = FontWeight.SemiBold)
                            else if (running == null) TextButton(onClick = { start = t }) { Text(if (res != null) "Wiederholen" else "Starten") }
                        }
                        Muted("${t.food}: " + t.doseText.joinToString(" → "))
                        res?.let { Text(Reintro.result(it), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }
            Muted("Ergebnisse stehen auch in der Auswertung und im Arztbericht.", Modifier.padding(top = 12.dp))
        }
    }
    start?.let { t ->
        AlertDialog(onDismissRequest = { start = null }, title = { Text("Test „${t.title}“ starten?") },
            text = { Text("Testlebensmittel: ${t.food}.\nTag 1: ${t.doseText[0]}\nTag 2: ${t.doseText[1]}\nTag 3: ${t.doseText[2]}\nDanach 3 Tage Pause.\n\n${t.tip}") },
            confirmButton = { TextButton(onClick = { onSave(list + Challenge(test = t.key, start = today.toEpochDay())); start = null }) { Text("Heute starten") } },
            dismissButton = { TextButton(onClick = { onSave(list + Challenge(test = t.key, start = today.plusDays(1).toEpochDay())); start = null }) { Text("Morgen starten") } })
    }
    if (cancel) running?.let { c ->
        AlertDialog(onDismissRequest = { cancel = false }, title = { Text("Test abbrechen?") },
            text = { Text("Bisherige Bewertungen bleiben gespeichert.") },
            confirmButton = { TextButton(onClick = { onSave(list.map { if (it.id == c.id) it.copy(cancelled = true) else it }); cancel = false }) { Text("Abbrechen") } },
            dismissButton = { TextButton(onClick = { cancel = false }) { Text("Weiter testen") } })
    }
}

/** Ergebnisse für die Auswertung. */
@Composable
fun ReintroResults(profile: Profile, onOpen: () -> Unit) {
    val today = LocalDate.now()
    val latest = Reintro.latest(profile.reintro, today)
    val running = Reintro.running(profile.reintro, today)
    SectionCard("FODMAP wieder einführen") {
        if (latest.isEmpty() && running == null) Muted("Geführter Test für Phase 2: eine FODMAP-Gruppe nach der anderen mit steigender Menge testen und so herausfinden, was du verträgst.")
        running?.let { Muted("Läuft gerade: ${it.t.title}") }
        Reintro.TESTS.mapNotNull { t -> latest[t.key]?.let { t to it } }.forEach { (t, c) ->
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 6.dp)) {
                Box(Modifier.padding(top = 5.dp)) { Reintro.resultLevel(c)?.let { FodmapDot(it, 10.dp) } }
                Column(Modifier.padding(start = 8.dp)) { Text(t.title, fontWeight = FontWeight.SemiBold); Muted(Reintro.result(c)) }
            }
        }
        Button(onClick = onOpen, modifier = Modifier.padding(top = 8.dp)) { Text(if (latest.isEmpty() && running == null) "Geführten Test ansehen" else "Alle Tests") }
    }
}
