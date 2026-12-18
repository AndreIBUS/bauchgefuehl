package de.bauchgefuehl.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import de.bauchgefuehl.app.data.Med
import de.bauchgefuehl.app.data.MedPlan
import de.bauchgefuehl.app.data.PlanMed
import de.bauchgefuehl.app.data.Pzn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Knopf „Medikationsplan scannen“: liest den Data-Matrix-Code des bundeseinheitlichen Medikationsplans
 * (auch mehrseitig), zeigt die Einträge zur Kontrolle und gibt die bestätigte Liste zurück.
 */
@Composable
fun MedPlanScan(known: List<Med>, old: List<PlanMed>, label: String, modifier: Modifier = Modifier, onResult: (List<PlanMed>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pages by remember { mutableStateOf<Map<Int, MedPlan.Page>>(emptyMap()) }
    var askNext by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<List<PlanMed>?>(null) }

    fun startReview() {
        val all = pages.toSortedMap().values.flatMap { it.meds }
        review = MedPlan.fillNames(all, known, old)
        askNext = false
    }
    var choose by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun handle(raw: String) {
        run {
            val p = MedPlan.parse(raw)
            de.bauchgefuehl.app.data.InputLog.add("Medikationsplan gescannt" + (p?.let { " (Seite ${it.page} von ${it.pages}, ${it.meds.size} Einträge)" } ?: " – nicht lesbar"),
                "Code-Inhalt: ${raw.take(4000)}", *(p?.meds ?: emptyList()).map { m -> "• ${m.name.ifBlank { "(ohne Name)" }} · ${m.dose} · ${m.kind}" + (if (m.pzn.isNotBlank()) " · PZN ${m.pzn}" else "") + (if (m.note.isNotBlank()) " · ${m.note}" else "") }.toTypedArray())
            if (p == null) {
                Toast.makeText(ctx, "Das ist kein Code eines Medikationsplans. Scanne den quadratischen Code oben rechts auf dem Plan.", Toast.LENGTH_LONG).show()
                return@run
            }
            // Neuer Plan (andere Kennung): von vorn sammeln
            if (pages.values.any { it.id != p.id }) pages = emptyMap()
            pages = pages + (p.page to p)
            if (pages.size < p.pages) askNext = true else startReview()
        }
    }
    fun live() {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_QR_CODE).build()
        scope.launch {
            val r = runCatching { GmsBarcodeScanning.getClient(ctx, opts).startScan().await() }
            val bc = r.getOrNull()
            if (bc == null) { r.exceptionOrNull()?.let { de.bauchgefuehl.app.data.InputLog.add("Medikationsplan Live-Scanner: abgebrochen oder Fehler", it.message) }; return@launch }
            val raw = de.bauchgefuehl.app.data.CodeFromPhoto.text(bc)
            if (raw == null) {
                de.bauchgefuehl.app.data.InputLog.add("Medikationsplan Live-Scanner: Code erkannt, aber ohne Inhalt", "Format ${bc.format}, Bytes ${bc.rawBytes?.size ?: "–"}")
                Toast.makeText(ctx, "Code erkannt, aber nicht lesbar. Bitte „Foto aufnehmen“ probieren.", Toast.LENGTH_LONG).show(); return@launch
            }
            handle(raw)
        }
    }
    fun fromPhoto(uri: android.net.Uri) = scope.launch {
        busy = true
        val res = de.bauchgefuehl.app.data.CodeFromPhoto.readLogged(ctx, uri)
        val raw = res.text
        busy = false
        if (raw == null) {
            de.bauchgefuehl.app.data.InputLog.add("Medikationsplan: kein Code im Foto gefunden", *res.log.toTypedArray())
            Toast.makeText(ctx, "Kein Code im Foto gefunden. Den Code möglichst groß, gerade und scharf fotografieren, ohne Schatten.", Toast.LENGTH_LONG).show()
        } else { de.bauchgefuehl.app.data.InputLog.add("Medikationsplan aus Foto gelesen", *res.log.toTypedArray()); handle(raw) }
    }
    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok -> if (ok) photoUri?.let { fromPhoto(it) } }
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { fromPhoto(it) } }
    fun photo() {
        val f = java.io.File(ctx.cacheDir, "photos").apply { mkdirs() }.let { java.io.File(it, "medplan.jpg") }
        photoUri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        camera.launch(photoUri!!)
    }

    OutlinedButton(onClick = { pages = emptyMap(); choose = true }, enabled = !busy, modifier = modifier) { Text(if (busy) "Code wird gelesen …" else label) }

    if (choose) AlertDialog(onDismissRequest = { choose = false },
        title = { Text("Code des Medikationsplans lesen") },
        text = { Column {
            Text("Der quadratische Code oben rechts auf dem Plan ist sehr dicht. Am zuverlässigsten klappt ein Foto: Code groß ins Bild, gerade von oben, scharf und ohne Schatten.")
            Button(onClick = { choose = false; photo() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Foto aufnehmen") }
            OutlinedButton(onClick = { choose = false; gallery.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Bild aus der Galerie") }
            OutlinedButton(onClick = { choose = false; live() }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Live-Scanner") }
        } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { choose = false }) { Text("Abbrechen") } })

    if (askNext) {
        val total = pages.values.first().pages
        AlertDialog(onDismissRequest = { askNext = false },
            title = { Text("Seite ${pages.keys.sorted().joinToString(", ")} von $total gelesen") },
            text = { Text("Der Plan hat $total Seiten. Scanne jetzt den Code der nächsten Seite.") },
            confirmButton = { TextButton(onClick = { askNext = false; choose = true }) { Text("Nächste Seite lesen") } },
            dismissButton = { TextButton(onClick = { startReview() }) { Text("Nur diese übernehmen") } })
    }

    review?.let { list ->
        val names = remember(list) { mutableStateListOf<String>().apply { addAll(list.map { it.name }) } }
        val keep = remember(list) { mutableStateListOf<Boolean>().apply { addAll(list.map { true }) } }
        AlertDialog(onDismissRequest = { review = null },
            title = { Text("Medikationsplan: ${list.size} Einträge") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (list.isEmpty()) Text("Im Code stehen keine Medikamente.")
                    if (list.any { it.name.isBlank() }) Muted("Bei manchen Einträgen steht im Code nur die PZN, nicht der Name. Schreib ihn bitte einmal vom Plan ab – beim nächsten Scan kennt die App ihn.")
                    list.forEachIndexed { i, m ->
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 10.dp)) {
                            Checkbox(keep[i], { keep[i] = it })
                            Column(Modifier.weight(1f)) {
                                OutlinedTextField(names[i], { names[i] = it }, label = { Text("Name") }, singleLine = true, isError = keep[i] && names[i].isBlank(), modifier = Modifier.fillMaxWidth())
                                Muted(listOf(m.dose, m.kind, m.pzn.takeIf { it.isNotBlank() }?.let { "PZN $it" }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "))
                                if (m.note.isNotBlank()) Muted(m.note, maxLines = 3)
                                if (names[i].isBlank() && m.pzn.isNotBlank()) Text("Name nachschlagen", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(top = 2.dp).clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Pzn.searchUri(m.pzn))) } })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (list.indices.any { keep[it] && names[it].isBlank() }) {
                        Toast.makeText(ctx, "Bitte bei allen ausgewählten Einträgen einen Namen eintragen", Toast.LENGTH_SHORT).show(); return@TextButton
                    }
                    val res = list.indices.filter { keep[it] }.map { list[it].copy(name = names[it].trim()) }
                    de.bauchgefuehl.app.data.InputLog.add("Medikationsplan übernommen", *res.map { "• ${it.name} · ${it.dose} · ${it.kind}" }.toTypedArray())
                    onResult(res)
                    review = null; pages = emptyMap()
                }) { Text("Übernehmen") }
            },
            dismissButton = { TextButton(onClick = { review = null; pages = emptyMap() }) { Text("Abbrechen") } })
    }
}

/** Liste der Plan-Medikamente im Profil. */
@Composable
fun MedPlanList(plan: List<PlanMed>) {
    plan.forEach { m ->
        Column(Modifier.padding(top = 6.dp)) {
            Text(m.name, fontWeight = FontWeight.SemiBold)
            Muted(listOf(m.dose, m.kind).filter { it.isNotBlank() }.joinToString(" · "))
        }
    }
}
