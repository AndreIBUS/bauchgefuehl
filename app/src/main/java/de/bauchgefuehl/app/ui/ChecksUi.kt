package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.Check
import de.bauchgefuehl.app.data.Checks
import java.time.Instant
import java.time.ZoneId

private fun dateOf(ts: Long) = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) }

/** Freiwillige Fragebögen im Profil: Beschwerde-Check (monatlich) und Stimmungs-Check (PHQ-4). */
@Composable
internal fun ChecksSection(checks: List<Check>, onChange: (List<Check>) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    SectionCard("Fragebögen (freiwillig)") {
        Explain("Verlauf für dich und die Ärztin", "Zwei kurze Fragebögen, etwa einmal im Monat. Sie zeigen, ob eine Behandlung wirkt, und erscheinen im Arztbericht.\n\n" +
            "Beschwerde-Check: ${Checks.SEV_SRC}\n\nStimmungs-Check: ${Checks.PHQ_SRC} Die Leitlinie empfiehlt, seelische Belastung mitzuerfassen, weil sie bei Reizdarm häufig ist.")
        listOf("sev" to "Beschwerde-Check", "phq" to "Stimmungs-Check").forEach { (k, title) ->
            val last = Checks.last(checks, k)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.m)) {
                Column(Modifier.weight(1f)) {
                    FitText(title, MaterialTheme.typography.titleSmall)
                    FitText(last?.let { "${dateOf(it.ts)}: " + Checks.text(it).substringAfter(") ").substringAfter("Check ") + if (Checks.due(checks, k)) " · fällig" else "" }
                        ?: if (k == "sev") "5 Fragen · 1 Minute" else "4 Fragen · 1 Minute",
                        androidx.compose.ui.text.TextStyle(fontSize = 14.sp), color = LocalExtra.current.muted)
                }
                OutlinedButton(onClick = { open = k }) { Text("Ausfüllen") }
            }
        }
        val hist = checks.sortedByDescending { it.ts }
        if (hist.size > 2) Muted("Bisher: " + hist.take(6).joinToString(" · ") { "${dateOf(it.ts).dropLast(5)} " + (if (it.kind == "sev") "${Checks.sevScore(it.v)}" else "PHQ ${it.v.sum()}") }, Modifier.padding(top = Space.s))
    }
    open?.let { k -> CheckDialog(k, onDismiss = { open = null }) { c -> onChange(checks + c); open = null } }
}

/** Dialog zum Ausfüllen; nach dem Stimmungs-Check bei auffälligem Ergebnis ein Hinweis auf Hilfe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckDialog(kind: String, onDismiss: () -> Unit, onSave: (Check) -> Unit) {
    val n = if (kind == "sev") Checks.SEV_Q.size else Checks.PHQ_Q.size
    val v = remember { mutableStateListOf<Int?>().apply { repeat(n) { add(if (kind == "sev") null else null) } } }
    var help by remember { mutableStateOf<Check?>(null) }
    help?.let { c ->
        AlertDialog(onDismissRequest = { onSave(c) }, confirmButton = { TextButton(onClick = { onSave(c) }) { Text("OK") } },
            title = { Text("Danke fürs Ausfüllen") },
            text = { Text("Deine Antworten deuten auf eine stärkere seelische Belastung hin. Das ist bei Reizdarm häufig und gut behandelbar – sprich es bei deiner Ärztin oder deinem Arzt an.\n\n" +
                "In einer akuten Krise hilft die Telefonseelsorge rund um die Uhr und kostenlos: 0800 111 0 111 oder 0800 111 0 222.") })
        return
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (kind == "sev") "Beschwerde-Check" else "Stimmungs-Check") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (kind == "sev") {
                    Checks.SEV_Q.forEachIndexed { i, (q, ends) ->
                        Text(q, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = if (i == 0) 0.dp else Space.m))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Slider(value = (v[i] ?: 0).toFloat(), onValueChange = { v[i] = it.toInt() }, valueRange = 0f..10f, steps = 9, modifier = Modifier.weight(1f))
                            Text(v[i]?.toString() ?: "–", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp).padding(start = Space.s))
                        }
                        Row { Muted(ends.first, Modifier.weight(1f)); Muted(ends.second) }
                    }
                } else {
                    Text("Wie oft hast du dich in den letzten 2 Wochen durch Folgendes beeinträchtigt gefühlt?")
                    Checks.PHQ_Q.forEachIndexed { i, q ->
                        Text(q, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = Space.m, bottom = Space.xs))
                        ChipsSingle(Checks.PHQ_A, v[i]?.let { Checks.PHQ_A[it] } ?: "") { a -> v[i] = Checks.PHQ_A.indexOf(a) }
                    }
                }
                Text(if (kind == "sev") Checks.SEV_SRC else Checks.PHQ_SRC, fontSize = 12.sp, color = LocalExtra.current.muted, modifier = Modifier.padding(top = Space.l))
            }
        },
        confirmButton = {
            TextButton(enabled = v.all { it != null }, onClick = {
                val c = Check(System.currentTimeMillis(), kind, v.map { it!! })
                if (kind == "phq" && Checks.phqFlag(c.v)) help = c else onSave(c)
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}
