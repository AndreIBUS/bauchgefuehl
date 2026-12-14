package de.bauchgefuehl.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import de.bauchgefuehl.app.ai.ClaudeAi
import de.bauchgefuehl.app.ai.ClaudeShare
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import android.content.Intent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import de.bauchgefuehl.app.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

private fun fmtUnits(u: Long) = "%,d".format(Locale.GERMANY, u)
private fun Double.g() = if (this >= 10) "${roundToInt()}" else "%.1f".format(Locale.GERMANY, this)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MealEditor(existing: Meal?, entries: List<Entry>, profile: Profile, repo: Repo, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts) }
    val h = LocalTime.now().hour
    var meal by remember { mutableStateOf(existing?.meal ?: when { h < 10 -> "Frühstück"; h < 15 -> "Mittagessen"; h < 21 -> "Abendessen"; else -> "Snack" }) }
    val items = remember { mutableStateListOf<Item>().apply { addAll(existing?.items ?: emptyList()) } }
    var tags by remember { mutableStateOf(existing?.tags?.toSet() ?: emptySet()) }
    var ean by remember { mutableStateOf(existing?.ean ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var fatManual by remember { mutableStateOf(existing?.fatManual?.g() ?: "") }
    var q by remember { mutableStateOf("") }
    var online by remember { mutableStateOf<List<OpenFoodFacts.Product>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    // Enzym zur Mahlzeit
    val linked = remember { existing?.let { m -> entries.filterIsInstance<Med>().firstOrNull { it.mealId == m.id } } }
    var enzCaps by remember { mutableStateOf(linked?.units?.let { u -> profile.enzUnits?.let { (u / it).toInt() } }) }
    // Optional: Medikament + Befinden
    var medOpen by remember { mutableStateOf(false) }
    var medName by remember { mutableStateOf("") }
    var medDose by remember { mutableStateOf("") }
    var moodOpen by remember { mutableStateOf(false) }
    var stress by remember { mutableIntStateOf(4) }
    var mood by remember { mutableIntStateOf(6) }
    var bloat by remember { mutableIntStateOf(2) }

    fun addItem(name: String, kcal100: Double, g: Double, fat100: Double?, t: List<String>) { items += Item(name, kcal100, g, fat100); tags = tags + t; q = ""; online = emptyList() }

    // KI-Erkennung (Foto, Verpackung, Text)
    val aiOn = remember { ClaudeAi.enabled(ctx) }
    var aiHidden by remember { mutableStateOf<List<String>>(emptyList()) }
    var packageMode by remember { mutableStateOf(false) }
    fun applyAi(r: ClaudeAi.AiMeal) {
        r.items.forEach { items += Item(it.name, it.kcal100, it.g, it.fat100) }
        tags = tags + r.tags; aiHidden = r.hidden; q = ""; online = emptyList()
        info = listOfNotNull(if (r.items.isEmpty()) "Nichts erkannt." else "Von Claude geschätzt – bitte Mengen prüfen.", r.hint.takeIf { it.isNotBlank() }).joinToString(" ")
    }
    fun runAi(label: String, block: suspend () -> ClaudeAi.AiMeal) = scope.launch {
        busy = true; info = "$label …"
        runCatching { block() }.onSuccess { applyAi(it) }.onFailure { info = it.message ?: "KI-Erkennung fehlgeschlagen." }
        busy = false
    }
    // Kostenloser Weg über die Claude-App (claude.ai-Konto): senden, Antwort kopieren, zurück
    var awaitingClaude by remember { mutableStateOf(false) }
    var noClaude by remember { mutableStateOf(false) }
    fun takeClaudeAnswer(silent: Boolean) {
        val t = ClaudeShare.pasted(ctx)
        if (t == null) { if (!silent) info = "In der Zwischenablage ist noch keine Antwort von Claude. Tippe in der Claude-App bei der Antwort auf Kopieren."; return }
        runCatching { ClaudeAi.parseMeal(t) }.onSuccess { applyAi(it); awaitingClaude = false }.onFailure { if (!silent) info = "Die kopierte Antwort ließ sich nicht lesen." }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(awaitingClaude) { if (awaitingClaude) takeClaudeAnswer(silent = true); onPauseOrDispose { } }
    fun viaClaudeApp(send: () -> Unit) {
        if (!ClaudeShare.installed(ctx)) { noClaude = true; return }
        send(); awaitingClaude = true
        info = "Claude antwortet in der Claude-App. Dort bei der Antwort auf Kopieren tippen und zurückkommen – die Werte werden übernommen."
    }
    fun readLabelOnDevice(uri: Uri) = scope.launch {
        busy = true; info = "Verpackung wird gelesen …"
        runCatching { LabelReader.read(ctx, uri) }.onSuccess { l ->
            tags = tags + l.tags
            if (l.kcal100 != null || l.fat100 != null) items += Item(q.trim().ifBlank { "Produkt (Foto)" }, l.kcal100 ?: 0.0, 100.0, l.fat100)
            info = when {
                l.text.isBlank() -> "Keine Schrift erkannt. Näher ran und scharf stellen."
                else -> listOfNotNull(
                    if (l.tags.isEmpty()) "Keine bekannten Auslöser gefunden." else "Erkannt: " + l.tags.joinToString(", ") { K.TAGS[it] ?: it } + ".",
                    if (l.kcal100 != null || l.fat100 != null) "Nährwerte pro 100 g übernommen – Name und Menge bitte anpassen." else null,
                    l.ingredients?.let { "Zutaten: ${it.take(200)}" })
                    .joinToString(" ")
            }
        }.onFailure { info = "Texterkennung nicht verfügbar (Google-Play-Dienste nötig)." }
        busy = false
    }
    fun analyzeUri(uri: Uri) {
        val pkg = packageMode
        if (!aiOn) {
            if (pkg) readLabelOnDevice(uri)
            else viaClaudeApp { runCatching { ClaudeShare.sendImage(ctx, ClaudeAi.loadJpeg(ctx, uri), false) }.onFailure { info = "Bild konnte nicht gelesen werden." } }
            return
        }
        runAi(if (pkg) "Verpackung wird gelesen" else "Foto wird ausgewertet") {
            val jpeg = ClaudeAi.loadJpeg(ctx, uri)
            if (pkg) ClaudeAi.mealFromPackage(ctx, jpeg) else ClaudeAi.mealFromPhoto(ctx, jpeg)
        }
    }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) photoUri?.let { analyzeUri(it) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { analyzeUri(it) } }
    fun shoot(pkg: Boolean) {
        packageMode = pkg
        val f = File(ctx.cacheDir, "photos").apply { mkdirs() }.let { File(it, "foto.jpg") }
        photoUri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        camera.launch(photoUri!!)
    }

    val fatCalc: Double? = if (items.any { it.fat100 != null }) items.sumOf { it.fat ?: 0.0 } else null
    val fatMissing = items.filter { it.fat100 == null }.map { it.name }
    var editIdx by remember { mutableStateOf<Int?>(null) }
    val fat = fatManual.toDoubleDe() ?: fatCalc
    val recCaps = fat?.let { profile.capsulesFor(it) }

    EditorScaffold(if (existing == null) "Mahlzeit" else "Mahlzeit bearbeiten", onDone,
        onDelete = existing?.let { { scope.launch { repo.delete(it.id); linked?.let { l -> repo.delete(l.id) }; onDone() } } },
        onSave = {
            if (items.isEmpty() && note.isBlank()) { Toast.makeText(ctx, "Füge mindestens ein Lebensmittel oder eine Notiz hinzu", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
            scope.launch {
                val ts = time.resolve()
                val m = Meal(existing?.id ?: newId(), ts, meal, items.toList(), tags.toList(), ean.trim(), note.trim(), fatManual.toDoubleDe())
                repo.save(m)
                if (profile.enzymeOn && enzCaps != null) {
                    val caps = enzCaps!!
                    repo.save(Med(linked?.id ?: newId(), ts, profile.enzName, "$caps × ${fmtUnits(profile.enzUnits!!)}", "zur Mahlzeit",
                        mealId = m.id, units = caps * profile.enzUnits, recUnits = recCaps?.let { it * profile.enzUnits }))
                } else if (linked != null) repo.delete(linked.id)
                if (medOpen && medName.isNotBlank()) repo.save(Med(ts = ts, name = medName.trim(), dose = medDose.trim(), kind = "bei Bedarf"))
                if (moodOpen) repo.save(Mood(ts = ts, stress = stress, mood = mood, sleepQ = null, note = if (bloat > 0) "Blähungen $bloat/10" else ""))
                onDone()
            }
        }) {
        ChipsSingle(K.MEALS, meal) { meal = it }
        TimeButton(time)

        Label("Lebensmittel")
        OutlinedTextField(q, { q = it }, label = { Text("Suchen oder Mahlzeit beschreiben") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            FilledTonalButton(onClick = {
                val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build()
                scope.launch {
                    val code = runCatching { GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue }.getOrNull() ?: return@launch
                    ean = code; busy = true; info = null
                    val p = runCatching { OpenFoodFacts.byBarcode(code) }
                    busy = false
                    p.onSuccess { prod ->
                        if (prod == null) info = "Produkt $code nicht in Open Food Facts. Trage es über die Suche ein oder ergänze es in der Open-Food-Facts-App."
                        else { addItem(prod.name, prod.kcal100, prod.portion, prod.fat100, prod.tags); info = prod.ingredients.takeIf { it.isNotBlank() }?.let { "Zutaten: $it" } }
                    }.onFailure { info = "Keine Verbindung zu Open Food Facts." }
                }
            }) { Text("Barcode scannen") }
            FilledTonalButton(enabled = q.length >= 3 && !busy, onClick = {
                scope.launch { busy = true; info = null; online = runCatching { OpenFoodFacts.search(q) }.getOrElse { info = "Online-Suche nicht erreichbar."; emptyList() }; busy = false
                    if (online.isEmpty() && info == null) info = "Nichts gefunden." }
            }) { Text("Online suchen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(enabled = !busy, onClick = { if (aiOn || ClaudeShare.installed(ctx)) shoot(false) else noClaude = true }) { Text("Foto vom Essen") }
            OutlinedButton(enabled = !busy, onClick = { shoot(true) }) { Text(if (aiOn) "Verpackung" else "Zutatenliste") }
        }
        Row {
            TextButton(enabled = !busy, onClick = { packageMode = false; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Essen aus Galerie") }
            TextButton(enabled = !busy, onClick = { packageMode = true; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (aiOn) "Verpackung aus Galerie" else "Zutatenliste aus Galerie") }
        }
        if (q.trim().length >= 3) TextButton(enabled = !busy, onClick = {
            val t = q.trim()
            if (aiOn) runAi("Beschreibung wird ausgewertet") { ClaudeAi.mealFromText(ctx, t) } else viaClaudeApp { ClaudeShare.sendText(ctx, ClaudeAi.promptText(t)) }
        }) { Text("„${q.trim().take(30)}“ mit KI auswerten") }
        if (awaitingClaude) Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = LocalExtra.current.soft)) {
            Column(Modifier.padding(12.dp)) {
                Text("Warte auf Claudes Antwort", fontWeight = FontWeight.SemiBold)
                Muted("In der Claude-App die Antwort kopieren (Kopieren-Symbol am Codeblock) und hierher zurückkehren.")
                Row {
                    TextButton(onClick = { takeClaudeAnswer(silent = false) }) { Text("Antwort übernehmen") }
                    TextButton(onClick = { awaitingClaude = false; info = null }) { Text("Abbrechen") }
                }
            }
        }
        if (noClaude) AlertDialog(onDismissRequest = { noClaude = false },
            confirmButton = { TextButton(onClick = { noClaude = false; ClaudeShare.openStore(ctx) }) { Text("Claude-App holen") } },
            dismissButton = { TextButton(onClick = { noClaude = false }) { Text("Schließen") } },
            title = { Text("Auswertung mit Claude") },
            text = { Text("Kostenlos geht es mit der Claude-App und einem claude.ai-Konto: Die App schickt Foto oder Beschreibung mit fertiger Anweisung an Claude, du kopierst die Antwort und kommst zurück.\n\nOhne Konto kostenlos: „Zutatenliste“ fotografieren – die App liest Zutaten, kcal und Fett direkt auf dem Handy.\n\nOptional, am bequemsten: eigener API-Schlüssel in Einstellungen → KI-Funktionen.") })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))

        val local = if (q.isBlank()) {
            entries.filterIsInstance<Meal>().sortedByDescending { it.ts }.flatMap { it.items }.distinctBy { it.name }.take(8)
                .map { K.Food(it.name, it.kcal100, it.g, it.fat100 ?: K.FOODS.firstOrNull { f -> f.name == it.name }?.fat100 ?: 0.0, K.FOODS.firstOrNull { f -> f.name == it.name }?.tags ?: emptyList()) }
        } else K.FOODS.filter { it.name.contains(q.trim(), ignoreCase = true) }.take(10)
        if (local.isNotEmpty() || online.isNotEmpty() || q.isNotBlank()) Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            if (q.isBlank() && local.isNotEmpty()) Muted("Zuletzt gegessen", Modifier.padding(start = 12.dp, top = 8.dp))
            local.forEach { f -> ResultRow(f.name, "${f.kcal100.roundToInt()} kcal · ${f.fat100.g()} g Fett /100 g") { addItem(f.name, f.kcal100, f.portion, f.fat100, f.tags) } }
            online.forEach { p -> ResultRow(p.name + if (p.brand.isNotBlank()) " · ${p.brand}" else "", "${p.kcal100.roundToInt()} kcal" + (p.fat100?.let { " · ${it.g()} g Fett" } ?: "") + " /100 g") { addItem(p.name, p.kcal100, p.portion, p.fat100, p.tags); ean = p.code } }
            if (q.isNotBlank() && local.none { it.name.equals(q.trim(), true) }) ResultRow("„${q.trim()}“ als eigenes Lebensmittel", "Nährwerte danach antippen und ergänzen") { addItem(q.trim(), 0.0, 100.0, null, K.tagsFromText(q)); editIdx = items.size - 1 }
        }
        info?.let { Muted(it, Modifier.padding(top = 8.dp)) }

        items.forEachIndexed { i, it ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f).clickable { editIdx = i }) {
                    Text(it.name, fontWeight = FontWeight.SemiBold)
                    Muted("${it.kcal.roundToInt()} kcal" + (it.fat?.let { f -> " · ${f.g()} g Fett" } ?: " · Fett unbekannt") + " · ✎")
                }
                NumField("g", it.g.roundToInt().toString(), { v -> items[i] = it.copy(g = v.toDoubleDe() ?: 0.0) }, Modifier.width(90.dp), decimal = false)
                IconButton(onClick = { items.removeAt(i) }) { Icon(Icons.Default.Close, "Entfernen") }
            }
        }
        if (items.isNotEmpty()) {
            Text("Gesamt etwa ${items.sumOf { it.kcal }.roundToInt()} kcal" + (fatCalc?.let { " · ${it.g()} g Fett" } ?: ""), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            if (fatMissing.isNotEmpty()) Muted("Ohne Fettangabe: ${fatMissing.joinToString(", ")} – antippen zum Ergänzen.")
        }
        editIdx?.let { i -> items.getOrNull(i)?.let { it0 ->
            var kc by remember(i) { mutableStateOf(if (it0.kcal100 > 0) it0.kcal100.roundToInt().toString() else "") }
            var ft by remember(i) { mutableStateOf(it0.fat100?.g() ?: "") }
            AlertDialog(onDismissRequest = { editIdx = null },
                title = { Text(it0.name) },
                text = { Column {
                    Muted("Werte pro 100 g (steht auf der Verpackung). Bei Getränken wie Espresso oder Tee ist Fett etwa 0.")
                    NumField("kcal pro 100 g", kc, { kc = it }, Modifier.fillMaxWidth().padding(top = 8.dp), decimal = false)
                    NumField("Fett pro 100 g", ft, { ft = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
                } },
                confirmButton = { TextButton(onClick = { items[i] = it0.copy(kcal100 = kc.toDoubleDe() ?: 0.0, fat100 = ft.toDoubleDe()); editIdx = null }) { Text("Übernehmen") } },
                dismissButton = { TextButton(onClick = { editIdx = null }) { Text("Abbrechen") } })
        } }

        Label("Enthaltene Auslöser")
        ChipsMulti(K.TAGS, tags) { t -> tags = if (t in tags) tags - t else tags + t }
        if (aiHidden.isNotEmpty()) Muted("Vielleicht versteckt enthalten (zum Übernehmen antippen): " + aiHidden.joinToString(", ") { K.TAGS[it] ?: it }, Modifier.padding(top = 6.dp).clickable { tags = tags + aiHidden; aiHidden = emptyList() })

        if (profile.enzymeOn) EnzymeCard(profile, fat, fatCalc, fatManual, { fatManual = it }, recCaps, enzCaps) { enzCaps = it }

        Section("Medikament dazu", medOpen) { medOpen = it }
        if (medOpen) {
            MedSuggestions(entries, profile, medName) { n, d -> medName = n; if (d != null) medDose = d }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(medName, { medName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1.4f))
                OutlinedTextField(medDose, { medDose = it }, label = { Text("Dosis") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            K.medEffect(medName)?.let { Muted("Hinweis: $it", Modifier.padding(top = 6.dp)) }
        }
        Section("Befinden dazu", moodOpen) { moodOpen = it }
        if (moodOpen) {
            LabeledSlider("Stress", stress, 1..10, { stress = it })
            LabeledSlider("Stimmung", mood, 1..10, { mood = it })
            LabeledSlider("Blähungen / Bauchgefühl", bloat, 0..10, { bloat = it })
        }

        Label("Weitere Angaben")
        OutlinedTextField(ean, { ean = it.filter(Char::isDigit) }, label = { Text("EAN (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun EnzymeCard(p: Profile, fat: Double?, fatCalc: Double?, fatManual: String, onFat: (String) -> Unit, rec: Int?, caps: Int?, onCaps: (Int?) -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text(p.enzName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            if (fat == null) Text("Fettmenge unbekannt. Trage sie unten ein, dann rechne ich die Dosis aus.", color = MaterialTheme.colorScheme.onPrimaryContainer)
            else {
                val units = (fat * p.enzPerG!!).roundToInt()
                Text("Empfehlung: ${rec ?: 0} Kapsel${if (rec == 1) "" else "n"}", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("${fat.g()} g Fett × ${fmtUnits(p.enzPerG.toLong())} Einheiten = ${fmtUnits(units.toLong())} Lipase-Einheiten", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            NumField(if (fatCalc != null) "Fett gesamt (g), berechnet ${fatCalc.g()}" else "Fett gesamt (g)", fatManual, onFat, Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Eingenommen", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onCaps(((caps ?: rec ?: 0) - 1).coerceAtLeast(0)) }) { Text("−", fontSize = 20.sp) }
                Text(caps?.let { "$it Kapsel${if (it == 1) "" else "n"}" } ?: "nicht eingetragen", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                OutlinedButton(onClick = { onCaps((caps ?: rec ?: 0) + 1) }) { Text("+", fontSize = 20.sp) }
            }
            if (caps == null && rec != null) TextButton(onClick = { onCaps(rec) }) { Text("Wie empfohlen genommen ($rec)") }
            if (caps != null && rec != null && caps != rec) Text(if (caps < rec) "Weniger als empfohlen." else "Mehr als empfohlen.", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp)
            Text("Berechnet mit deinem Faktor aus dem Profil. Die Dosis legt deine Ärztin oder dein Arzt fest.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Section(title: String, open: Boolean, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).clickable { onToggle(!open) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = open, onCheckedChange = onToggle)
    }
}

@Composable
private fun ResultRow(title: String, sub: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(title); Muted(sub)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MedSuggestions(entries: List<Entry>, profile: Profile, current: String, onPick: (String, String?) -> Unit) {
    val recent = entries.filterIsInstance<Med>().filter { it.mealId == null }.sortedByDescending { it.ts }.distinctBy { it.name.lowercase() }.take(5)
    val regular = profile.meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
    val common = if (current.length >= 2) K.COMMON_MEDS.filter { it.contains(current, true) } else emptyList()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        recent.forEach { m -> AssistChip(onClick = { onPick(m.name, m.dose) }, label = { Text(m.name + if (m.dose.isNotBlank()) " · ${m.dose}" else "") }) }
        (regular + common).filter { n -> recent.none { it.name.equals(n, true) } }.distinct().take(8).forEach { n -> AssistChip(onClick = { onPick(n, null) }, label = { Text(n) }) }
    }
}

@Composable
fun StoolEditor(existing: Stool?, repo: Repo, onDone: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts) }
    var b by remember { mutableIntStateOf(existing?.bristol ?: 4) }
    var urg by remember { mutableIntStateOf(existing?.urgency ?: 3) }
    var pain by remember { mutableIntStateOf(existing?.pain ?: 0) }
    var bloat by remember { mutableIntStateOf(existing?.bloating ?: 2) }
    var flags by remember { mutableStateOf(existing?.flags?.toSet() ?: emptySet()) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    val empty = "ohne" in flags
    var duration by remember { mutableStateOf(existing?.duration?.toString() ?: "") }
    var calm by remember { mutableStateOf(existing?.calm) }
    // Stoppuhr: Startzeit überlebt das Verlassen der App
    val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var timerStart by remember { mutableLongStateOf(if (existing == null) sp.getLong("stool_timer", 0L) else 0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timerStart) { while (timerStart > 0) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    fun stopTimer() { duration = (((System.currentTimeMillis() - timerStart) / 60_000L).toInt().coerceAtLeast(1)).toString(); timerStart = 0; sp.edit().remove("stool_timer").apply() }
    EditorScaffold(if (empty) "Toilettengang" else "Stuhlgang", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        scope.launch {
            if (timerStart > 0) stopTimer()
            repo.save(Stool(existing?.id ?: newId(), time.resolve(), b, urg, pain, bloat, flags.toList(), note.trim(), duration.toIntOrNull(), calm))
            if ("blut" in flags) Toast.makeText(ctx, "Gespeichert. Blut im Stuhl bitte ärztlich abklären lassen.", Toast.LENGTH_LONG).show()
            onDone()
        }
    }) {
        TimeButton(time)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Ohne Erfolg", fontWeight = FontWeight.SemiBold)
                Muted("Nur Drang, z. B. vorsorglich vor dem Losgehen")
            }
            Switch(empty, { on -> flags = if (on) flags + "ohne" else flags - "ohne" })
        }
        if (!empty) {
            Label("Bristol-Stuhlformen-Skala")
            BristolPicker(b) { b = it }
            K.BRISTOL[b - 1].let { Muted("Typ ${it.first}: ${it.second} (${it.third})", Modifier.padding(top = 6.dp)) }
        }
        LabeledSlider(if (empty) "Wie stark war der Drang?" else "Dringlichkeit", urg, 0..10, { urg = it })
        Label("Sitzung")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (timerStart > 0) {
                val sec = ((now - timerStart) / 1000).coerceAtLeast(0)
                Text("%d:%02d".format(sec / 60, sec % 60), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Button(onClick = { stopTimer() }) { Text("Fertig") }
            } else {
                NumField("Dauer (Min.)", duration, { duration = it }, Modifier.weight(1f), decimal = false)
                if (existing == null) OutlinedButton(onClick = { timerStart = System.currentTimeMillis(); sp.edit().putLong("stool_timer", timerStart).apply() }) { Text("Stoppuhr starten") }
            }
        }
        if (timerStart > 0) Muted("Läuft weiter, auch wenn du die App verlässt. Mit „Fertig“ oder „Speichern“ stoppen.")
        Label("Bis wieder Ruhe im Darm war")
        val calmOpts = linkedMapOf(0 to "sofort", 20 to "bis 30 Min.", 45 to "30–60 Min.", 90 to "über 1 Std.")
        ChipsSingle(calmOpts.values.toList(), calm?.let { calmOpts[it] } ?: "") { v -> val k = calmOpts.entries.first { it.value == v }.key; calm = if (calm == k) null else k }
        Muted("Optional – auch später nachtragbar.")
        LabeledSlider("Bauchschmerz", pain, 0..10, { pain = it })
        LabeledSlider("Blähungen", bloat, 0..10, { bloat = it })
        Label("Auffälligkeiten")
        ChipsMulti(K.SFLAGS.filterKeys { it != "ohne" && (!empty || it in setOf("krampf", "schleim", "blut")) }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
fun MoodEditor(existing: Mood?, profile: Profile, repo: Repo, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts) }
    var stress by remember { mutableIntStateOf(existing?.stress ?: 4) }
    var mood by remember { mutableIntStateOf(existing?.mood ?: 6) }
    var sleepOn by remember { mutableStateOf(existing?.sleepQ != null || (existing == null && LocalTime.now().hour < 11)) }
    var sleepQ by remember { mutableIntStateOf(existing?.sleepQ ?: 6) }
    var sleepH by remember { mutableStateOf(existing?.sleepH?.toString()?.replace('.', ',') ?: "") }
    var steps by remember { mutableStateOf(existing?.steps?.toString() ?: "") }
    var hr by remember { mutableStateOf(existing?.hr?.toString() ?: "") }
    var weight by remember { mutableStateOf(existing?.weight?.toString()?.replace('.', ',') ?: "") }
    var flags by remember { mutableStateOf(existing?.flags?.toSet() ?: emptySet()) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var anxOn by remember { mutableStateOf(existing?.anx != null) }
    var anx by remember { mutableIntStateOf(existing?.anx ?: 5) }
    EditorScaffold("Befinden", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        scope.launch {
            repo.save(Mood(existing?.id ?: newId(), time.resolve(), stress, mood, if (sleepOn) sleepQ else null, sleepH.toDoubleDe(), steps.toLongOrNull(),
                hr.toIntOrNull(), weight.toDoubleDe(), flags.toList(), note.trim(), if (anxOn) anx else null))
            onDone()
        }
    }) {
        TimeButton(time)
        LabeledSlider("Stress", stress, 1..10, { stress = it }, "entspannt", "sehr gestresst")
        LabeledSlider("Stimmung", mood, 1..10, { mood = it }, "schlecht", "sehr gut")
        Label("Steht etwas an?")
        ChipsMulti(K.OUTINGS, flags) { f -> flags = if (f in flags) flags - f else flags + f; if (f in flags) anxOn = true }
        Section("Sorge, ob und wo ich zur Toilette kann", anxOn) { anxOn = it }
        if (anxOn) LabeledSlider("Sorge", anx, 0..10, { anx = it }, "keine", "sehr groß")
        Section("Schlaf letzte Nacht bewerten", sleepOn) { sleepOn = it }
        if (sleepOn) LabeledSlider("Schlafqualität", sleepQ, 1..10, { sleepQ = it })
        Label("Optional, falls nicht aus Health Connect")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Schlaf (Std.)", sleepH, { sleepH = it }, Modifier.weight(1f))
            NumField("Schritte", steps, { steps = it }, Modifier.weight(1f), decimal = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumField("Ruhepuls", hr, { hr = it }, Modifier.weight(1f), decimal = false)
            NumField("Gewicht (kg)", weight, { weight = it }, Modifier.weight(1f))
        }
        Label("Sonstiges")
        ChipsMulti(K.OFLAGS.filterKeys { it !in K.OUTINGS && (it != "periode" || profile.sex != "m") }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
fun MedEditor(existing: Med?, entries: List<Entry>, profile: Profile, repo: Repo, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var dose by remember { mutableStateOf(existing?.dose ?: "") }
    var kind by remember { mutableStateOf(existing?.kind?.ifBlank { null } ?: "bei Bedarf") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var pzn by remember { mutableStateOf(existing?.pzn ?: "") }
    var pznInfo by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val known = remember(entries) { entries.filterIsInstance<Med>().filter { it.pzn.isNotBlank() }.sortedByDescending { it.ts } }
    fun applyPzn(p: String) {
        pzn = p
        val prev = known.firstOrNull { it.pzn == p }
        pznInfo = if (prev != null) { if (name.isBlank()) name = prev.name; if (dose.isBlank()) dose = prev.dose; "Bekannt: ${prev.name}" }
            else "PZN $p erkannt. Name und Dosis bitte einmal eintragen – beim nächsten Scan werden sie übernommen."
    }
    EditorScaffold("Medikament", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        if (name.isBlank()) { Toast.makeText(ctx, "Bitte einen Namen eingeben", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
        val p = if (pzn.isBlank()) "" else Pzn.normalize(pzn)?.takeIf(Pzn::valid)
        if (p == null) { Toast.makeText(ctx, "Die PZN ist ungültig (Prüfziffer passt nicht)", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
        scope.launch { repo.save((existing ?: Med(ts = 0, name = "", dose = "", kind = "")).copy(id = existing?.id ?: newId(), ts = time.resolve(), name = name.trim(), dose = dose.trim(), kind = kind, note = note.trim(), pzn = p)); onDone() }
    }) {
        TimeButton(time)
        Label("Name")
        MedSuggestions(entries, profile, name) { n, d -> name = n; if (d != null) dose = d
            if (pzn.isBlank()) known.firstOrNull { it.name.equals(n, true) }?.let { pzn = it.pzn } }
        OutlinedTextField(name, { name = it }, label = { Text("z. B. Buscopan, Loperamid, Flohsamen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dose, { dose = it }, label = { Text("Dosis, z. B. 10 mg oder 1 Tablette") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Label("PZN (Pharmazentralnummer)")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(pzn, { pzn = it.filter { c -> c.isDigit() }.take(8); pznInfo = null }, label = { Text("8 Ziffern, optional") }, singleLine = true,
                isError = pzn.length >= 7 && !Pzn.valid(pzn),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = {
                val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_CODE_39, Barcode.FORMAT_EAN_13).build()
                scope.launch {
                    val raw = runCatching { GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue }.getOrNull() ?: return@launch
                    val p = Pzn.fromScan(raw)
                    if (p != null) applyPzn(p) else pznInfo = "In diesem Code steckt keine PZN. Scanne den quadratischen Data-Matrix-Code oder den Strichcode mit „PZN“ darunter."
                }
            }) { Text("Scannen") }
        }
        if (pzn.length >= 7 && !Pzn.valid(pzn)) Muted("Prüfziffer passt nicht – bitte Ziffern kontrollieren.")
        pznInfo?.let { Muted(it, Modifier.padding(top = 4.dp)) }
        if (Pzn.valid(pzn)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            val p = Pzn.normalize(pzn)!!
            OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Pzn.searchUri(p))) } }) { Text("Wirkstoff nachschlagen") }
            OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Pzn.searchUri(p, leaflet = true))) } }) { Text("Beipackzettel") }
        }
        Label("Einnahme")
        ChipsSingle(listOf("bei Bedarf", "regelmäßig", "zur Mahlzeit"), kind) { kind = it }
        K.medEffect(name)?.let {
            Surface(shape = RoundedCornerShape(12.dp), color = LocalExtra.current.soft, modifier = Modifier.padding(top = 12.dp)) { Text("Hinweis: $it", Modifier.padding(12.dp), fontSize = 14.sp) }
        }
        OutlinedTextField(note, { note = it }, label = { Text("Wirkung, Nebenwirkungen") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}
