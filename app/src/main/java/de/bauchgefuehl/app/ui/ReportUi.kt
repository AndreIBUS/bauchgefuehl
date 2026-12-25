package de.bauchgefuehl.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.data.Prefs
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.report.DoctorReport
import de.bauchgefuehl.app.report.ReportExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Arztbericht als PDF: Zeitraum, Name, Teilen/Ansehen/Drucken, dazu die Textfassung. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoctorReportCard(a: Analysis, prefs: Prefs, onQuestions: ((List<de.bauchgefuehl.app.data.DocQuestion>) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(prefs.reportName) }
    val periods = listOf(28 to "4 Wochen", 90 to "3 Monate", 180 to "6 Monate", 0 to "Alles")

    fun make(then: (File) -> Unit) {
        if (busy) return
        busy = true
        prefs.changeReport(name = name.trim())
        scope.launch {
            val r = runCatching {
                withContext(Dispatchers.Default) {
                    ReportExport.write(ctx, DoctorReport(a.entries, a.days, a.profile, prefs.reportDays.takeIf { it > 0 }, name.trim(), version = de.bauchgefuehl.app.BuildConfig.VERSION_NAME))
                }
            }
            busy = false
            r.onSuccess(then).onFailure { Toast.makeText(ctx, "Bericht konnte nicht erstellt werden: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    SectionCard("Arztbericht (PDF)") {
        Explain("Mehrseitiger Bericht fürs Arztgespräch", "Mehrseitiger Bericht mit Profil, Medikation, Warnzeichen, Grafiken, möglichen Auslösern und Tagesprotokoll. Zum Mailen, per WhatsApp schicken oder Ausdrucken – am besten vor dem Termin an die Praxis.")
        Text("Zeitraum", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            periods.forEach { (d, l) -> FilterChip(selected = prefs.reportDays == d, onClick = { prefs.changeReport(days = d) }, label = { Text(l) }) }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Name auf dem Bericht (freiwillig)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        onQuestions?.let { QuestionsSection(a, it) }
        Button(onClick = { make { ReportExport.share(ctx, it, "Mein Verdauungstagebuch als PDF (erstellt mit der App Bauchgefühl).") } }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)) }
            Text(if (busy) "Wird erstellt …" else "PDF erstellen und teilen")
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { make { if (!ReportExport.view(ctx, it)) Toast.makeText(ctx, "Keine App zum Anzeigen von PDFs gefunden.", Toast.LENGTH_LONG).show() } }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Ansehen") }
            OutlinedButton(onClick = { make { ReportExport.print(ctx, it) } }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Drucken") }
        }
        TextButton(onClick = {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Verdauungstagebuch").putExtra(Intent.EXTRA_TEXT, a.report()), "Arztbericht als Text teilen"))
        }, modifier = Modifier.padding(top = 2.dp)) { Text("Kurzfassung als Text teilen") }
    }
}

/** Optionale Fragen fürs Arztgespräch: eigene und vorgeschlagene, mit Haken für den nächsten Bericht. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionsSection(a: Analysis, onChange: (List<de.bauchgefuehl.app.data.DocQuestion>) -> Unit, startOpen: Boolean = false) {
    val qs = a.profile.questions
    var open by remember { mutableStateOf(startOpen || qs.isNotEmpty()) }
    var text by remember { mutableStateOf("") }
    val ex = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Fragen fürs Arztgespräch", fontWeight = FontWeight.SemiBold)
            Muted(if (qs.any { it.on }) "${qs.count { it.on }} kommen in den Bericht" else "Freiwillig – erscheinen nur, wenn du welche anhakst")
        }
        TextButton(onClick = { open = !open }) { Text(if (open) "Schließen" else "Öffnen") }
    }
    if (!open) return
    qs.forEachIndexed { i, q ->
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(q.on, { v -> onChange(qs.mapIndexed { j, x -> if (j == i) x.copy(on = v) else x }) })
            Text(q.text, Modifier.weight(1f))
            IconButton(onClick = { onChange(qs.filterIndexed { j, _ -> j != i }) }) {
                Icon(androidx.compose.material.icons.Icons.Default.Close, "Frage löschen")
            }
        }
    }
    OutlinedTextField(text, { text = it }, label = { Text("Eigene Frage") }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        trailingIcon = { TextButton(onClick = { if (text.isNotBlank()) { onChange(qs + de.bauchgefuehl.app.data.DocQuestion(text.trim())); text = "" } }, enabled = text.isNotBlank()) { Text("Dazu") } })
    val have = qs.map { it.text.lowercase() }.toSet()
    val sug = (de.bauchgefuehl.app.data.Questions.suggestions(a) + de.bauchgefuehl.app.data.Questions.GENERAL).filter { it.lowercase() !in have }
    if (sug.isNotEmpty()) {
        Muted("Vorschläge (antippen zum Übernehmen), die oberen passend zu deinem Tagebuch:", Modifier.padding(top = 10.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sug.take(10).forEach { s -> SuggestionChip(onClick = { onChange(qs + de.bauchgefuehl.app.data.DocQuestion(s)) }, label = { Text("+ $s") }) }
        }
    }
    if (qs.isNotEmpty()) TextButton(onClick = { onChange(qs.map { it.copy(on = false) }) }) { Text("Alle für den nächsten Bericht abwählen", color = ex.warn) }
}
