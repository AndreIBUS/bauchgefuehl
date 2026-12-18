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
    // Namen vom Ausdruck (Texterkennung), je Seite; im Prüfdialog bearbeitbar
    var ocrByPage by remember { mutableStateOf<Map<Int, List<String?>>>(emptyMap()) }
    val names = remember { mutableStateListOf<String>() }
    val fromPaper = remember { mutableStateListOf<Boolean>() }
    val keep = remember { mutableStateListOf<Boolean>() }

    fun startReview() {
        val sorted = pages.toSortedMap()
        val all = sorted.values.flatMap { it.meds }
        val ocr = sorted.flatMap { (pg, p) -> ocrByPage[pg] ?: p.meds.map { null } }
        val list = MedPlan.fillNames(all, known, old)
        names.clear(); fromPaper.clear(); keep.clear()
        list.forEachIndexed { i, m ->
            val o = ocr.getOrNull(i)?.takeIf { m.name.isBlank() }
            names += m.name.ifBlank { o ?: "" }; fromPaper += o != null; keep += true
        }
        review = list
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
        } else {
            de.bauchgefuehl.app.data.InputLog.add("Medikationsplan aus Foto gelesen", *res.log.toTypedArray())
            // Ist auf dem Foto auch die Tabelle zu sehen, gleich die Namen mitlesen
            MedPlan.parse(raw)?.let { p ->
                runCatching { de.bauchgefuehl.app.data.PlanOcr.boxes(ctx, uri) }.getOrNull()?.let { bx ->
                    val n = de.bauchgefuehl.app.data.PlanOcr.names(bx, p.meds)
                    ocrByPage = ocrByPage + (p.page to n)
                    de.bauchgefuehl.app.data.InputLog.add("Namen vom Ausdruck (Seite ${p.page})", "${bx.size} Textzeilen erkannt", *n.mapIndexed { i, s -> "${i + 1}. ${s ?: "–"}" }.toTypedArray())
                }
            }
            handle(raw)
        }
    }
    fun readNames(uri: android.net.Uri) = scope.launch {
        val list = review ?: return@launch
        busy = true
        val bx = runCatching { de.bauchgefuehl.app.data.PlanOcr.boxes(ctx, uri) }.getOrNull().orEmpty()
        busy = false
        // Nur die noch leeren Einträge; Zuordnung über Grund und Reihenfolge
        val open = list.indices.filter { names[it].isBlank() }
        val n = de.bauchgefuehl.app.data.PlanOcr.names(bx, list)
        var got = 0
        open.forEach { i -> n[i]?.let { names[i] = it; fromPaper[i] = true; got++ } }
        de.bauchgefuehl.app.data.InputLog.add("Namen vom Ausdruck nachgelesen", "${bx.size} Textzeilen, $got Namen übernommen", *n.mapIndexed { i, s -> "${i + 1}. ${s ?: "–"}" }.toTypedArray())
        Toast.makeText(ctx, if (got > 0) "$got Namen vom Ausdruck übernommen – bitte prüfen" else "Keine Namen erkannt. Den ganzen Plan gerade und scharf fotografieren, die Tabellenüberschrift muss mit drauf sein.", Toast.LENGTH_LONG).show()
    }
    var namesMode by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok -> if (ok) photoUri?.let { if (namesMode) readNames(it) else fromPhoto(it) } }
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { if (namesMode) readNames(it) else fromPhoto(it) } }
    fun photo() {
        val f = java.io.File(ctx.cacheDir, "photos").apply { mkdirs() }.let { java.io.File(it, "medplan.jpg") }
        photoUri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        camera.launch(photoUri!!)
    }

    OutlinedButton(onClick = { pages = emptyMap(); ocrByPage = emptyMap(); namesMode = false; choose = true }, enabled = !busy, modifier = modifier) { Text(if (busy) "Code wird gelesen …" else label) }

    if (choose) AlertDialog(onDismissRequest = { choose = false },
        title = { Text("Code des Medikationsplans lesen") },
        text = { Column {
            Text("Am zuverlässigsten klappt ein Foto: den ganzen Plan gerade von oben, scharf und ohne Schatten. Dann liest die App den Code oben rechts und die Namen aus der Tabelle. Wird der Code nicht erkannt, näher an den Code heran.")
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
            confirmButton = { TextButton(onClick = { askNext = false; namesMode = false; choose = true }) { Text("Nächste Seite lesen") } },
            dismissButton = { TextButton(onClick = { startReview() }) { Text("Nur diese übernehmen") } })
    }

    review?.let { list ->
        AlertDialog(onDismissRequest = { review = null },
            title = { Text("Medikationsplan: ${list.size} Einträge") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (list.isEmpty()) Text("Im Code stehen keine Medikamente.")
                    if (list.any { it.name.isBlank() }) Muted("Im Code steht bei Fertigarzneimitteln nur die PZN, nicht der Name. " +
                        (if (fromPaper.any { it }) "Mit „vom Ausdruck“ markierte Namen hat die App aus der Tabelle gelesen – bitte prüfen. " else "") +
                        "Fehlende Namen vom Plan abschreiben oder vom Ausdruck lesen lassen – beim nächsten Scan kennt die App sie.")
                    if (list.indices.any { names.getOrNull(it).isNullOrBlank() }) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        OutlinedButton(enabled = !busy, onClick = { namesMode = true; photo() }) { Text(if (busy) "Liest …" else "Namen vom Ausdruck lesen") }
                        TextButton(enabled = !busy, onClick = { namesMode = true; gallery.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Galerie") }
                    }
                    list.forEachIndexed { i, m ->
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 10.dp)) {
                            Checkbox(keep[i], { keep[i] = it })
                            Column(Modifier.weight(1f)) {
                                OutlinedTextField(names[i], { names[i] = it; fromPaper[i] = false }, label = { Text(if (fromPaper[i]) "Name (vom Ausdruck, bitte prüfen)" else "Name") }, singleLine = true, isError = keep[i] && names[i].isBlank(), modifier = Modifier.fillMaxWidth())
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
