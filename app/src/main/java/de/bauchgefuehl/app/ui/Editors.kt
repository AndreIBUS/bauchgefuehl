package de.bauchgefuehl.app.ui

import androidx.compose.material.icons.filled.Share

import androidx.compose.foundation.border

import androidx.compose.ui.draw.clip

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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.format.DateTimeFormatter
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
import kotlin.math.roundToLong
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

internal fun fmtUnits(u: Long) = "%,d".format(Locale.GERMANY, u)
private fun Double.g() = if (this >= 10) "${roundToInt()}" else "%.1f".format(Locale.GERMANY, this)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MealEditor(existing: Meal?, entries: List<Entry>, profile: Profile, repo: Repo, dishes: List<Dish> = emptyList(), preset: String? = null, presetTs: Long? = null,
               dishMode: Boolean = false, dish: Dish? = null, template: Meal? = null, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts ?: presetTs) }
    val h = LocalTime.now().hour
    var meal by remember { mutableStateOf(existing?.meal ?: preset ?: when { h < 10 -> "Frühstück"; h < 15 -> "Mittagessen"; h < 21 -> "Abendessen"; else -> "Snack" }) }
    val items = remember { mutableStateListOf<Item>().apply { addAll(existing?.items ?: dish?.items ?: template?.items ?: emptyList()) } }
    var tags by remember { mutableStateOf(existing?.tags?.toSet() ?: dish?.tags?.toSet() ?: template?.tags?.toSet() ?: emptySet()) }
    // Gericht anlegen oder bearbeiten (ohne Mahlzeit): Name wird beim Speichern abgefragt
    var dishName by remember { mutableStateOf(dish?.name ?: "") }
    var askDishName by remember { mutableStateOf(false) }
    var ean by remember { mutableStateOf(existing?.ean ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var fatManual by remember { mutableStateOf((existing?.fatManual ?: template?.fatManual)?.g() ?: "") }
    var why by remember { mutableStateOf(existing?.why) }
    var hasty by remember { mutableStateOf(existing?.hasty ?: false) }
    var q by remember { mutableStateOf("") }
    var online by remember { mutableStateOf<List<OpenFoodFacts.Product>>(emptyList()) }
    // Favoriten (Herz): sofort lokal, gespeichert im Profil
    var favs by remember { mutableStateOf(profile.favs) }
    val favUse = remember(entries) { FavUse.counts(entries.filterIsInstance<Meal>()) }
    fun isFav(name: String) = Favorites.has(favs, name)
    // Marke übernommener Produkte (Barcode, Online-Suche), damit Favoriten sie behalten
    val brands = remember { mutableStateMapOf<String, String>() }
    fun toggleFav(it: Item, t: List<String>, code: String = "", brand: String = brands[it.name].orEmpty()) {
        val added = !isFav(it.name)
        favs = Favorites.toggle(favs, it, t, code, brand)
        val now = favs
        scope.launch { repo.saveProfile(repo.profileOnce().copy(favs = now)) }
        Toast.makeText(ctx, if (added) "♥ „${it.name}“ ist jetzt ein Favorit" else "„${it.name}“ aus den Favoriten entfernt", Toast.LENGTH_SHORT).show()
    }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    // Medikamente zur Mahlzeit (z. B. Pankreatin, Laktase)
    val linkedAll = remember { existing?.let { m -> entries.filterIsInstance<Med>().filter { it.mealId == m.id } } ?: emptyList() }
    fun linkedOf(mm: MealMed) = linkedAll.firstOrNull { mm.matches(it) }
    val takenMap = remember { mutableStateMapOf<String, Int>().apply { profile.mealMeds.forEach { mm -> linkedOf(mm)?.let { mm.taken(it) }?.let { put(mm.id, it) } } } }
    // Optional: Medikament + Befinden
    var medOpen by remember { mutableStateOf(false) }
    var medName by remember { mutableStateOf("") }
    var medDose by remember { mutableStateOf("") }
    var moodOpen by remember { mutableStateOf(false) }
    var stress by remember { mutableIntStateOf(4) }
    var mood by remember { mutableIntStateOf(6) }
    var bloat by remember { mutableIntStateOf(2) }

    fun addItem(it: Item, t: List<String>, how: String = "Hinzugefügt") {
        items += it.copy(tags = (it.tags + t).distinct()); tags = tags + t; q = ""; online = emptyList(); info = null
        InputLog.add("$how: ${it.name}", InputLog.item(it), t.takeIf { l -> l.isNotEmpty() }?.let { l -> "Auslöser übernommen: " + l.joinToString(", ") { k -> K.TAGS[k] ?: k } })
    }

    // KI-Erkennung (Foto, Verpackung, Text)
    val aiOn = remember { ClaudeAi.enabled(ctx) }
    var aiHidden by remember { mutableStateOf<List<String>>(emptyList()) }
    var packageMode by remember { mutableStateOf(false) }
    fun applyAi(r: ClaudeAi.AiMeal) {
        r.items.forEach { items += it.item() }
        InputLog.add("KI (${de.bauchgefuehl.app.ai.OtherAi.label(ctx)}) erkannt", *r.items.map { "• " + InputLog.item(it.item()) }.toTypedArray(),
            "Auslöser: " + r.tags.joinToString(", ") { K.TAGS[it] ?: it }, r.hidden.takeIf { it.isNotEmpty() }?.let { "Versteckt: " + it.joinToString(", ") }, r.hint.takeIf { it.isNotBlank() }?.let { "Hinweis: $it" })
        tags = tags + r.tags; aiHidden = r.hidden; q = ""; online = emptyList()
        info = listOfNotNull(if (r.items.isEmpty()) "Nichts erkannt." else "Von der KI (${de.bauchgefuehl.app.ai.OtherAi.label(ctx)}) geschätzt – bitte Mengen prüfen.", r.hint.takeIf { it.isNotBlank() }).joinToString(" ")
    }
    fun runAi(label: String, block: suspend () -> ClaudeAi.AiMeal) = scope.launch {
        busy = true; info = "$label …"
        runCatching { block() }.onSuccess { applyAi(it) }.onFailure { info = it.message ?: "KI-Erkennung fehlgeschlagen." }
        busy = false
    }
    // Kostenloser Weg über die Claude-App (claude.ai-Konto): senden, Antwort kopieren, zurück
    var awaitingClaude by remember { mutableStateOf(false) }
    var noClaude by remember { mutableStateOf(false) }
    fun takeClaudeAnswer(silent: Boolean, text: String? = null) {
        val t = text ?: ClaudeShare.pasted(ctx)
        if (t == null) { if (!silent) info = "In der Zwischenablage ist noch keine Antwort von Claude. Tippe in der Claude-App bei der Antwort auf Kopieren."; return }
        InputLog.add("Antwort aus der Claude-App eingefügt", t.take(3000))
        runCatching { ClaudeAi.parseMeal(t) }.onSuccess { applyAi(it); awaitingClaude = false }.onFailure { if (!silent) info = (it as? ClaudeAi.AiError)?.message ?: "Die kopierte Antwort ließ sich nicht lesen." }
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
            InputLog.add("Zutatenliste/Verpackung auf dem Handy gelesen",
                "Erkannter Text: ${l.text.take(2500)}",
                "Gelesen pro 100 g: kcal ${l.kcal100 ?: "?"}, F ${l.fat100 ?: "?"}, KH ${l.carb100 ?: "?"}, Zucker ${l.sugar100 ?: "?"}, E ${l.protein100 ?: "?"}",
                "Zutaten: ${l.ingredients ?: "(nicht gefunden)"}", InputLog.reasons(l.ingredients ?: l.text),
                l.sweet.takeIf { it.isNotEmpty() }?.let { "Süßungsmittel: " + it.joinToString(", ") })
            tags = tags + l.tags
            if (l.kcal100 != null || l.fat100 != null) items += Item(q.trim().ifBlank { "Produkt (Foto)" }, l.kcal100 ?: 0.0, 100.0, l.fat100, l.carb100, l.sugar100, l.protein100, l.sweet, l.polyol100, l.tags.distinct())
            info = when {
                l.text.isBlank() -> "Keine Schrift erkannt. Näher ran und scharf stellen."
                else -> listOfNotNull(
                    if (l.tags.isEmpty()) "Keine bekannten Auslöser gefunden." else "Erkannt: " + l.tags.joinToString(", ") { K.TAGS[it] ?: it } + ".",
                    l.sweet.takeIf { it.isNotEmpty() }?.let { "Süßungsmittel: ${it.joinToString(", ")}." },
                    if (l.kcal100 != null || l.fat100 != null) "Nährwerte pro 100 g übernommen – Name und Menge bitte anpassen." else null,
                    l.ingredients?.let { "Zutaten: ${it.take(200)}" })
                    .joinToString(" ")
            }
        }.onFailure { info = "Texterkennung nicht verfügbar (Google-Play-Dienste nötig)." }
        busy = false
    }
    // Offline-Fotoerkennung (auf dem Handy, ohne Internet)
    var visionHits by remember { mutableStateOf<List<FoodMap.Suggestion>?>(null) }
    var visionUri by remember { mutableStateOf<Uri?>(null) }
    var claudePhoto by remember { mutableStateOf(false) }
    var askVision by remember { mutableStateOf<Boolean?>(null) } // null = kein Dialog, sonst: aus Galerie?
    var dl by remember { mutableStateOf<Float?>(null) }
    val claudeOk = aiOn || ClaudeShare.installed(ctx)
    fun recognizeOffline(uri: Uri) = scope.launch {
        busy = true; info = "Foto wird auf dem Handy erkannt …"; visionHits = null; visionUri = uri
        runCatching { FoodVision.suggest(ctx, uri) }.onSuccess { s ->
            visionHits = s
            InputLog.add("Foto offline erkannt", *s.map { "• ${it.name} ${(it.conf * 100).roundToInt()} % (Modell: ${it.labels.joinToString(", ")})" }.toTypedArray())
            info = when {
                s.isEmpty() -> "Kein Gericht erkannt. Suche nach dem Namen" + if (claudeOk) " oder lass Claude genauer schauen." else "."
                s.first().conf < 0.25f -> "Unsicher – tippe an, was passt. Menge danach prüfen."
                else -> "Tippe an, was passt. Menge danach prüfen."
            }
        }.onFailure { info = "Offline-Erkennung fehlgeschlagen: ${it.message ?: "unbekannter Fehler"}" }
        busy = false
    }
    fun analyzeUri(uri: Uri) {
        val pkg = packageMode
        if (!pkg && !claudePhoto && FoodVision.ready(ctx)) { recognizeOffline(uri); return }
        claudePhoto = false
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
        packageMode = pkg; visionHits = null
        val f = File(ctx.cacheDir, "photos").apply { mkdirs() }.let { File(it, "foto.jpg") }
        photoUri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        camera.launch(photoUri!!)
    }

    val fatCalc: Double? = if (items.any { it.fat100 != null }) items.sumOf { it.fat ?: 0.0 } else null
    val fatMissing = items.filter { it.fat100 == null }.map { it.name }
    var editIdx by remember { mutableStateOf<Int?>(null) }
    var saveDish by remember { mutableStateOf(false) }
    val fat = fatManual.toDoubleDe() ?: fatCalc

    // Tippfehler korrigieren (außer, die Eingabe soll genau so gesucht werden)
    val vocab = remember(dishes) { FoodSearch.vocab(dishes) }
    var exactQ by remember { mutableStateOf("") }
    val corrected = remember(q, vocab, exactQ) { q.trim().takeIf { it.length >= 4 && it != exactQ }?.let { FoodSearch.correct(it, vocab) } }
    val sq = corrected ?: q.trim()
    // Online-Suche startet beim Tippen (kurz warten, bis die Eingabe ruht)
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(sq) {
        val t = sq; online = emptyList()
        if (t.length < 3 || Ingredients.split(q.trim()).isNotEmpty()) { searching = false; return@LaunchedEffect }
        searching = true; kotlinx.coroutines.delay(650)
        online = runCatching { OpenFoodFacts.search(t, Prefs.shopsFrom(ctx)) }.getOrElse { info = "Online-Suche nicht erreichbar."; emptyList() }
        searching = false
    }
    fun scanBarcode() {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build()
        scope.launch {
            val code = runCatching { GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue }.getOrNull() ?: return@launch
            ean = code; busy = true; info = null
            val p = runCatching { OpenFoodFacts.byBarcode(code) }
            busy = false
            p.onSuccess { prod ->
                if (prod == null) { info = "Produkt $code nicht in Open Food Facts. Suche nach dem Namen oder fotografiere die Zutatenliste."; InputLog.add("Barcode $code: nicht in Open Food Facts") }
                else {
                    InputLog.product("Barcode", prod); if (prod.brand.isNotBlank()) brands[prod.name] = prod.brand; addItem(prod.item(), prod.tags, "Vom Barcode übernommen")
                    // Codes mit 2 am Anfang vergeben Läden selbst (z. B. Lidl, Aldi) – in der Datenbank steht oft ein ganz anderes Produkt
                    val own = code.startsWith("2") && (code.length == 8 || code.length == 13)
                    info = listOfNotNull(
                        prod.warning?.let { "⚠ $it – bitte Name und Werte mit der Packung vergleichen." },
                        if (own) "Achtung: ladeneigener Barcode. In der Datenbank steht dazu „${prod.name}“${if (prod.brand.isNotBlank()) " (${prod.brand})" else ""} – das kann ein ganz anderes Produkt sein. Bitte Name und Werte mit der Packung vergleichen." else null,
                        prod.ingredients.takeIf { it.isNotBlank() }?.let { "Zutaten: $it" }).joinToString("\n").ifBlank { null }
                }
            }.onFailure { info = "Keine Verbindung zu Open Food Facts."; InputLog.add("Barcode $code: keine Verbindung (${it.message})") }
        }
    }
    var galleryMenu by remember { mutableStateOf(false) }

    // Nach dem Hinzufügen zur neuen Zutat springen; Pfeil „Weiter suchen“ führt zurück zum Suchfeld
    val scroll = rememberScrollState()
    val searchReq = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val lastReq = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var prevCount by remember { mutableIntStateOf(items.size) }
    LaunchedEffect(items.size) {
        if (items.size > prevCount) { kotlinx.coroutines.delay(150); runCatching { lastReq.bringIntoView() } }
        prevCount = items.size
    }
    EditorScaffold(if (dishMode) (if (dish == null) "Neues Gericht" else "Gericht bearbeiten") else if (existing == null) "Mahlzeit" else "Mahlzeit bearbeiten", onDone,
        scroll = scroll,
        onDelete = if (dishMode) dish?.let { { scope.launch { repo.delete(it.id); onDone() } } } else existing?.let { { scope.launch { repo.delete(it.id); linkedAll.forEach { l -> repo.delete(l.id) }; onDone() } } },
        onSave = {
            if (dishMode) {
                if (items.isEmpty()) { Toast.makeText(ctx, "Füge mindestens eine Zutat hinzu", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
                askDishName = true; return@EditorScaffold
            }
            if (items.isEmpty() && note.isBlank()) { Toast.makeText(ctx, "Füge mindestens ein Lebensmittel oder eine Notiz hinzu", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
            scope.launch {
                val ts = time.resolve()
                val m = Meal(existing?.id ?: newId(), ts, meal, items.toList(), tags.filter { meal == "Getränk" || it !in K.DRINK_TAGS }, ean.trim(), note.trim(), fatManual.toDoubleDe(),
                    why.takeIf { meal != "Getränk" }, hasty && meal != "Getränk")
                repo.save(m)
                InputLog.meal(m, de.bauchgefuehl.app.logic.Intake.day(listOf(m)))
                for (mm in profile.mealMeds) {
                    val n = takenMap[mm.id]; val old = linkedOf(mm)
                    if (n != null) {
                        val rec = mm.piecesFor(MealMeds.amount(mm.basis, m))
                        repo.save(Med(old?.id ?: newId(), ts, mm.name, mm.unitsPiece?.let { "$n × ${fmtUnits(it)}" } ?: mm.pieces(n), "zur Mahlzeit",
                            mealId = m.id, units = mm.unitsPiece?.let { n * it }, recUnits = rec?.let { r -> mm.unitsPiece?.let { r * it } },
                            medId = mm.id, count = n, recCount = rec))
                    } else if (old != null) repo.delete(old.id)
                }
                // Einträge zu Medikamenten, die nicht mehr im Profil stehen, bleiben erhalten
                if (medOpen && medName.isNotBlank()) repo.save(Med(ts = ts, name = medName.trim(), dose = medDose.trim(), kind = "bei Bedarf"))
                if (moodOpen) repo.save(Mood(ts = ts, stress = stress, mood = mood, sleepQ = null, note = if (bloat > 0) "Blähungen $bloat/10" else ""))
                onDone()
            }
        }) {
        if (dishMode && dish != null) OutlinedButton(onClick = { de.bauchgefuehl.app.logic.DishShare.share(ctx, dish.copy(items = items.toList())) }, modifier = Modifier.padding(top = 4.dp)) {
            Icon(androidx.compose.material.icons.Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Gericht teilen")
        }
        if (dishMode) Muted("Zutaten suchen, scannen oder fotografieren und Mengen anpassen. Beim Speichern gibst du dem Gericht einen Namen – danach steht es beim Eintragen unter „Meine Gerichte“.", Modifier.padding(top = 4.dp))
        else { MealTypeRow(meal) { meal = it }; TimeButton(time) }
        if (!dishMode && existing == null && items.isEmpty()) {
            val usual = remember(meal) { Usual.suggestions(entries.filterIsInstance<Meal>(), meal) }
            if (usual.isNotEmpty()) {
                Label("Schnell wie sonst")
                usual.forEach { sg ->
                    OutlinedCard(onClick = { items.addAll(sg.meal.items); tags = tags + sg.meal.tags; sg.meal.fatManual?.let { fatManual = it.g() } },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Column(Modifier.padding(10.dp)) { Text(sg.label, fontWeight = FontWeight.SemiBold); Muted(sg.text, maxLines = 2) }
                    }
                }
            }
        }
        if (askDishName) AlertDialog(onDismissRequest = { askDishName = false },
            title = { Text(if (items.size >= 2) "Name des Gerichts" else "Name des Lebensmittels") },
            text = { Column {
                OutlinedTextField(dishName, { dishName = it }, label = { Text("z. B. Pellkartoffeln mit Quark") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val m = Macros.of(items)
                Muted("${items.sumOf { it.g }.roundToInt()} g · ${m.kcal.roundToInt()} kcal" + (m.fat?.let { " · F ${it.roundToInt()} g" } ?: "") + " · " + items.joinToString(", ") { it.name }, Modifier.padding(top = 6.dp))
            } },
            confirmButton = { TextButton(onClick = {
                val n = dishName.trim().ifBlank { if (items.size == 1) items.first().name else "" }
                if (n.isBlank()) { Toast.makeText(ctx, "Bitte einen Namen eingeben", Toast.LENGTH_SHORT).show(); return@TextButton }
                val d = Dish(id = dish?.id ?: newId(), name = n, items = items.toList(), tags = tags.filter { it !in K.DRINK_TAGS })
                InputLog.add("Gericht ${if (dish == null) "angelegt" else "geändert"}: $n", *d.items.map { "• " + InputLog.item(it) }.toTypedArray())
                scope.launch { repo.saveDish(d); Toast.makeText(ctx, "„$n“ gespeichert", Toast.LENGTH_SHORT).show(); onDone() }
            }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { askDishName = false }) { Text("Abbrechen") } })

        // Suche wie bei Lifesum: ein Feld, Barcode rechts
        // Claudes Antwort lässt sich auch ins Suchfeld einfügen
        OutlinedTextField(q, { v -> if (de.bauchgefuehl.app.logic.DishShare.contains(v)) { q = ""; de.bauchgefuehl.app.logic.DishShare.decode(v)?.let { de.bauchgefuehl.app.logic.DishShare.pending.value = it }
                ?: Toast.makeText(ctx, "Der Gericht-Code ist unvollständig – bitte die ganze Nachricht kopieren.", Toast.LENGTH_LONG).show() }
            else if (ClaudeShare.isAnswer(v) && v.trim().startsWith("{") || v.contains("```") && ClaudeShare.isAnswer(v)) { q = ""; takeClaudeAnswer(false, v) } else q = v }, placeholder = { Text("Lebensmittel, Gericht oder Marke") }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Default.Close, "Leeren") } },
            shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp).bringIntoViewRequester(searchReq))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            ActionTile("barcode", "Barcode", Modifier.weight(1f), !busy) { scanBarcode() }
            ActionTile("camera", "Foto vom Essen", Modifier.weight(1f), !busy) { if (FoodVision.ready(ctx)) shoot(false) else askVision = false }
            ActionTile("label", if (aiOn) "Verpackung" else "Zutatenliste", Modifier.weight(1f), !busy) { shoot(true) }
            Box(Modifier.weight(1f)) {
                ActionTile("gallery", "Galerie", Modifier.fillMaxWidth(), !busy) { galleryMenu = true }
                DropdownMenu(galleryMenu, { galleryMenu = false }) {
                    DropdownMenuItem({ Text("Foto vom Essen") }, { galleryMenu = false; packageMode = false; visionHits = null
                        if (FoodVision.ready(ctx)) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else askVision = true })
                    DropdownMenuItem({ Text(if (aiOn) "Verpackung" else "Zutatenliste") }, { galleryMenu = false; packageMode = true; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                }
            }
        }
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
            text = { Text("Kostenlos geht es mit der Claude-App und einem claude.ai-Konto: Die App schickt Foto oder Beschreibung mit fertiger Anweisung an Claude, du kopierst die Antwort und kommst zurück.\n\nOhne Konto kostenlos: „Foto vom Essen“ erkennt Gerichte offline auf dem Handy, „Zutatenliste“ liest Zutaten und Nährwerte direkt auf dem Handy.\n\nOptional, am bequemsten: eigener API-Schlüssel in Einstellungen → KI-Funktionen.") })
        askVision?.let { fromGallery ->
            fun go(claude: Boolean) {
                askVision = null; claudePhoto = claude; packageMode = false
                if (fromGallery) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else shoot(false)
            }
            AlertDialog(onDismissRequest = { if (dl == null) askVision = null },
                title = { Text("Foto vom Essen") },
                text = {
                    Column {
                        Text("Kostenlos und ohne Internet: Die App erkennt das Gericht direkt auf dem Handy. Dafür wird einmalig das Erkennungsmodell geladen (${FoodVision.MB} MB, WLAN empfohlen). Das Foto bleibt auf dem Gerät.")
                        if (claudeOk) Text("Genauer, mit Mengen und mehreren Zutaten: Auswertung mit Claude.", Modifier.padding(top = 8.dp))
                        dl?.let { p -> LinearProgressIndicator({ p }, Modifier.fillMaxWidth().padding(top = 12.dp)); Muted("${(p * 100).roundToInt()} % geladen", Modifier.padding(top = 4.dp)) }
                    }
                },
                confirmButton = {
                    TextButton(enabled = dl == null, onClick = {
                        scope.launch {
                            dl = 0f
                            val r = runCatching { FoodVision.download(ctx) { p -> dl = p } }
                            dl = null
                            r.onSuccess { go(false) }.onFailure { askVision = null; info = it.message ?: "Download fehlgeschlagen." }
                        }
                    }) { Text("Laden (${FoodVision.MB} MB)") }
                },
                dismissButton = {
                    Row {
                        if (claudeOk) TextButton(enabled = dl == null, onClick = { go(true) }) { Text("Mit Claude") }
                        TextButton(enabled = dl == null, onClick = { askVision = null }) { Text("Abbrechen") }
                    }
                })
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        info?.let { Muted(it, Modifier.padding(top = 8.dp)) }
        visionHits?.let { hits ->
            VisionCard(hits, claudeOk,
                onPick = { sg -> sg.food?.let { addItem(it.item(), it.tags) }; visionHits = hits - sg; info = "${sg.name} übernommen – Menge bei Bedarf antippen und anpassen." },
                onSearch = { sg -> visionHits = null; q = sg.labels.first() },
                onClaude = { visionHits = null; visionUri?.let { u -> claudePhoto = true; packageMode = false; analyzeUri(u) } },
                onClose = { visionHits = null; info = null })
        }

        val t = q.trim()
        val multi = remember(t, dishes) { Ingredients.findAll(t, dishes) }
        if (multi.isNotEmpty()) {
            val found = multi.filter { it.item != null }
            val withAll = remember(t, dishes) { Ingredients.dishesWith(t, dishes) }.take(5)
            Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (withAll.isNotEmpty()) { ListHeader("Meine Gerichte mit diesen Zutaten"); withAll.forEach { d -> DishRow(d) { addItem(d.asItem(), d.tags) } } }
                ListHeader("${multi.size} Zutaten")
                multi.forEach { h ->
                    val it = h.item
                    if (it != null) ResultRow(it.name, "für „${h.part.text.take(30)}“ · " + (Portions.describe(it.name, it.g)?.let { d -> "$d · " } ?: "") +
                        "${it.g.roundToInt()} g · ${it.kcal.roundToInt()} kcal") { items += it.copy(tags = (it.tags + h.tags).distinct()); tags = tags + h.tags; info = "${it.name} übernommen."; InputLog.add("Zutat „${h.part.text}“ übernommen", InputLog.item(it)) }
                    else ResultRow("„${h.part.term.take(30)}“ – einzeln suchen", "nicht in der Liste, tippen für die Online-Suche", icon = false) { q = h.part.term }
                }
                if (found.isNotEmpty()) Button(onClick = {
                    found.forEach { h -> items += h.item!!.let { i -> i.copy(tags = (i.tags + h.tags).distinct()) }; tags = tags + h.tags }
                    InputLog.add("Mehrere Zutaten „$t“", *multi.map { h -> "• „${h.part.text}“ → " + (h.item?.let(InputLog::item) ?: "nicht gefunden") }.toTypedArray())
                    val missing = multi.filter { it.item == null }
                    q = ""; online = emptyList()
                    info = "${found.size} Zutaten übernommen – Mengen bitte prüfen." + if (missing.isNotEmpty()) " Nicht gefunden: " + missing.joinToString(", ") { it.part.term } + "." else ""
                }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) { Text(if (found.size == multi.size) "Alle ${found.size} übernehmen" else "${found.size} gefundene übernehmen") }
                Muted("Tipp: Mengen gleich mitschreiben, z. B. „4 Kartoffeln, 250 g Quark, Butter“.", Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                HorizontalDivider(Modifier.padding(top = 4.dp))
                ResultRow("Mit KI aufschlüsseln", "Die KI schätzt Mengen und Nährwerte der ganzen Mahlzeit", icon = false) {
                    if (aiOn) runAi("Beschreibung wird ausgewertet") { ClaudeAi.mealFromText(ctx, t) } else viaClaudeApp { ClaudeShare.sendText(ctx, ClaudeAi.promptText(t)) }
                }
            }
        } else if (t.isNotEmpty()) {
            val myHits = remember(sq, dishes) { FoodSearch.rank(sq, dishes, { it.name }, { d -> d.items.joinToString(" ") { it.name } }).take(5) }
            val baseHits = remember(sq) { FoodSearch.rank(sq, FoodSearch.LOCAL, { it.name }, { Produce.aliases(it.name) }).take(6) }
            val words = remember(q, corrected) { FoodSearch.contentWords(corrected ?: q) }
            val favHits = remember(sq, favs, meal) { FoodSearch.rank(sq, FavUse.sorted(favs, favUse, meal), { it.item.name }, { it.searchExtra }).take(6) }
            val shopSet = remember { Prefs.shopsFrom(ctx) }
            val favKeys = favHits.map { it.key }.toSet()
            fun shown(n: String) = Favorites.key(n) !in favKeys
            val (shopHits, otherOnline) = online.take(15).filter { shown(it.name) }.partition { p -> shopSet.isNotEmpty() && p.shops.any { it in shopSet } }
            @Composable fun OnlineRow(p: OpenFoodFacts.Product) =
                ResultRow(p.name, listOf(p.brand, p.store).filter { it.isNotBlank() }.distinct().joinToString(" · ").let { if (it.isBlank()) per100(p.item()) else "$it\n${per100(p.item())}" } +
                    (Fodmap.hint(p.name, p.tags)?.takeIf { Flags.fodmap.value }?.let { "\n$it" } ?: "") + (p.warning?.let { w -> "\n⚠ $w – Werte prüfen" } ?: ""),
                    fav = isFav(p.name), onFav = { toggleFav(p.item(), p.tags, p.code, p.brand) }) {
                    InputLog.product("Online-Suche „$t“", p); if (p.brand.isNotBlank()) brands[p.name] = p.brand; addItem(p.item(), p.tags, "Aus der Online-Suche übernommen"); ean = p.code
                }
            Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (corrected != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp)) {
                    Muted("Gesucht nach „$corrected“ (Tippfehler korrigiert).", Modifier.weight(1f))
                    TextButton(onClick = { exactQ = t }) { Text("Original suchen") }
                }
                // Reihenfolge: Favoriten, Produkte bevorzugter Märkte, eigene Gerichte, Lebensmittel, übrige Online-Treffer
                if (favHits.isNotEmpty()) { ListHeader("♥ Favoriten"); favHits.forEach { f -> FavRow(f, FavUse.hint(favUse, f), true, { toggleFav(f.item, f.tags) }) { addItem(f.item, f.tags, "Favorit übernommen"); if (f.ean.isNotBlank()) ean = f.ean } } }
                if (shopHits.isNotEmpty()) { ListHeader("Aus deinen Märkten"); shopHits.forEach { OnlineRow(it) } }
                myHits.filter { shown(it.name) }.takeIf { it.isNotEmpty() }?.let { mh -> ListHeader("Meine Gerichte & Lebensmittel"); mh.forEach { d -> DishRow(d, isFav(d.name), { toggleFav(d.asItem(), d.tags) }) { addItem(d.asItem(), d.tags) } } }
                baseHits.filter { shown(it.name) }.takeIf { it.isNotEmpty() }?.let { bh -> ListHeader("Lebensmittel"); bh.forEach { f -> ResultRow(f.name, per100(f.item()) + if (Flags.fodmap.value) "\n" + (Fodmap.hint(f.name, f.tags) ?: "FODMAP-arm") else "",
                    fav = isFav(f.name), onFav = { toggleFav(f.item(), f.tags) }) { addItem(f.item(), f.tags) } } }
                ListHeader((if (shopHits.isNotEmpty()) "Weitere online" else "Online") + " · Open Food Facts" + if (searching) " …" else "")
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))
                else if (online.isEmpty() && t.length >= 3) Muted("Nichts gefunden.", Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                else if (t.length < 3) Muted("Ab 3 Buchstaben wird online gesucht.", Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                otherOnline.forEach { OnlineRow(it) }
                HorizontalDivider(Modifier.padding(top = 4.dp))
                if (words.size >= 2 && ',' !in t) ResultRow("Als einzelne Zutaten eintragen", words.joinToString(", ") + " – jede Zutat mit eigener Menge", icon = false) { q = words.joinToString(", ") }
                if (t.length >= 3) ResultRow("„${t.take(40)}“ mit KI aufschlüsseln", "Für ganze Mahlzeiten, z. B. „Pasta Bolognese mit Parmesan“", icon = false) {
                    if (aiOn) runAi("Beschreibung wird ausgewertet") { ClaudeAi.mealFromText(ctx, t) } else viaClaudeApp { ClaudeShare.sendText(ctx, ClaudeAi.promptText(t)) }
                }
                ResultRow("„${t.take(40)}“ selbst eintragen", "Nährwerte von der Packung eingeben", icon = false) { addItem(Item(t, 0.0, 100.0, null), K.tagsFromText(t)); editIdx = items.size - 1 }
            }
        } else {
            val recent = remember(entries) { entries.filterIsInstance<Meal>().filter { it.id != existing?.id && !it.id.startsWith("water-") }.sortedByDescending { it.ts }
                .flatMap { it.items }.distinctBy { it.name.lowercase() }.take(12) }
            // Drei Reiter nebeneinander (wie Tabellenblätter): erst zu, ein Tipp klappt die Liste auf
            var sheet by remember { mutableStateOf<String?>(null) }
            val tabs = listOfNotNull(
                ("fav" to "♥ Favoriten" to favs.size).takeIf { favs.isNotEmpty() },
                ("my" to "Gerichte" to dishes.size).takeIf { dishes.isNotEmpty() },
                ("recent" to "Zuletzt" to recent.size).takeIf { recent.isNotEmpty() })
            if (tabs.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { (kl, n) -> val (k, l) = kl; val on = sheet == k
                        Surface(onClick = { sheet = if (on) null else k }, modifier = Modifier.weight(1f),
                            shape = if (on) RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp) else RoundedCornerShape(14.dp),
                            color = if (on) LocalExtra.current.soft else MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Column(Modifier.padding(vertical = 10.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(l, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified, maxLines = 1, softWrap = false,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("$n", fontSize = 13.sp, color = LocalExtra.current.muted)
                            }
                        }
                    }
                }
                if (sheet != null) Surface(color = LocalExtra.current.soft, shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(start = 8.dp, end = 4.dp, bottom = 6.dp)) {
                        when (sheet) {
                            "fav" -> {
                                if (favUse.isNotEmpty()) Muted("Sortiert passend zu: $meal", Modifier.padding(start = 4.dp, top = 6.dp))
                                FavUse.sorted(favs, favUse, meal).forEach { f -> FavRow(f, FavUse.hint(favUse, f), true, { toggleFav(f.item, f.tags) }) { addItem(f.item, f.tags, "Favorit übernommen"); if (f.ean.isNotBlank()) ean = f.ean } }
                            }
                            "my" -> dishes.forEach { d -> DishRow(d, isFav(d.name), { toggleFav(d.asItem(), d.tags) }) { addItem(d.asItem(), d.tags) } }
                            else -> recent.forEach { r -> val rt = K.FOODS.firstOrNull { f -> f.name == r.name }?.tags ?: K.tagsFromText(r.name)
                                ResultRow(r.name, (Portions.describe(r.name, r.g)?.let { "$it · " } ?: "") + "${r.g.roundToInt()} g · ${r.kcal.roundToInt()} kcal",
                                    fav = isFav(r.name), onFav = { toggleFav(r, rt) }) { addItem(r, rt) } }
                        }
                    }
                }
            }
        }

        // Auswahl
        if (items.isNotEmpty()) Card(Modifier.fillMaxWidth().padding(top = 14.dp), colors = CardDefaults.cardColors(containerColor = LocalExtra.current.soft, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)) {
                Text(if (dishMode) "Zutaten" else meal, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                items.forEachIndexed { i, it ->
                    // Dezente Trennlinie zwischen den Positionen
                    if (i > 0) HorizontalDivider(Modifier.padding(top = 8.dp, end = 8.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp).then(if (i == items.size - 1) Modifier.bringIntoViewRequester(lastReq) else Modifier)) {
                        Column(Modifier.weight(1f).clickable { editIdx = i }) {
                            Text(it.name, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Muted("${it.kcal.roundToInt()} kcal" + (it.fat?.let { f -> " · F ${f.g()} g" } ?: " · Fett ?") + " · ✎")
                        }
                        key(i, it.name) { GramField("g", it.g, { g -> items[i] = items[i].copy(g = g) }, Modifier.width(84.dp)) }
                        HeartButton(isFav(it.name)) { toggleFav(it, K.FOODS.firstOrNull { f -> f.name == it.name }?.tags ?: K.tagsFromText(it.name), if (items.size == 1) ean else "") }
                        IconButton(onClick = { items.removeAt(i) }) { Icon(Icons.Default.Close, "Entfernen") }
                    }
                    PortionRow(it) { g -> items[i] = it.copy(g = g) }
                    if (Flags.fodmap.value) FodmapItemLine(it)
                    dishes.firstOrNull { d -> d.items.size > 1 && d.name == it.name }?.let { d ->
                        TextButton(onClick = {
                            val f = if (d.grams > 0) it.g / d.grams else 1.0
                            items.removeAt(i); items.addAll(i, d.items.map { c -> c.copy(g = (c.g * f * 10).roundToInt() / 10.0) })
                            info = "„${d.name}“ in ${d.items.size} Zutaten aufgeteilt – Mengen gelten nur für heute, das gespeicherte Gericht bleibt gleich."
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Zutaten einzeln anpassen", fontSize = 13.sp) }
                    }
                    Nutrition.check(it)?.let { iss ->
                        Column(Modifier.padding(end = 8.dp, top = 2.dp)) {
                            Text("⚠ ${iss.text}", color = LocalExtra.current.warn, fontSize = 13.sp, lineHeight = 18.sp)
                            Row {
                                iss.fix?.let { f -> TextButton(onClick = { InputLog.add("Richtwerte übernommen (${f.name})", "Hinweis war: ${iss.text}", "vorher: " + InputLog.item(it)); items[i] = Nutrition.apply(it, f) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Richtwerte übernehmen", fontSize = 13.sp) } }
                                TextButton(onClick = { q = it.name }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Suchen", fontSize = 13.sp) }
                                TextButton(onClick = { editIdx = i }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Selbst eintragen", fontSize = 13.sp) }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp, end = 8.dp))
                MacroSummary(Macros.of(items), Modifier.padding(top = 8.dp, end = 8.dp))
                if (Flags.fodmap.value) FodmapMealCard(items.toList())
                if (fatMissing.isNotEmpty()) Muted("Ohne Fettangabe: ${fatMissing.joinToString(", ")} – antippen zum Ergänzen.", Modifier.padding(top = 4.dp))
                if (!dishMode) TextButton(onClick = { saveDish = true }) { Text(if (items.size >= 2) "Zu Gericht zusammenfassen und speichern …" else "Als eigenes Lebensmittel speichern …") }
            }
        }
        editIdx?.let { i -> items.getOrNull(i)?.let { it0 ->
            ItemEditDialog(it0, onDismiss = { editIdx = null }, onSave = { InputLog.add("Werte von Hand geändert", "vorher: " + InputLog.item(it0), "nachher: " + InputLog.item(it)); items[i] = it; editIdx = null },
                onSaveAsFood = { it2 -> scope.launch { repo.saveDish(Dish(name = it2.name, items = listOf(it2), tags = K.tagsFromText(it2.name)))
                    Toast.makeText(ctx, "„${it2.name}“ gespeichert", Toast.LENGTH_SHORT).show() } })
        } }
        if (saveDish) SaveDishDialog(items.toList(), onDismiss = { saveDish = false }) { name, combine ->
            val d = Dish(name = name, items = items.toList(), tags = tags.filter { it !in K.DRINK_TAGS })
            scope.launch { repo.saveDish(d) }
            if (combine) { items.clear(); items += d.asItem().copy(tags = d.tags) }
            saveDish = false
            Toast.makeText(ctx, "„$name“ unter „Meine Gerichte“ gespeichert", Toast.LENGTH_SHORT).show()
        }

        if (meal == "Getränk") {
            Label("Wie getrunken?")
            ChipsMulti(K.TAGS.filterKeys { it in K.DRINK_TAGS }, tags) { tg -> tags = if (tg in tags) tags - tg else tags + tg }
        }
        Label("Enthaltene Auslöser")
        ChipsMulti(K.TAGS.filterKeys { it !in K.DRINK_TAGS }, tags) { tg -> tags = if (tg in tags) tags - tg else tags + tg }
        if (aiHidden.isNotEmpty()) Muted("Vielleicht versteckt enthalten (zum Übernehmen antippen): " + aiHidden.joinToString(", ") { K.TAGS[it] ?: it }, Modifier.padding(top = 6.dp).clickable { tags = tags + aiHidden; aiHidden = emptyList() })

        if (dishMode) { Spacer(Modifier.height(24.dp)); return@EditorScaffold }
        if (meal != "Getränk") {
            Label("Warum gegessen? (freiwillig)")
            ChipsSingle(K.WHY.values.toList(), K.WHY[why] ?: "") { v -> val k = K.WHY.entries.first { it.value == v }.key; why = if (why == k) null else k }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Checkbox(hasty, { hasty = it })
                Text("Hastig gegessen (schnell, wenig gekaut)", modifier = Modifier.clickable { hasty = !hasty })
            }
        }
        profile.mealMeds.forEach { mm ->
            MealMedCard(mm, items.toList(), fatCalc, fatManual, { fatManual = it }, takenMap[mm.id]) { n -> if (n == null) takenMap.remove(mm.id) else takenMap[mm.id] = n }
        }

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
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        if (ean.isNotBlank()) Muted("EAN $ean", Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(24.dp))
    }
}

private val MEAL_SHORT = linkedMapOf("Frühstück" to "Frühstück", "Mittagessen" to "Mittag", "Abendessen" to "Abend", "Snack" to "Snack", "Getränk" to "Getränk")

/** Alle fünf Mahlzeit-Arten in einer Reihe. */
@Composable
private fun MealTypeRow(sel: String, onSel: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MEAL_SHORT.forEach { (k, label) ->
            val on = k == sel
            Surface(onClick = { onSel(k) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(40.dp),
                color = if (on) MaterialTheme.colorScheme.primary else LocalExtra.current.soft) {
                Box(contentAlignment = Alignment.Center) {
                    Text(label, fontSize = 12.sp, maxLines = 1, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ActionTile(icon: String, label: String, m: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp), color = LocalExtra.current.soft, modifier = m.height(66.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(4.dp)) {
            MiniIcon(icon)
            Text(label, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

/** Kleine gezeichnete Symbole (Barcode, Kamera, Etikett, Galerie). */
@Composable
fun MiniIcon(kind: String, size: androidx.compose.ui.unit.Dp = 22.dp) {
    val c = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
        val st = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        when (kind) {
            "barcode" -> {
                listOf(0.12f to 0.06f, 0.24f to 0.03f, 0.34f to 0.07f, 0.48f to 0.03f, 0.58f to 0.06f, 0.72f to 0.03f, 0.82f to 0.06f).forEach { (x, bw) ->
                    drawRect(c, androidx.compose.ui.geometry.Offset(w * x, h * 0.2f), androidx.compose.ui.geometry.Size(w * bw, h * 0.6f))
                }
            }
            "camera" -> {
                drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * 0.08f, h * 0.28f), androidx.compose.ui.geometry.Size(w * 0.84f, h * 0.58f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = st)
                drawCircle(c, w * 0.15f, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.57f), style = st)
                drawLine(c, androidx.compose.ui.geometry.Offset(w * 0.35f, h * 0.2f), androidx.compose.ui.geometry.Offset(w * 0.6f, h * 0.2f), sw)
            }
            "label" -> {
                drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * 0.2f, h * 0.1f), androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.8f), androidx.compose.ui.geometry.CornerRadius(w * 0.06f), style = st)
                listOf(0.32f, 0.47f, 0.62f).forEach { y -> drawLine(c, androidx.compose.ui.geometry.Offset(w * 0.32f, h * y), androidx.compose.ui.geometry.Offset(w * 0.68f, h * y), sw) }
            }
            "gallery" -> {
                drawRoundRect(c, androidx.compose.ui.geometry.Offset(w * 0.1f, h * 0.18f), androidx.compose.ui.geometry.Size(w * 0.8f, h * 0.64f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = st)
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.18f, h * 0.74f); lineTo(w * 0.4f, h * 0.48f); lineTo(w * 0.56f, h * 0.64f); lineTo(w * 0.66f, h * 0.54f); lineTo(w * 0.82f, h * 0.74f) }
                drawPath(path, c, style = st)
                drawCircle(c, w * 0.06f, androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.34f))
            }
        }
    }
}

private fun per100(i: Item) = listOfNotNull("${i.kcal100.roundToInt()} kcal", i.carb100?.let { "KH ${it.g()}" }, i.protein100?.let { "E ${it.g()}" },
    i.fat100?.let { "F ${it.g()}" }).joinToString(" · ") + " /100 g"

@Composable
private fun ListHeader(t: String) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp)) }

/** Farbe der FODMAP-Ampel. */
@Composable
fun fodmapColor(l: Fodmap.Level) = when (l) {
    Fodmap.Level.GREEN -> androidx.compose.ui.graphics.Color(0xFF4E9A5B)
    Fodmap.Level.UNKNOWN -> androidx.compose.ui.graphics.Color(0xFF9A8F98)
    Fodmap.Level.YELLOW -> androidx.compose.ui.graphics.Color(0xFFE0A21B)
    Fodmap.Level.RED -> androidx.compose.ui.graphics.Color(0xFFD0473A)
}

@Composable
fun FodmapDot(l: Fodmap.Level, size: androidx.compose.ui.unit.Dp = 10.dp) =
    Box(Modifier.size(size).background(fodmapColor(l), androidx.compose.foundation.shape.CircleShape))

/** Ampel eines Lebensmittels in der Auswahl, z. B. „● Fruktane mittel – wenig bis 25 g, viel ab 50 g“. */
@Composable
private fun FodmapItemLine(it: Item) {
    val parts = remember(it.name, it.g, it.sweet) { Fodmap.of(it) }
    if (parts.isEmpty()) return
    Column(Modifier.padding(top = 2.dp, end = 8.dp)) {
        parts.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                FodmapDot(p.level, 9.dp)
                Text(" ${p.group.label} ${p.level.label}" + when {
                    p.level == Fodmap.Level.UNKNOWN -> " (Menge nicht bekannt)"
                    p.ok == 0 -> " – schon wenig zählt, viel ab ${p.high} g"
                    else -> " – wenig bis ${p.ok} g, viel ab ${p.high} g"
                }, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** FODMAP-Ampel der ganzen Mahlzeit; kleine Mengen derselben Gruppe addieren sich. */
@Composable
private fun FodmapMealCard(items: List<Item>) {
    val res = remember(items) { Fodmap.meal(items) }
    Column(Modifier.padding(top = 10.dp, end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("FODMAP-Ampel", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val top = res.maxOfOrNull { it.level } ?: Fodmap.Level.GREEN
            FodmapDot(top, 14.dp)
            Text(" " + when (top) { Fodmap.Level.GREEN -> "FODMAP-arm"; Fodmap.Level.UNKNOWN -> "unklar"; Fodmap.Level.YELLOW -> "mittel"; Fodmap.Level.RED -> "viel" }, fontWeight = FontWeight.SemiBold)
        }
        if (res.isEmpty()) Muted("Nichts gefunden, was viele FODMAPs enthält.")
        res.forEach { r ->
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 4.dp)) {
                Box(Modifier.padding(top = 5.dp)) { FodmapDot(r.level, 10.dp) }
                Column(Modifier.padding(start = 8.dp)) {
                    Text("${r.group.label}: ${r.level.label}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Muted(r.sources.joinToString(" + ") + if (r.sources.size > 1 && r.load > 0) " – zusammen gerechnet" else "")
                }
            }
        }
        Muted("Richtwerte, gerundet; je nach Sorte, Reife und Zubereitung verschieden. Was du verträgst, zeigt die Auswertung.", Modifier.padding(top = 4.dp))
        var info by remember { mutableStateOf(false) }
        TextButton(onClick = { info = true }, contentPadding = PaddingValues(0.dp)) { Text("Was ist FODMAP?") }
        if (info) FodmapInfoDialog { info = false }
    }
}

/** Kurze Erklärung, was FODMAPs sind und was die Ampel zeigt. */
@Composable
fun FodmapInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Verstanden") } },
        title = { Text("Was ist FODMAP?") },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text("FODMAP steht für bestimmte Zucker und Ballaststoffe, die der Dünndarm schlecht aufnimmt. Im Dickdarm vergären sie – ein Reizdarm reagiert darauf oft mit Blähungen, Bauchschmerz oder Durchfall.")
            Text("• Fruktane: Weizen, Roggen, Zwiebel, Knoblauch\n• GOS: Hülsenfrüchte, manche Nüsse\n• Laktose: Milch, Joghurt, Quark\n• Fruktose (im Überschuss): Apfel, Birne, Honig\n• Polyole: Sorbit, Xylit, Steinobst, Pilze, Blumenkohl", Modifier.padding(top = 8.dp))
            Text("Oft entscheidet die Menge: Eine Scheibe Weizenbrot geht meist, drei eher nicht. Die Ampel zeigt das – grün wenig, gelb mittel, rot viel, grau „enthält, Menge unbekannt“. Kleine Mengen in einer Mahlzeit zählen zusammen.", Modifier.padding(top = 8.dp))
            Text("Die FODMAP-arme Ernährung ist nur für einige Wochen gedacht, danach führt man die Gruppen einzeln wieder ein (Auswertung → FODMAP wieder einführen). Am besten mit einer Ernährungsfachkraft.", Modifier.padding(top = 8.dp))
            Text("Abschalten: Einstellungen → Lebensmittelsuche → FODMAP-Ampel.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } })
}

@Composable
private fun DishRow(d: Dish, fav: Boolean? = null, onFav: () -> Unit = {}, onClick: () -> Unit) {
    val it = d.asItem()
    val fm = remember(d) { Fodmap.meal(d.items).filter { r -> r.level > Fodmap.Level.GREEN } }
    ResultRow(d.name, "${it.g.roundToInt()} g · ${it.kcal.roundToInt()} kcal" + (it.fat?.let { f -> " · F ${f.g()} g" } ?: "") +
        (if (d.items.size > 1) " · ${d.items.size} Zutaten" else "") +
        (if (fm.isNotEmpty() && Flags.fodmap.value) "\nFODMAP: " + fm.joinToString(", ") { r -> "${r.group.label} ${r.level.label}" } else ""), fav = fav, onFav = onFav, onClick = onClick)
}

/** Herz zum Merken als Favorit. */
@Composable
fun HeartButton(fav: Boolean, onClick: () -> Unit) = IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
    Icon(if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (fav) "Aus Favoriten entfernen" else "Als Favorit merken",
        tint = if (fav) Color(0xFFD0473A) else LocalExtra.current.muted)
}

@Composable
private fun FavRow(f: Fav, hint: String?, fav: Boolean, onFav: () -> Unit, onClick: () -> Unit) {
    val it = f.item
    ResultRow(it.name, (f.brand.takeIf { b -> b.isNotBlank() }?.let { b -> "$b · " } ?: "") + (Portions.describe(it.name, it.g)?.let { d -> "$d · " } ?: "") + "${it.g.roundToInt()} g · ${it.kcal.roundToInt()} kcal" +
        (it.fat?.let { x -> " · F ${x.g()} g" } ?: "") + (hint?.let { h -> "\n$h" } ?: ""), fav = fav, onFav = onFav, onClick = onClick)
}

@Composable
private fun Collapsible(title: String, count: Int, open: Boolean, onToggle: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(Modifier.fillMaxWidth().clickable { onToggle(!open) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Muted("$count")
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, if (open) "Zuklappen" else "Aufklappen")
        }
        if (open) Column(content = content)
    }
}

/** Kohlenhydrate, Zucker, Eiweiß, Fett nebeneinander. */
@Composable
fun MacroSummary(m: Macros, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        MacroCell("kcal", m.kcal.roundToInt().toString(), Modifier.weight(1f))
        MacroCell("Kohlenhydr.", m.carb?.let { "${it.roundToInt()} g" } ?: "–", Modifier.weight(1.2f), m.sugar?.let { "Zucker ${it.roundToInt()} g" })
        MacroCell("Eiweiß", m.protein?.let { "${it.roundToInt()} g" } ?: "–", Modifier.weight(1f))
        MacroCell("Fett", m.fat?.let { "${it.roundToInt()} g" } ?: "–", Modifier.weight(1f))
    }
}

@Composable
private fun MacroCell(label: String, v: String, m: Modifier, sub: String? = null) {
    Column(m) { Text(v, fontWeight = FontWeight.Bold, fontSize = 16.sp); Muted(label); sub?.let { Muted(it) } }
}

@Composable
private fun ItemEditDialog(it0: Item, onDismiss: () -> Unit, onSave: (Item) -> Unit, onSaveAsFood: (Item) -> Unit) {
    var name by remember { mutableStateOf(it0.name) }
    var kc by remember { mutableStateOf(if (it0.kcal100 > 0) it0.kcal100.roundToInt().toString() else "") }
    var ft by remember { mutableStateOf(it0.fat100?.g() ?: "") }
    var kh by remember { mutableStateOf(it0.carb100?.g() ?: "") }
    var zu by remember { mutableStateOf(it0.sugar100?.g() ?: "") }
    var ew by remember { mutableStateOf(it0.protein100?.g() ?: "") }
    var sweet by remember { mutableStateOf(it0.sweet) }
    var po by remember { mutableStateOf(it0.polyol100?.g() ?: "") }
    fun build() = it0.copy(polyol100 = po.toDoubleDe(), name = name.trim().ifBlank { it0.name }, kcal100 = kc.toDoubleDe() ?: 0.0, fat100 = ft.toDoubleDe(), carb100 = kh.toDoubleDe(), sugar100 = zu.toDoubleDe(), protein100 = ew.toDoubleDe(), sweet = sweet)
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Nährwerte pro 100 g") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumField("kcal", kc, { kc = it }, Modifier.weight(1f), decimal = false); NumField("Fett g", ft, { ft = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumField("Kohlenhydr. g", kh, { kh = it }, Modifier.weight(1f)); NumField("davon Zucker", zu, { zu = it }, Modifier.weight(1f))
            }
            NumField("Eiweiß g", ew, { ew = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Muted("Steht auf der Verpackung in der Nährwerttabelle. Bei Kaffee, Tee oder Wasser ist fast alles 0.", Modifier.padding(top = 6.dp))
            if (it0.sweet.isNotEmpty()) {
                Label("Süßungsmittel laut Zutaten")
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    it0.sweet.forEach { sw -> FilterChip(selected = sw in sweet, onClick = { sweet = if (sw in sweet) sweet - sw else sweet + sw }, label = { Text(sw) }) }
                }
                Muted("Steht es nicht auf der Packung, antippen zum Entfernen.")
            }
            if (it0.sweet.any { it in K.POLYOLS } || it0.polyol100 != null) {
                NumField("davon mehrwertige Alkohole g", po, { po = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
                Muted("Zuckeraustauschstoffe wie Sorbit oder Xylit – steht, wenn angegeben, in der Nährwerttabelle. Damit rechnet die App die Tagesmenge aus.")
            }
            TextButton(onClick = { onSaveAsFood(build()) }) { Text("Als eigenes Lebensmittel speichern") }
        } },
        confirmButton = { TextButton(onClick = { onSave(build()) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

@Composable
private fun SaveDishDialog(items: List<Item>, onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit) {
    val multi = items.size >= 2
    var name by remember { mutableStateOf(if (multi) "" else items.first().name) }
    var combine by remember { mutableStateOf(multi) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (multi) "Als Gericht speichern" else "Eigenes Lebensmittel") },
        text = { Column {
            OutlinedTextField(name, { name = it }, label = { Text(if (multi) "Name, z. B. Fischstäbchen mit Püree" else "Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val m = Macros.of(items)
            Muted("${items.sumOf { it.g }.roundToInt()} g · ${m.kcal.roundToInt()} kcal" + (m.fat?.let { " · F ${it.roundToInt()} g" } ?: "") +
                if (multi) " · " + items.joinToString(", ") { it.name } else "", Modifier.padding(top = 6.dp))
            if (multi) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp).clickable { combine = !combine }) {
                Checkbox(combine, { combine = it }); Text("In dieser Mahlzeit als ein Eintrag anzeigen")
            }
            Muted("Findest du danach in der Suche und unter „Meine Gerichte“. Verwalten im Profil.", Modifier.padding(top = 4.dp))
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), combine) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** Karte je Medikament zur Mahlzeit: Empfehlung (falls es eine gibt) und Zähler für die Einnahme. */
@Composable
private fun MealMedCard(mm: MealMed, items: List<Item>, fatCalc: Double?, fatManual: String, onFat: (String) -> Unit, taken: Int?, onTaken: (Int?) -> Unit) {
    val b = mm.b
    val amount = MealMeds.amount(mm.basis, items, fatManual.toDoubleDe())
    val rec = mm.piecesFor(amount)
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text(mm.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = on)
            when {
                mm.recommends && amount == null -> Text("${b.label}menge unbekannt." + if (mm.basis == "fett") " Trage sie unten ein, dann rechne ich die Dosis aus." else "", color = on)
                mm.recommends -> {
                    Text("Empfehlung: ${mm.pieces(rec ?: 0)}", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = on)
                    val calc = if (mm.unitsPerG != null && mm.unitsPiece != null) "${amount!!.g()} ${b.noun} × ${fmtUnits(mm.unitsPerG.roundToLong())} Einheiten = ${fmtUnits((amount * mm.unitsPerG).roundToLong())} Einheiten"
                        else "${amount!!.g()} ${b.noun} ÷ ${mm.perPiece!!.g()} g pro ${mm.form}"
                    Text(calc + if (b.estimated) " (geschätzt)" else "", fontSize = 14.sp, color = on)
                    if (rec == 0) Text("Unter ${b.min.g()} ${b.noun} – keine Einnahme nötig.", fontSize = 14.sp, color = on)
                }
                mm.basis == "kh" && amount != null -> Text("${amount.g()} g Kohlenhydrate in dieser Mahlzeit (nur zur Info, keine Dosis-Empfehlung).", fontSize = 14.sp, color = on)
            }
            if (mm.basis == "fett") NumField(if (fatCalc != null) "Fett gesamt (g), berechnet ${fatCalc.g()}" else "Fett gesamt (g)", fatManual, onFat, Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Eingenommen", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp), color = on)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onTaken(((taken ?: rec ?: 0) - 1).takeIf { it >= 0 }) }) { Text("−", fontSize = 20.sp) }
                Text(taken?.let { mm.pieces(it) } ?: "nicht eingetragen", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = on)
                OutlinedButton(onClick = { onTaken((taken ?: rec ?: 0) + 1) }) { Text("+", fontSize = 20.sp) }
            }
            if (taken == null && rec != null && rec > 0) TextButton(onClick = { onTaken(rec) }) { Text("Wie empfohlen genommen ($rec)") }
            if (taken != null && rec != null && taken != rec) Text(if (taken < rec) "Weniger als empfohlen." else "Mehr als empfohlen.", color = on, fontSize = 14.sp)
            if (mm.recommends) Text("Berechnet mit deinen Angaben im Profil. Die Dosis legt deine Ärztin oder dein Arzt fest.", fontSize = 12.sp, color = on, modifier = Modifier.padding(top = 6.dp))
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
private fun ResultRow(title: String, sub: String, icon: Boolean = true, fav: Boolean? = null, onFav: () -> Unit = {}, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium, maxLines = 2); Muted(sub) }
        if (fav != null) HeartButton(fav, onFav)
        if (icon) Surface(shape = androidx.compose.foundation.shape.CircleShape, color = LocalExtra.current.soft, modifier = Modifier.size(32.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, "Hinzufügen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MedSuggestions(entries: List<Entry>, profile: Profile, current: String, hidePlan: Boolean = false, onPick: (String, String?) -> Unit) {
    // Was oben schon „Aus deinem Medikationsplan“ steht, nicht noch einmal anbieten
    fun inPlan(n: String) = hidePlan && profile.plan.any { it.name.equals(n, true) }
    val recent = entries.filterIsInstance<Med>().filter { it.mealId == null && !inPlan(it.name) }.sortedByDescending { it.ts }.distinctBy { it.name.lowercase() }.take(5)
    val regular = profile.meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() && profile.plan.none { p -> p.name.equals(it, true) } }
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
    var changes by remember { mutableStateOf(existing?.mixed == true) }
    var bEnd by remember { mutableIntStateOf(existing?.bristolEnd ?: 6) }
    var urg by remember { mutableIntStateOf(existing?.urgency ?: 3) }
    var pain by remember { mutableIntStateOf(existing?.pain ?: 0) }
    var bloat by remember { mutableIntStateOf(existing?.bloating ?: 2) }
    var flags by remember { mutableStateOf(existing?.flags?.toSet() ?: emptySet()) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var odor by remember { mutableStateOf(existing?.odor) }
    var spots by remember { mutableStateOf(existing?.spots?.toSet() ?: emptySet()) }
    var color by remember { mutableStateOf(existing?.color) }
    var amount by remember { mutableStateOf(existing?.amount) }
    // Wasserlassen gleich mit erfassen (nur wenn die Kachel „Urin“ eingeschaltet ist); verknüpft über die Kennung
    val stoolId = remember { existing?.id ?: newId() }
    val uId = "u-$stoolId"
    val ust = remember { UrineState(null) }
    LaunchedEffect(Unit) { ust.sex = repo.profileOnce().sex }
    var withU by remember { mutableStateOf(false) }
    var hadU by remember { mutableStateOf(false) }
    LaunchedEffect(existing?.id) { if (existing != null) repo.entriesOnce().firstOrNull { it.id == uId }?.let { it as? Urine }?.let { ust.load(it); withU = true; hadU = true } }
    var more by remember { mutableStateOf(existing?.color != null || existing?.amount != null || existing?.flags?.any { it in K.SFLAGS_MORE } == true) }
    val empty = "ohne" in flags
    var duration by remember { mutableStateOf(existing?.duration?.toString() ?: "") }
    // Stoppuhr bis Ruhe im Bauch: läuft nach dem Speichern weiter, gestoppt wird im Tagebuch
    val running = CalmTimer.load(ctx)
        ?.takeIf { if (existing == null) it.stoolId == null else it.stoolId == existing.id }
    var timerStart by remember { mutableLongStateOf(running?.start ?: 0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timerStart) { while (timerStart > 0) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    // Nach der Erlaubnis die Statusleisten-Uhr anzeigen
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { de.bauchgefuehl.app.CalmNotify.update(ctx) }
    fun stopTimer() { duration = CalmTimer.minutes(CalmTimer.Running(timerStart, null)).toString(); timerStart = 0; CalmTimer.clear(ctx) }
    EditorScaffold(if (empty) "Toilettengang" else "Stuhlgang", onDone, existing?.let { { scope.launch { repo.delete(it.id); if (hadU) repo.delete(uId); onDone() } } }, onSave = {
        scope.launch {
            val id = stoolId
            val tsU = time.resolve()
            if (withU) { val u = ust.toUrine(uId, tsU); repo.save(u); de.bauchgefuehl.app.data.UrineScale.warning(u)?.let { Toast.makeText(ctx, "Gespeichert. $it", Toast.LENGTH_LONG).show() } }
            else if (hadU) repo.delete(uId)
            repo.save(Stool(id, tsU, b, urg, pain, bloat, flags.toList(), note.trim(), if (timerStart > 0) null else duration.toIntOrNull(),
                bEnd.takeIf { changes && !empty && it != b }, odor.takeIf { !empty }, color.takeIf { !empty }, amount.takeIf { !empty }, if (pain > 0) K.SPOTS.keys.filter { it in spots } else emptyList()))
            if (timerStart > 0) { CalmTimer.attach(ctx, id); Toast.makeText(ctx, "Die Uhr läuft weiter. Tippe im Tagebuch auf „Jetzt ist Ruhe“.", Toast.LENGTH_LONG).show() }
            if ("blut" in flags) Toast.makeText(ctx, "Gespeichert. Blut im Stuhl bitte ärztlich abklären lassen.", Toast.LENGTH_LONG).show()
            else if (!empty && color in setOf("schwarz", "rot", "hell")) Toast.makeText(ctx, "Gespeichert. " + K.colorWarning(color!!), Toast.LENGTH_LONG).show()
            onDone()
        }
    }) {
        TimeButton(time)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Column(Modifier.weight(1f)) {
                FitText("Ohne Erfolg", MaterialTheme.typography.titleSmall)
                Muted("Nur Drang, z. B. vorsorglich", maxLines = 1)
            }
            Switch(empty, { on -> flags = if (on) flags + "ohne" else flags - "ohne" })
        }
        if (!empty) {
            Label("Bristol-Stuhlformen-Skala")
            BristolPicker(b) { b = it }
            K.BRISTOL[b - 1].let { Muted((if (changes) "Am Anfang: " else "") + "Typ ${it.first}: ${it.second} (${it.third})", Modifier.padding(top = 6.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).clickable { changes = !changes }) {
                Column(Modifier.weight(1f)) {
                    FitText("Form ändert sich", MaterialTheme.typography.titleSmall)
                    Muted("z. B. erst fest, dann breiig", maxLines = 1)
                }
                Switch(changes, { changes = it })
            }
            if (changes) {
                Label("Zum Schluss")
                BristolPicker(bEnd) { bEnd = it }
                K.BRISTOL[bEnd - 1].let { Muted("Am Ende: Typ ${it.first}: ${it.second} (${it.third})", Modifier.padding(top = 6.dp)) }
            }
        }
        LabeledSlider(if (empty) "Wie stark war der Drang?" else "Dringlichkeit", urg, 0..10, { urg = it })
        Label("Bis wieder Ruhe im Bauch ist")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (timerStart > 0) {
                val sec = ((now - timerStart) / 1000).coerceAtLeast(0)
                Text("%d:%02d".format(sec / 60, sec % 60), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Button(onClick = { stopTimer() }) { Text("Jetzt ist Ruhe") }
            } else {
                NumField("Minuten", duration, { duration = it }, Modifier.weight(1f), decimal = false)
                if (existing == null) OutlinedButton(onClick = {
                    if (android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    // Läuft noch eine ältere Stoppuhr: deren Eintrag bekommt die Minuten bis jetzt, dann neu starten
                    CalmTimer.state.value?.let { old ->
                        val m = CalmTimer.minutes(old)
                        old.stoolId?.let { sid -> scope.launch { (repo.entriesOnce().firstOrNull { it.id == sid } as? Stool)?.let { st -> repo.save(st.copy(duration = m)) } } }
                    }
                    CalmTimer.start(ctx); timerStart = CalmTimer.state.value!!.start
                }) { Text("Stoppuhr starten") }
            }
        }
        val other = CalmTimer.state.value?.takeIf { timerStart == 0L && existing == null }
        if (other != null) Muted("Eine ältere Stoppuhr läuft noch seit " + java.time.Instant.ofEpochMilli(other.start).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) +
            " Uhr. „Stoppuhr starten“ beendet sie (ihr Eintrag bekommt die Minuten bis jetzt) und startet neu.", Modifier.padding(top = 4.dp))
        Muted(if (timerStart > 0) "Du kannst jetzt speichern – die Uhr läuft weiter, auch wenn du die App schließt, und ist oben in der Statusleiste zu sehen. Stoppen mit „Jetzt ist Ruhe“ im Tagebuch oder direkt in der Benachrichtigung."
            else "Vom Drang bis der Bauch wieder ruhig ist, inklusive weiterer Gänge. Optional, auch später nachtragbar.")
        LabeledSlider("Bauchschmerz", pain, 0..10, { pain = it })
        if (pain > 0) { Label("Wo tut es weh?"); PainMap(spots) { k -> spots = if (k in spots) spots - k else spots + k } }
        LabeledSlider("Blähungen", bloat, 0..10, { bloat = it })
        if (!empty) {
            Label("Geruch")
            ChipsSingle(K.ODOR.values.toList(), K.ODOR[odor] ?: "") { v -> val k = K.ODOR.entries.first { it.value == v }.key; odor = if (odor == k) null else k }
        }
        Label("Auffälligkeiten")
        ChipsMulti(K.SFLAGS.filterKeys { it != "ohne" && it !in K.SFLAGS_MORE && (!empty || it in setOf("krampf", "schleim", "blut", "winde", "windegeruch")) }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        if (!empty) {
            Section("Optionale Angaben", more) { more = it }
            if (more) {
                Muted("Farbe, Menge und mehr – nur, wenn du magst. Fließt in Warnzeichen und Arztbericht ein.")
                Label("Farbe")
                ChipsSingle(K.COLOR.values.toList(), K.COLOR[color] ?: "") { v -> val k = K.COLOR.entries.first { it.value == v }.key; color = if (color == k) null else k }
                color?.takeIf { it in setOf("schwarz", "rot", "hell") }?.let { Text(K.colorWarning(it), color = LocalExtra.current.warn, modifier = Modifier.padding(top = 6.dp)) }
                Label("Menge")
                ChipsSingle(K.AMOUNT.values.toList(), K.AMOUNT[amount] ?: "") { v -> val k = K.AMOUNT.entries.first { it.value == v }.key; amount = if (amount == k) null else k }
                Label("Außerdem")
                ChipsMulti(K.SFLAGS.filterKeys { it in K.SFLAGS_MORE }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
            }
        }
        if (de.bauchgefuehl.app.data.Flags.urine.value || hadU) {
            Section("Mit Wasserlassen", withU) { withU = it }
            if (withU) UrineFields(ust, full = false)
        }
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/** Bauch-Piktogramm zum Antippen: 9 Bereiche, so wie man an sich herunterschaut (rechts ist rechts). */
@Composable
fun PainMap(sel: Set<String>, onToggle: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    // Bauchbereich im Piktogramm (Anteile von Breite/Höhe)
    val gx0 = 0.25f; val gx1 = 0.75f; val gy0 = 0.20f; val gy1 = 0.94f
    val rows = listOf("o", "m", "u"); val cols = listOf("l", "m", "r")
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("links", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            androidx.compose.foundation.Canvas(
                Modifier.weight(1f).widthIn(max = 240.dp).aspectRatio(0.95f)
                    .semantics { contentDescription = "Bauch-Piktogramm, Bereiche antippen" }
                    .pointerInput(sel) {
                        detectTapGestures { o ->
                            val fx = o.x / size.width; val fy = o.y / size.height
                            if (fx in gx0..gx1 && fy in gy0..gy1) {
                                val c = ((fx - gx0) / (gx1 - gx0) * 3).toInt().coerceIn(0, 2)
                                val r = ((fy - gy0) / (gy1 - gy0) * 3).toInt().coerceIn(0, 2)
                                onToggle(rows[r] + cols[c])
                            }
                        }
                    }
            ) {
                val w = size.width; val h = size.height
                fun pt(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * w, y * h)
                val torso = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0.20f * w, 0f)
                    cubicTo(0.17f * w, 0.20f * h, 0.24f * w, 0.42f * h, 0.22f * w, 0.55f * h)
                    cubicTo(0.20f * w, 0.70f * h, 0.10f * w, 0.84f * h, 0.12f * w, 1f * h)
                    lineTo(0.88f * w, 1f * h)
                    cubicTo(0.90f * w, 0.84f * h, 0.80f * w, 0.70f * h, 0.78f * w, 0.55f * h)
                    cubicTo(0.76f * w, 0.42f * h, 0.83f * w, 0.20f * h, 0.80f * w, 0f)
                    close()
                }
                drawPath(torso, cs.surfaceVariant)
                clipPath(torso) {
                    val cw = (gx1 - gx0) / 3; val ch = (gy1 - gy0) / 3
                    rows.forEachIndexed { r, rk -> cols.forEachIndexed { c, ck ->
                        if (rk + ck in sel) drawRoundRect(cs.primary.copy(alpha = 0.75f), pt(gx0 + c * cw + 0.006f, gy0 + r * ch + 0.006f),
                            androidx.compose.ui.geometry.Size((cw - 0.012f) * w, (ch - 0.012f) * h), androidx.compose.ui.geometry.CornerRadius(14f, 14f))
                    } }
                    val line = cs.onSurfaceVariant.copy(alpha = 0.22f); val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    for (k in 1..2) {
                        drawLine(line, pt(gx0 + k * cw, gy0), pt(gx0 + k * cw, gy1), 2f, pathEffect = dash)
                        drawLine(line, pt(gx0, gy0 + k * ch), pt(gx1, gy0 + k * ch), 2f, pathEffect = dash)
                    }
                }
                val ink = cs.onSurfaceVariant.copy(alpha = 0.55f)
                // Bauchnabel: kleine senkrechte Mulde mit Schatten
                val nc = pt(0.5f, gy0 + (gy1 - gy0) / 2); val nw = 0.045f * w; val nh = 0.075f * w
                drawOval(cs.onSurfaceVariant.copy(alpha = 0.18f), androidx.compose.ui.geometry.Offset(nc.x - nw / 2, nc.y - nh / 2), androidx.compose.ui.geometry.Size(nw, nh))
                drawOval(ink, androidx.compose.ui.geometry.Offset(nc.x - nw / 2, nc.y - nh / 2), androidx.compose.ui.geometry.Size(nw, nh), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                drawArc(ink, 200f, 140f, false, androidx.compose.ui.geometry.Offset(nc.x - nw * 0.3f, nc.y - nh * 0.25f), androidx.compose.ui.geometry.Size(nw * 0.6f, nh * 0.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f))
                drawPath(torso, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
            }
            Text("rechts", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(48.dp))
        }
        Muted(if (sel.isEmpty()) "Antippen, wo es wehtut – so, wie du an dir herunterschaust. Mehrere Bereiche möglich, optional." else K.SPOTS.filterKeys { it in sel }.values.joinToString(", "), Modifier.padding(top = 4.dp))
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
    var wakes by remember { mutableStateOf(existing?.wakes) }
    var score by remember { mutableStateOf(existing?.sleepScore?.toString() ?: "") }
    var bed by remember { mutableStateOf(existing?.bed ?: "") }
    var bp by remember { mutableStateOf(existing?.bpSys?.let { "$it/${existing.bpDia ?: ""}" } ?: "") }
    var glu by remember { mutableStateOf(existing?.glucose?.toString() ?: "") }
    val bpParsed = Regex("^(\\d{2,3})\\s*[/ -]\\s*(\\d{2,3})$").find(bp.trim())?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }?.takeIf { it.first in 60..260 && it.second in 30..160 }
    // Blutzucker: Werte unter 35 sind mmol/l und werden umgerechnet
    val gluParsed = glu.replace(',', '.').toDoubleOrNull()?.let { if (it < 35) it * 18.016 else it }?.roundToInt()?.takeIf { it in 20..600 }
    var up by remember { mutableStateOf(existing?.up ?: "") }
    fun hm(s: String) = Regex("^(\\d{1,2})[:.,]?(\\d{2})?$").find(s.trim())?.let { m -> val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].ifEmpty { "0" }.toInt(); if (h in 0..23 && mi in 0..59) h * 60 + mi else null }
    fun fmt(m: Int?) = m?.let { "%02d:%02d".format(it / 60, it % 60) }
    val calcH = hm(bed)?.let { b -> hm(up)?.let { u -> ((u - b + 1440) % 1440) / 60.0 } }
    var steps by remember { mutableStateOf(existing?.steps?.toString() ?: "") }
    var hr by remember { mutableStateOf(existing?.hr?.toString() ?: "") }
    var weight by remember { mutableStateOf(existing?.weight?.toString()?.replace('.', ',') ?: "") }
    var flags by remember { mutableStateOf(existing?.flags?.toSet() ?: emptySet()) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var anxOn by remember { mutableStateOf(existing?.anx != null) }
    var anx by remember { mutableIntStateOf(existing?.anx ?: 5) }
    var temp by remember { mutableStateOf(existing?.temp?.toString()?.replace('.', ',') ?: "") }
    var facs by remember { mutableStateOf((profile.factors + (existing?.flags.orEmpty().filter { it.startsWith("x:") }.map { it.removePrefix("x:") })).distinct()) }
    var newFac by remember { mutableStateOf("") }
    EditorScaffold("Befinden", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        scope.launch {
            repo.save(Mood(existing?.id ?: newId(), time.resolve(), stress, mood, if (sleepOn) sleepQ else null, sleepH.toDoubleDe() ?: calcH?.takeIf { sleepOn && it in 1.0..16.0 }, steps.toLongOrNull(),
                hr.toIntOrNull(), weight.toDoubleDe(), (flags + listOfNotNull("fieber".takeIf { (temp.toDoubleDe() ?: 0.0) >= 38.0 })).toList(), note.trim(), if (anxOn) anx else null,
                temp.toDoubleDe()?.takeIf { it in 34.0..43.0 }, if (sleepOn) wakes else null, if (sleepOn) score.toIntOrNull()?.takeIf { it in 0..100 } else null,
                if (sleepOn) fmt(hm(bed)) else null, if (sleepOn) fmt(hm(up)) else null, bpParsed?.first, bpParsed?.second, gluParsed))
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
        if (sleepOn) {
            LabeledSlider("Schlafqualität", sleepQ, 1..10, { sleepQ = it })
            Label("Nachts aufgewacht")
            val WK = linkedMapOf("0" to "gar nicht", "1" to "1×", "2" to "2×", "3" to "3×", "4" to "4×", "5" to "5× und öfter")
            ChipsSingle(WK.values.toList(), WK[wakes?.toString()] ?: "") { v -> val k = WK.entries.first { it.value == v }.key.toInt(); wakes = if (wakes == k) null else k }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(bed, { bed = it.take(5) }, label = { Text("Eingeschlafen") }, placeholder = { Text("23:00") }, singleLine = true, isError = bed.isNotBlank() && hm(bed) == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(up, { up = it.take(5) }, label = { Text("Aufgewacht") }, placeholder = { Text("6:30") }, singleLine = true, isError = up.isNotBlank() && hm(up) == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumField(if (calcH != null && sleepH.isBlank()) "Schlaf (Std.) ≈ ${"%.1f".format(calcH).replace(".", ",")}" else "Schlaf (Std.)", sleepH, { sleepH = it }, Modifier.weight(1f))
                NumField("Wert Ring/Uhr (0–100)", score, { score = it.filter { c -> c.isDigit() }.take(3) }, Modifier.weight(1f), decimal = false)
            }
            Muted("Den Schlafwert deines Smartrings oder deiner Uhr kannst du hier abschreiben, wenn er nicht über Health Connect kommt.", Modifier.padding(top = 4.dp))
        }
        Label("Körperliche Beschwerden")
        ChipsMulti(K.BODY, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        Label("Optional, falls nicht aus Health Connect")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!sleepOn) NumField("Schlaf (Std.)", sleepH, { sleepH = it }, Modifier.weight(1f))
            NumField("Schritte", steps, { steps = it }, Modifier.weight(1f), decimal = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumField("Ruhepuls", hr, { hr = it }, Modifier.weight(1f), decimal = false)
            NumField("Gewicht (kg)", weight, { weight = it }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(bp, { bp = it.take(7) }, label = { Text("Blutdruck") }, placeholder = { Text("130/85") }, singleLine = true,
                isError = bp.isNotBlank() && bpParsed == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
            OutlinedTextField(glu, { glu = it.take(5) }, label = { Text("Blutzucker (mg/dl)") }, singleLine = true,
                isError = glu.isNotBlank() && gluParsed == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        Label("Eigene Faktoren")
        if (facs.isNotEmpty()) ChipsMulti(facs.associate { "x:$it" to it }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        else Muted("Lege an, was du beobachten willst, z. B. Kaffee, Alkohol, spät gegessen, Wetterumschwung. Die Statistik zeigt dann, ob der Bauch danach unruhiger ist.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newFac, { newFac = it }, label = { Text("Neuer Faktor") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                val n = newFac.trim().take(30)
                if (n.isNotEmpty()) {
                    if (facs.none { it.equals(n, true) }) { facs = facs + n; scope.launch { repo.saveProfile(profile.copy(factors = (profile.factors + n).distinct())) } }
                    flags = flags + "x:${facs.first { it.equals(n, true) }}"
                }
                newFac = ""
            }) { Text("Hinzufügen") }
        }
        if (profile.working == "schicht") {
            Label("Heute (Schicht)")
            ChipsSingle(de.bauchgefuehl.app.data.DayKind.SHIFTS.values.toList(), de.bauchgefuehl.app.data.DayKind.SHIFTS.entries.firstOrNull { it.key in flags }?.value ?: "") { v ->
                val k = de.bauchgefuehl.app.data.DayKind.SHIFTS.entries.first { it.value == v }.key
                flags = flags - de.bauchgefuehl.app.data.DayKind.SHIFTS.keys + (if (k in flags) emptySet() else setOf(k))
            }
        }
        Label("Sonstiges")
        ChipsMulti(K.OFLAGS.filterKeys { it !in K.OUTINGS && (it != "periode" || profile.cycleOn) && !(it == "frei" && profile.working == "schicht") }, flags) { f -> flags = if (f in flags) flags - f else flags + f }
        if ("fieber" in flags || "krank" in flags || temp.isNotBlank()) {
            NumField("Temperatur (°C)", temp, { temp = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Muted("Ab 38 °C wird „Fieber“ gesetzt. Infekt- und Fiebertage zählen nicht zur Auslöser-Suche.", Modifier.padding(top = 4.dp))
        }
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
fun PeriodEditor(existing: Menses?, repo: Repo, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val zone = java.time.ZoneId.systemDefault()
    var start by remember { mutableStateOf(existing?.start ?: java.time.LocalDate.now()) }
    var ended by remember { mutableStateOf(existing?.end != null) }
    var last by remember { mutableStateOf(existing?.last ?: java.time.LocalDate.now()) }
    var flow by remember { mutableIntStateOf(existing?.flow ?: 2) }
    var crampsOn by remember { mutableStateOf(existing?.cramps != null) }
    var cramps by remember { mutableIntStateOf(existing?.cramps ?: 3) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    fun pick(d: java.time.LocalDate, set: (java.time.LocalDate) -> Unit) =
        android.app.DatePickerDialog(ctx, { _, y, m, day -> set(java.time.LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    fun txt(d: java.time.LocalDate) = when (d) { java.time.LocalDate.now() -> "Heute"; java.time.LocalDate.now().minusDays(1) -> "Gestern"; else -> d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
    EditorScaffold("Periode", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        scope.launch {
            val end = if (ended) maxOf(last, start).atStartOfDay(zone).toInstant().toEpochMilli() else null
            repo.save(Menses(existing?.id ?: newId(), start.atStartOfDay(zone).toInstant().toEpochMilli(), end, flow, if (crampsOn) cramps else null, note.trim(),
                // Selbst bearbeitet: nicht mehr von Health Connect überschreiben.
                if (existing?.src == "hc" && existing.start == start && existing.last == (if (ended) last else null) && existing.flow == flow && existing.cramps == (if (crampsOn) cramps else null) && existing.note == note.trim()) "hc" else ""))
            onDone()
        }
    }) {
        if (existing?.src == "hc") Muted("Aus Health Connect übernommen. Änderungen hier bleiben erhalten.")
        Label("Beginn")
        OutlinedButton(onClick = { pick(start) { start = it } }) { Text(txt(start)) }
        Section("Periode ist vorbei", ended) { ended = it }
        if (ended) { Label("Letzter Tag"); OutlinedButton(onClick = { pick(last) { last = it } }) { Text(txt(last)) } }
        Label("Stärke")
        ChipsSingle(FLOW, FLOW[flow - 1]) { flow = FLOW.indexOf(it) + 1 }
        Section("Regelschmerz eintragen", crampsOn) { crampsOn = it }
        if (crampsOn) {
            LabeledSlider("Regelschmerz", cramps, 0..10, { cramps = it }, "keiner", "sehr stark")
            Muted("Getrennt vom Bauchschmerz beim Stuhlgang. Starke Regelschmerzen können auf eine Endometriose hinweisen.")
        }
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
    var daily by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    // Nahrungsergänzung: Art, Inhaltsstoffe, seit wann (in profile.supps je Präparat gespeichert)
    var suppTouched by remember { mutableStateOf(existing != null) }
    var isSupp by remember { mutableStateOf(existing?.let { Supplements.isSupp(profile, it.name) } ?: false) }
    var ingr by remember { mutableStateOf(existing?.let { Supplements.find(profile, it.name)?.ingr?.toSet() } ?: emptySet()) }
    var since by remember { mutableStateOf(existing?.let { Supplements.find(profile, it.name)?.since?.let(Supplements::sinceLabel) } ?: "") }
    var ingrInfo by remember { mutableStateOf<String?>(null) }
    // Mengen je Inhaltsstoff (Text, wie eingetippt)
    var amts by remember { mutableStateOf<Map<String, String>>(existing?.let { Supplements.find(profile, it.name)?.amounts?.mapValues { (_, v) -> Supplements.fmt(v) } } ?: emptyMap()) }
    LaunchedEffect(name) {
        val s = Supplements.find(profile, name)
        if (s != null) { isSupp = true; ingr = s.ingr.toSet(); since = Supplements.sinceLabel(s.since); amts = s.amounts.mapValues { (_, v) -> Supplements.fmt(v) } }
        else if (!suppTouched) isSupp = Supplements.looksLikeSupp(name)
        if (isSupp && ingr.isEmpty()) ingr = Supplements.detect(name).toSet()
    }
    fun readIngr(text: String, from: String) {
        val found = Supplements.detect(text)
        ingr = ingr + found
        val am = Supplements.amountsFrom(text)
        if (am.isNotEmpty()) amts = amts + am.mapValues { (_, v) -> Supplements.fmt(v) }
        ingrInfo = if (found.isEmpty()) "$from: keine der bekannten Inhaltsstoffe gefunden. Tippe sie unten selbst an."
            else "$from erkannt: " + found.joinToString(", ") { Supplements.INGR[it]!!.label } + (if (am.isNotEmpty()) " – mit ${am.size} Mengenangaben, bitte prüfen" else "")
    }
    var ingrPhoto by remember { mutableStateOf<android.net.Uri?>(null) }
    val ingrCam = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        if (ok) ingrPhoto?.let { u -> scope.launch { runCatching { LabelReader.read(ctx, u) }.onSuccess { readIngr(it.text, "Foto") }.onFailure { ingrInfo = "Foto ließ sich nicht lesen." } } }
    }
    val inRoutine = name.trim().takeIf { it.isNotEmpty() }?.let { n -> MedRoutine.defaults(profile).keys.any { it.equals(n, true) } }
    val known = remember(entries) { entries.filterIsInstance<Med>().filter { it.pzn.isNotBlank() }.sortedByDescending { it.ts } }
    fun applyPzn(p: String) {
        pzn = p
        val prev = known.firstOrNull { it.pzn == p }
        pznInfo = if (prev != null) { if (name.isBlank()) name = prev.name; if (dose.isBlank()) dose = prev.dose; "Bekannt: ${prev.name}" }
            else "PZN $p erkannt. Name und Dosis bitte einmal eintragen – beim nächsten Scan werden sie übernommen."
    }
    EditorScaffold(if (isSupp) "Nahrungsergänzung" else "Medikament", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        if (name.isBlank()) { Toast.makeText(ctx, "Bitte einen Namen eingeben", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
        val p = if (pzn.isBlank()) "" else Pzn.normalize(pzn)?.takeIf(Pzn::valid)
        if (p == null) { Toast.makeText(ctx, "Die PZN ist ungültig (Prüfziffer passt nicht)", Toast.LENGTH_SHORT).show(); return@EditorScaffold }
        InputLog.add("Medikament gespeichert: ${name.trim()}", "Dosis: ${dose.trim()} · $kind" + if (p.isNotBlank()) " · PZN $p" else "")
        scope.launch {
            // Ergänzung im Profil merken bzw. entfernen
            val sinceKey = Supplements.parseSince(since) ?: ""
            var prof = profile
            if (isSupp) prof = Supplements.upsert(prof, (Supplements.find(prof, name) ?: Supp(name.trim())).copy(name = name.trim(), ingr = Supplements.INGR.keys.filter { it in ingr }, since = sinceKey, amount = dose.trim(),
                amounts = amts.filterKeys { it in ingr }.mapNotNull { (k, v) -> v.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it } }.toMap()))
            else if (Supplements.isSupp(prof, name)) prof = Supplements.remove(prof, name)
            if (prof != profile) repo.saveProfile(prof)
            repo.save((existing ?: Med(ts = 0, name = "", dose = "", kind = "")).copy(id = existing?.id ?: newId(), ts = time.resolve(), name = name.trim(), dose = dose.trim(), kind = if (daily) "regelmäßig" else kind, note = note.trim(), pzn = p))
            if (daily && inRoutine == false) repo.saveProfile(prof.copy(meds = (profile.meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } + name.trim()).joinToString(", ")))
            onDone()
        }
    }) {
        TimeButton(time)
        if (existing == null) {
            val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
            val ov = remember { MedRoutine.overridesFromJson(sp.getString("med_slots", null)) }
            val times = remember { Prefs.medTimesFrom(sp) }
            val meds = remember(entries) { entries.filterIsInstance<Med>() }
            val slots = (0..3).map { it to MedRoutine.doses(profile, ov, it) }.filter { it.second.isNotEmpty() }
            if (slots.isNotEmpty()) {
                Label("Deine tägliche Routine")
                slots.forEach { (slot, doses) ->
                    val open = MedRoutine.open(doses, meds, MedRoutine.window(java.time.LocalDate.now(), times, slot))
                    if (open.isEmpty()) Muted("${MedRoutine.SLOTS[slot]}: heute alles eingetragen ✓", Modifier.padding(top = 4.dp))
                    else Column(Modifier.padding(top = 6.dp)) {
                        FilledTonalButton(onClick = {
                            scope.launch {
                                MedRoutine.toMeds(open, time.resolve(), slot).forEach { repo.save(it) }
                                Toast.makeText(ctx, "${open.size} Medikamente eingetragen", Toast.LENGTH_SHORT).show(); onDone()
                            }
                        }) { Text(if (open.size == 1) "${MedRoutine.SLOTS[slot]}: ${open[0].label} eintragen" else "${MedRoutine.SLOTS[slot]}: alle ${open.size} eintragen") }
                        if (open.size > 1) Muted(open.joinToString(", ") { it.label }, maxLines = 2)
                    }
                }
                Muted("Ändern, wer wann dran ist, und Erinnerung mit Uhrzeit: Einstellungen → Erinnerung an Medikamente.", Modifier.padding(top = 6.dp))
            }
        }
        if (profile.plan.isNotEmpty()) {
            Label("Aus deinem Medikationsplan")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                profile.plan.forEach { m ->
                    FilterChip(selected = name.equals(m.name, true), onClick = {
                        name = m.name; dose = m.strength.ifBlank { m.schema }; kind = m.kind; pzn = m.pzn; pznInfo = null
                    }, label = { Text(m.name + if (m.schema.isNotBlank()) " · ${m.schema}" else "") })
                }
            }
        }
        Label("Name")
        MedSuggestions(entries, profile, name, hidePlan = true) { n, d -> name = n; if (d != null) dose = d
            if (pzn.isBlank()) known.firstOrNull { it.name.equals(n, true) }?.let { pzn = it.pzn } }
        OutlinedTextField(name, { name = it }, label = { Text("z. B. Buscopan, Loperamid, Flohsamen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dose, { dose = it }, label = { Text(if (isSupp) "Menge, z. B. 1 Portion, 2 Kapseln oder 400 mg" else "Dosis, z. B. 10 mg oder 1 Tablette") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Label("Art")
        ChipsSingle(listOf("Medikament", "Nahrungsergänzung"), if (isSupp) "Nahrungsergänzung" else "Medikament") { suppTouched = true; isSupp = it == "Nahrungsergänzung"
            if (isSupp && ingr.isEmpty()) ingr = Supplements.detect(name).toSet() }
        if (isSupp) {
            Label("Für den Bauch wichtige Inhaltsstoffe (optional)")
            Muted("Bei Kombipräparaten das antippen, was auf der Packung steht – oder die Packung lesen lassen.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = {
                    val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8).build()
                    scope.launch {
                        val code = runCatching { GmsBarcodeScanning.getClient(ctx, opts).startScan().await().rawValue }.getOrNull() ?: return@launch
                        runCatching { OpenFoodFacts.byBarcode(code) }.onSuccess { p ->
                            if (p == null || (p.ingredients.isBlank() && p.name.isBlank())) ingrInfo = "Die Packung ist nicht in Open Food Facts. Fotografiere die Zutatenliste."
                            else { if (name.isBlank()) name = p.name; readIngr(p.name + " " + p.ingredients, "Open Food Facts") }
                        }.onFailure { ingrInfo = "Keine Verbindung zu Open Food Facts." }
                    }
                }) { Text("Strichcode") }
                OutlinedButton(onClick = {
                    val f = java.io.File(ctx.cacheDir, "photos").apply { mkdirs() }.let { java.io.File(it, "zutaten.jpg") }
                    ingrPhoto = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f); ingrCam.launch(ingrPhoto!!)
                }) { Text("Zutaten fotografieren") }
            }
            ingrInfo?.let { Muted(it, Modifier.padding(top = 4.dp)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                Supplements.INGR.forEach { (k, v) -> FilterChip(selected = k in ingr, onClick = { ingr = if (k in ingr) ingr - k else ingr + k }, label = { Text(v.label) }) }
            }
            // Mengen pro Tagesportion (optional) – damit die Hinweise eingeordnet werden können
            val withLimit = Supplements.INGR.filter { (k, v) -> k in ingr && (v.limit != null || k == "q10") }
            if (withLimit.isNotEmpty()) {
                Label("Menge pro Tagesportion (optional, steht auf der Packung)")
                withLimit.forEach { (k, ing) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(ing.label, modifier = Modifier.weight(1f))
                        OutlinedTextField(amts[k] ?: "", { t -> amts = amts + (k to t.filter { it.isDigit() || it == ',' || it == '.' }.take(7)) }, singleLine = true,
                            suffix = { Text(ing.unit) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(150.dp))
                    }
                }
                Muted("Am schnellsten: Nährwerttabelle der Packung mit „Zutaten fotografieren“ lesen lassen und prüfen.", Modifier.padding(top = 4.dp))
            }
            val ctxTotals = Supplements.totals(profile)
            Supplements.INGR.filterKeys { it in ingr }.map { (k, ing) ->
                val own = amts[k]?.replace(',', '.')?.toDoubleOrNull()
                // Summe: andere Präparate plus dieses
                val others = (ctxTotals[k] ?: 0.0) - (Supplements.find(profile, name)?.amounts?.get(k) ?: 0.0)
                val sum = own?.let { it + others }
                val lv = sum?.let { Supplements.level(k, it) }
                Triple(ing, lv, if (own != null && others > 0) "zusammen mit deinen anderen Ergänzungen" else null)
            }.takeIf { it.isNotEmpty() }?.let { rows ->
                Surface(shape = RoundedCornerShape(12.dp), color = LocalExtra.current.soft, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.padding(12.dp)) { rows.forEach { (ing, lv, also) ->
                        Text("• " + (lv?.let { "${ing.label}: ${it.text}" + (also?.let { a -> " ($a)" } ?: "") + " " } ?: "") + ing.hint, fontSize = 14.sp,
                            color = if (lv?.level == 2) LocalExtra.current.warn else androidx.compose.ui.graphics.Color.Unspecified, modifier = Modifier.padding(vertical = 2.dp))
                    } }
                }
            }
            OutlinedTextField(since, { since = it }, label = { Text("Nehme ich seit (Monat), z. B. 12.2025") }, singleLine = true,
                isError = Supplements.parseSince(since) == null, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        if (existing == null && inRoutine == false) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Nehme ich jeden Tag", fontWeight = FontWeight.SemiBold)
                Muted("Kommt in deine Routine (morgens) und steht dann hier oben zum Eintragen mit einem Tipp bereit.")
            }
            Switch(daily, { daily = it })
        }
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
                    InputLog.add("Medikament gescannt", "Code-Inhalt: ${raw.take(300)}", "PZN: ${p ?: "keine gefunden"}")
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
        if (profile.plan.isEmpty()) MedPlanScan(known, profile.plan, "Medikationsplan scannen", Modifier.padding(top = 12.dp)) { l ->
            scope.launch { repo.saveProfile(profile.copy(plan = l)) }
            Toast.makeText(ctx, "${l.size} Medikamente aus dem Plan übernommen", Toast.LENGTH_SHORT).show()
        }
        K.medEffect(name)?.let {
            Surface(shape = RoundedCornerShape(12.dp), color = LocalExtra.current.soft, modifier = Modifier.padding(top = 12.dp)) { Text("Hinweis: $it", Modifier.padding(12.dp), fontSize = 14.sp) }
        }
        OutlinedTextField(note, { note = it }, label = { Text("Wirkung, Nebenwirkungen") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/** Vorschläge der Offline-Fotoerkennung zum Antippen. */
@Composable
fun VisionCard(hits: List<FoodMap.Suggestion>, claudeOk: Boolean, onPick: (FoodMap.Suggestion) -> Unit, onSearch: (FoodMap.Suggestion) -> Unit, onClaude: () -> Unit, onClose: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        ListHeader("Auf dem Handy erkannt")
        Muted("Mehrere Teile auf dem Teller? Alles Passende nacheinander antippen. Nichts dabei? Oben ins Suchfeld tippen.", Modifier.padding(horizontal = 14.dp))
        hits.forEach { sg ->
            val pct = when { sg.conf >= 0.5f -> "wahrscheinlich"; sg.conf >= 0.2f -> "möglich"; else -> "unsicher" }
            val f = sg.food
            if (f != null) ResultRow(sg.name, "$pct · ${f.portion.roundToInt()} g, ${(f.kcal100 * f.portion / 100).roundToInt()} kcal" +
                (f.tags.takeIf { it.isNotEmpty() }?.let { t -> "\nMögliche Auslöser: " + t.joinToString(", ") { K.TAGS[it] ?: it } } ?: "") +
                (sg.labels.filter { it != sg.name }.take(2).takeIf { it.isNotEmpty() }?.let { "\nerkannt als: " + it.joinToString(", ") } ?: "")) { onPick(sg) }
            else ResultRow("${sg.name} – suchen", "$pct · nicht in der Lebensmittelliste, tippen zum Suchen") { onSearch(sg) }
        }
        Row(Modifier.padding(horizontal = 4.dp)) {
            if (claudeOk) TextButton(onClick = onClaude) { Text("Genauer mit Claude") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Schließen") }
        }
    }
}

/** Übliche Mengen zum Antippen („1 Scheibe (ca. 45 g)“), dazu − / + für die gewählte Menge. */
@Composable
fun PortionRow(item: Item, onG: (Double) -> Unit) {
    val ps = remember(item.name) { Portions.of(item.name) }
    if (ps.isEmpty()) return
    val m = Portions.match(item.name, item.g)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (m != null) {
            val (p, n) = m
            OutlinedIconButton(onClick = { onG(p.g * (if (n <= 1.0) n - 0.5 else n - 1.0)) }, enabled = n > 0.5, modifier = Modifier.size(32.dp)) { Text("−", fontWeight = FontWeight.Bold) }
            Text("${p.label(n)} (ca. ${(p.g * n).roundToInt()} g)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            OutlinedIconButton(onClick = { onG(p.g * (if (n < 1.0) n + 0.5 else n + 1.0)) }, modifier = Modifier.size(32.dp)) { Text("+", fontWeight = FontWeight.Bold) }
        }
        ps.filter { it != m?.first }.forEach { p ->
            AssistChip(onClick = { onG(p.g) }, label = { Text("1 ${p.one} (ca. ${p.g.roundToInt()} g)", fontSize = 13.sp) }, modifier = Modifier.height(32.dp))
        }
    }
}

/** Eingaben zum Wasserlassen; auch im Stuhlgang-Dialog („Mit Wasserlassen“) genutzt. */
class UrineState(e: Urine?) {
    var urg by mutableStateOf(e?.urgency)
    var color by mutableStateOf(e?.color)
    var night by mutableStateOf(e?.night ?: (java.time.LocalTime.now().hour < 5))
    var burn by mutableStateOf(e?.burn ?: false)
    var amount by mutableStateOf(e?.amount)
    var flags by mutableStateOf(e?.flags?.toSet() ?: emptySet())
    /** Geschlecht aus dem Profil (für die Auswahl der Angaben). */
    var sex by mutableStateOf("")
    fun load(e: Urine) { urg = e.urgency; color = e.color; night = e.night; burn = e.burn; amount = e.amount; flags = e.flags.toSet() }
    fun toUrine(id: String, ts: Long, note: String = "") = Urine(id, ts, urg, color, night, burn, amount, note, de.bauchgefuehl.app.data.UrineScale.FLAGS.keys.filter { it in flags })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UrineFields(st: UrineState, full: Boolean = true) {
    Label("Harndrang")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider((st.urg ?: 3).toFloat(), { st.urg = it.roundToInt() }, valueRange = 0f..10f, steps = 9, modifier = Modifier.weight(1f))
        Text(st.urg?.let { "$it" } ?: "–", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    Muted(when (st.urg) { null -> "Regler bewegen, um den Drang festzuhalten"; in 0..3 -> "kaum, ganz normal"; in 4..6 -> "deutlich"; else -> "sehr stark, kaum aufzuhalten" })
    Label("Farbe")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        de.bauchgefuehl.app.data.UrineScale.COLORS.forEachIndexed { i, c -> val n = i + 1
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(Color(c))
                .border(if (st.color == n) 3.dp else 1.dp, if (st.color == n) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = .15f), RoundedCornerShape(10.dp))
                .clickable { st.color = if (st.color == n) null else n }, contentAlignment = Alignment.Center) { Text("$n", fontSize = 13.sp, color = Color(0xFF3A2A10)) }
        }
    }
    Muted(st.color?.let { "Stufe $it: " + de.bauchgefuehl.app.data.UrineScale.label(it) } ?: "Am besten morgens beim ersten Mal nicht werten – er ist meist dunkler.", Modifier.padding(top = 4.dp))
    if (full) {
        Label("Menge (geschätzt)")
        ChipsSingle(listOf("wenig", "normal", "viel"), st.amount ?: "") { st.amount = if (st.amount == it) null else it }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp).clickable { st.night = !st.night }) {
            Column(Modifier.weight(1f)) { FitText("Nachts (aus dem Schlaf)", MaterialTheme.typography.titleSmall); Muted("zum Zählen, wie oft du nachts raus musst", maxLines = 1) }
            Switch(st.night, { st.night = it })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).clickable { st.burn = !st.burn }) {
        Column(Modifier.weight(1f)) { FitText("Brennen oder Schmerz", MaterialTheme.typography.titleSmall); Muted("bitte ärztlich abklären lassen", maxLines = 1) }
        Switch(st.burn, { st.burn = it })
    }
    Label("Außerdem")
    ChipsMulti(de.bauchgefuehl.app.data.UrineScale.flagsFor(st.sex), st.flags) { f -> st.flags = if (f in st.flags) st.flags - f else st.flags + f }
}

/** Wasserlassen: ein Tipp auf Speichern genügt, alles andere ist freiwillig. */
@Composable
fun UrineEditor(existing: Urine?, repo: Repo, onDone: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val time = remember { TimeState(existing?.ts) }
    val st = remember { UrineState(existing) }
    LaunchedEffect(Unit) { st.sex = repo.profileOnce().sex }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    EditorScaffold("Wasserlassen", onDone, existing?.let { { scope.launch { repo.delete(it.id); onDone() } } }, onSave = {
        scope.launch {
            val u = st.toUrine(existing?.id ?: newId(), time.resolve(), note.trim())
            repo.save(u)
            de.bauchgefuehl.app.data.UrineScale.warning(u)?.let { Toast.makeText(ctx, "Gespeichert. $it", Toast.LENGTH_LONG).show() }
            onDone()
        }
    }) {
        TimeButton(time)
        Muted("Alles Weitere ist freiwillig – „Speichern“ reicht schon.", Modifier.padding(top = 8.dp))
        UrineFields(st)
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/** Geteiltes Gericht ansehen und unter „Meine Gerichte“ übernehmen. */
@Composable
fun DishImportDialog(d: Dish, dishes: List<Dish>, repo: Repo) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val name = de.bauchgefuehl.app.logic.DishShare.freeName(d.name, dishes.map { it.name })
    val it = d.asItem()
    AlertDialog(onDismissRequest = { de.bauchgefuehl.app.logic.DishShare.pending.value = null },
        title = { Text("Gericht übernehmen?") },
        text = { Column {
            Text(name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            Muted("${d.grams.roundToInt()} g · ${it.kcal.roundToInt()} kcal" + (it.fat?.let { f -> " · ${f.roundToInt()} g Fett" } ?: ""))
            d.items.forEach { i -> Text("• ${i.name} ${i.g.roundToInt()} g", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 2.dp)) }
            if (name != d.name) Muted("Ein Gericht „${d.name}“ hast du schon – das neue heißt „$name“.", Modifier.padding(top = 6.dp))
            Muted("Danach findest du es in der Suche und unter „Meine Gerichte“. Mengen und Zutaten kannst du jederzeit ändern.", Modifier.padding(top = 6.dp))
        } },
        confirmButton = { TextButton(onClick = {
            scope.launch { repo.saveDish(d.copy(id = newId(), name = name, ts = System.currentTimeMillis())) }
            de.bauchgefuehl.app.logic.DishShare.pending.value = null
            Toast.makeText(ctx, "„$name“ unter „Meine Gerichte“ gespeichert", Toast.LENGTH_SHORT).show()
        }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = { de.bauchgefuehl.app.logic.DishShare.pending.value = null }) { Text("Abbrechen") } })
}
