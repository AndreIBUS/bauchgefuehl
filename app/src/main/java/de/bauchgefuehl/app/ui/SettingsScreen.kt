package de.bauchgefuehl.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.filled.Share

import androidx.compose.foundation.relocation.bringIntoViewRequester

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import de.bauchgefuehl.app.Reminders
import de.bauchgefuehl.app.Nudges
import de.bauchgefuehl.app.ai.ClaudeAi
import de.bauchgefuehl.app.ai.OtherAi
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.logic.dmy
import de.bauchgefuehl.app.logic.hm
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(repo: Repo, prefs: Prefs, dishes: List<de.bauchgefuehl.app.data.Dish> = emptyList(), onEditDish: (de.bauchgefuehl.app.data.Dish?) -> Unit = {}, onSetup: () -> Unit = {}, onTour: () -> Unit = {}, onFeedback: () -> Unit = {}, feedbackUnread: Int = 0, analysis: () -> Analysis) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    val stamp = LocalDate.now().toString()

    // Health Connect
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var syncing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { granted = Health.granted(ctx) }
    fun sync() = scope.launch {
        syncing = true
        runCatching { repo.saveDays(Health.sync(ctx)); repo.mergePeriods(Health.periods(ctx)); prefs.markHealthSync(System.currentTimeMillis()) }.onFailure { toast("Health Connect: ${it.message}") }
        syncing = false
    }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g -> granted = g; if (g.isNotEmpty()) sync() }

    // Benachrichtigungen
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        prefs.changeReminders(ok); Reminders.schedule(ctx); if (!ok) toast("Ohne Erlaubnis keine Erinnerungen")
    }

    // Dateien (Google Drive erscheint in der Dateiauswahl)
    var pending by remember { mutableStateOf("") }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(pending.toByteArray()) } }.onSuccess { toast("Gespeichert") }.onFailure { toast("Speichern fehlgeschlagen") }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching { repo.importJson(ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()) }
                .onSuccess { toast("$it Einträge eingelesen") }.onFailure { toast("Datei konnte nicht gelesen werden") }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Einstellungen", "Daten, Erinnerungen, Darstellung")

        var help by remember { mutableStateOf(false) }
        SectionCard("Hilfe") {
            Muted("Anleitung zu allen Funktionen – Schritt für Schritt, mit Bildern.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = { help = true }) { Text("Anleitung öffnen") }
                OutlinedButton(onClick = { (ctx as? android.app.Activity)?.let { Help.print(it) } }) { Text("Drucken / als PDF") }
            }
            Muted("Beim Drucken als Drucker „Als PDF speichern“ wählen.", Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                OutlinedButton(onClick = onSetup) { Text("Einrichtung") }
                OutlinedButton(onClick = onTour) { Text("Tour durch die App") }
            }
            Muted("Einrichtung: dein Profil Schritt für Schritt, zeigt was schon ausgefüllt ist. Tour: was wo eingetragen wird, bis zum Arztbericht.", Modifier.padding(top = 6.dp))
        }
        if (help) HelpDialog { help = false }
        // Feedback-Bereich nur, wenn der Server erreichbar ist
        val fbOnline by produceState(false) { value = de.bauchgefuehl.app.data.Feedback.online() }
        if (fbOnline) SectionCard("Feedback & Wünsche") {
            Muted("Fehler, Ideen oder Fragen direkt an André, den Entwickler – als kleiner Chat. Ohne Namen und ohne Konto.")
            if (feedbackUnread > 0) Text("💬 " + (if (feedbackUnread == 1) "Eine neue Antwort" else "$feedbackUnread neue Antworten") + " von André",
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = androidx.compose.material3.MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            Button(onClick = onFeedback, modifier = Modifier.padding(top = 10.dp)) { Text(if (feedbackUnread > 0) "Antwort lesen" else "Nachricht schreiben") }
        }

        AppShareCard()

        SectionCard("Health Connect") {
            when {
                Health.needsUpdate(ctx) -> { Muted("Health Connect muss aktualisiert werden."); OpenStore(ctx) }
                !Health.available(ctx) -> { Muted("Health Connect ist auf diesem Gerät nicht installiert."); OpenStore(ctx) }
                granted.isEmpty() -> {
                    Explain("Schritte, Schlaf, Puls und mehr", "Schritte, Schlaf, Puls, Ruhepuls, HRV, Sauerstoff, Atemfrequenz, Temperatur, Training, Gewicht, Kalorien, Blutdruck, Blutzucker, Achtsamkeit und Perioden automatisch übernehmen (Mi Fitness, Samsung Health, Fitbit, Google Fit, Zyklus-Apps u. a.). Nur lesend.")
                    Button(onClick = { hcLauncher.launch(Health.permissions(ctx)) }, modifier = Modifier.padding(top = 10.dp)) { Text("Verbinden") }
                }
                else -> {
                    Muted("Verbunden: ${granted.size} von ${Health.permissions(ctx).size} Datenarten freigegeben." +
                        if (prefs.lastHealthSync > 0) " Zuletzt abgeglichen ${prefs.lastHealthSync.dmy()} ${prefs.lastHealthSync.hm()}." else "")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Button(onClick = { sync() }, enabled = !syncing) { Text(if (syncing) "Lädt …" else "Jetzt abgleichen") }
                        OutlinedButton(onClick = { hcLauncher.launch(Health.permissions(ctx)) }) { Text("Freigaben") }
                    }
                    SourceCheck()
                    SleepCheck(granted)
                    RawCheck()
                }
            }
        }

        SectionCard("Erinnerung ans Befinden") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pop-up-Erinnerung", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(checked = prefs.remindersOn, onCheckedChange = { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { prefs.changeReminders(on); Reminders.schedule(ctx) }
                })
            }
            Explain("Fragt zu festen Zeiten nach dem Befinden", "Fragt zu festen Zeiten nach deinem Befinden. In der Benachrichtigung kannst du direkt Entspannt, Mittel oder Gestresst antippen.")
            if (prefs.remindersOn) {
                prefs.reminderTimes.forEachIndexed { i, (h, m) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        OutlinedButton(onClick = {
                            TimePickerDialog(ctx, { _, hh, mm -> prefs.changeTimes(prefs.reminderTimes.toMutableList().also { it[i] = hh to mm }.sortedBy { it.first * 60 + it.second }); Reminders.schedule(ctx) }, h, m, true).show()
                        }, modifier = Modifier.weight(1f)) { Text("%02d:%02d Uhr".format(h, m)) }
                        if (prefs.reminderTimes.size > 1) IconButton(onClick = { prefs.changeTimes(prefs.reminderTimes.filterIndexed { j, _ -> j != i }); Reminders.schedule(ctx) }) { Icon(Icons.Default.Close, "Entfernen") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (prefs.reminderTimes.size < 4) TextButton(onClick = { prefs.changeTimes((prefs.reminderTimes + (20 to 0)).sortedBy { it.first * 60 + it.second }); Reminders.schedule(ctx) }) { Text("Zeit hinzufügen") }
                    TextButton(onClick = { Reminders.show(ctx) }) { Text("Jetzt testen") }
                }
            }
        }

        val profileNow by repo.profile.collectAsState(initial = de.bauchgefuehl.app.data.Profile())
        MedReminderSection(prefs, profileNow)

        val nudgeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (!ok) { prefs.changeNudges(drink = false, meal = false); toast("Ohne Erlaubnis keine Erinnerungen") }
            Nudges.schedule(ctx)
        }
        fun nudge(drink: Boolean = prefs.drinkOn, every: Int = prefs.drinkEvery, meal: Boolean = prefs.mealOn, after: Int = prefs.mealAfter, from: Int = prefs.activeFrom, to: Int = prefs.activeTo) {
            val turnedOn = (drink && !prefs.drinkOn) || (meal && !prefs.mealOn)
            prefs.changeNudges(drink, every, meal, after, from, to)
            if (turnedOn && Build.VERSION.SDK_INT >= 33) nudgeLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else Nudges.schedule(ctx)
        }
        SectionCard("Erinnerung ans Trinken und Essen") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bitte trinken", fontWeight = FontWeight.SemiBold)
                    Explain("Erinnert ans Trinken", "Erinnert, wenn du so lange nichts getrunken hast. In der Benachrichtigung „+1 Glas“ antippen trägt es gleich ein.")
                }
                Switch(prefs.drinkOn, { nudge(drink = it) })
            }
            if (prefs.drinkOn) {
                val opts = linkedMapOf(1 to "jede Stunde", 2 to "alle 2 Std.", 3 to "alle 3 Std.")
                ChipsSingle(opts.values.toList(), opts[prefs.drinkEvery] ?: "alle 2 Std.") { v -> nudge(every = opts.entries.first { it.value == v }.key) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Bitte Mahlzeit eintragen", fontWeight = FontWeight.SemiBold)
                    Muted("Erinnert, wenn so lange keine Mahlzeit eingetragen wurde.")
                }
                Switch(prefs.mealOn, { nudge(meal = it) })
            }
            if (prefs.mealOn) {
                val opts = linkedMapOf(3 to "nach 3 Std.", 4 to "nach 4 Std.", 5 to "nach 5 Std.", 6 to "nach 6 Std.")
                ChipsSingle(opts.values.toList(), opts[prefs.mealAfter] ?: "nach 5 Std.") { v -> nudge(after = opts.entries.first { it.value == v }.key) }
            }
            if (prefs.drinkOn || prefs.mealOn) {
                Label("Nur zwischen")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { TimePickerDialog(ctx, { _, h, _ -> nudge(from = h.coerceAtMost(prefs.activeTo - 1)) }, prefs.activeFrom, 0, true).show() }) { Text("%02d:00".format(prefs.activeFrom)) }
                    Text("und")
                    OutlinedButton(onClick = { TimePickerDialog(ctx, { _, h, _ -> nudge(to = h.coerceAtLeast(prefs.activeFrom + 1)) }, prefs.activeTo, 0, true).show() }) { Text("%02d:00 Uhr".format(prefs.activeTo)) }
                }
                Muted("Nachts bleibt das Handy still. Android bündelt Erinnerungen, sie kommen daher auf ein paar Minuten genau.")
                TextButton(onClick = { Nudges.show(ctx, prefs.drinkOn) }) { Text("Jetzt testen") }
            }
        }

        (ctx as? androidx.fragment.app.FragmentActivity)?.let { act -> SectionCard("App-Sperre") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mit Fingerabdruck, Gesicht oder Code entsperren", fontWeight = FontWeight.SemiBold)
                    Muted("Wie beim Handy: es gilt die Displaysperre, die du in Android eingerichtet hast.")
                }
                Switch(prefs.lockOn, { on ->
                    if (on && !AppLock.canUse(act)) Toast.makeText(ctx, "Bitte zuerst in den Android-Einstellungen eine Displaysperre (PIN, Muster, Fingerabdruck) einrichten.", Toast.LENGTH_LONG).show()
                    else AppLock.prompt(act, if (on) "App-Sperre einschalten" else "App-Sperre ausschalten",
                        onOk = { prefs.changeLock(on = on); AppLock.applyRecents(act, on) })
                })
            }
            if (prefs.lockOn) {
                Label("Wieder sperren nach")
                val opts = linkedMapOf(0 to "sofort", 60 to "1 Minute", 300 to "5 Minuten", 900 to "15 Minuten")
                ChipsSingle(opts.values.toList(), opts[prefs.lockTimeout] ?: "1 Minute") { v -> prefs.changeLock(timeout = opts.entries.first { it.value == v }.key) }
                Explain("Wann die App-Sperre greift", "Zeit, die die App im Hintergrund sein darf (z. B. beim Wechsel zur Claude-App). Die Vorschau unter „Zuletzt verwendet“ wird ausgeblendet.")
            }
        } }

        SectionCard("Kalorienziel") {
            var goal by remember { mutableStateOf(if (prefs.kcalGoal > 0) prefs.kcalGoal.toString() else "") }
            NumField("kcal pro Tag (leer = automatisch)", goal, { goal = it; prefs.changeKcalGoal(it.toIntOrNull()?.takeIf { v -> v in 800..6000 } ?: 0) }, Modifier.fillMaxWidth(), decimal = false)
            Muted("Automatisch: Grundumsatz aus Geschlecht, Alter, Größe (Profil) und Gewicht (Health Connect) × 1,2. " +
                "Bewegung aus Health Connect kommt jeden Tag dazu – wie bei Lifesum.")
        }

        SectionCard("Getränke") {
            Label("Trinkziel pro Tag")
            val goals = listOf(1500, 2000, 2500, 3000)
            ChipsSingle(goals.map { "%.1f l".format(java.util.Locale.GERMANY, it / 1000.0) }, "%.1f l".format(java.util.Locale.GERMANY, prefs.waterGoal / 1000.0)) { v ->
                prefs.changeWater(goal = goals.first { "%.1f l".format(java.util.Locale.GERMANY, it / 1000.0) == v }) }
            Label("Glasgröße")
            val glasses = listOf(200, 250, 300, 500)
            ChipsSingle(glasses.map { "$it ml" }, "${prefs.glassMl} ml") { v -> prefs.changeWater(glass = v.removeSuffix(" ml").toInt()) }
            Muted("Mitgezählt werden Wasser aus dem Tracker und alle Einträge vom Typ „Getränk“ (Kaffee, Tee, Saft …).")
        }

        SectionCard("Smartwatch") {
            Explain("Für Uhren mit Wear OS", "Uhren mit Wear OS (z. B. Xiaomi Watch 2 Pro, Pixel Watch, Galaxy Watch) zeigen die Erinnerungen mit ihren Knöpfen: +1 Glas, Eingenommen, Entspannt/Mittel/Gestresst. Dafür in der Begleit-App der Uhr (z. B. Mi Fitness) Benachrichtigungen für Bauchgefühl erlauben.")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changeWatchNotify(!prefs.watchNotifyOn) }) {
                Column(Modifier.weight(1f)) {
                    Text("Erinnerungen auf der Uhr", fontWeight = FontWeight.SemiBold)
                    Muted(if (prefs.watchNotifyOn) "Trinken, Essen, Befinden und Medikamente erscheinen auch auf der Uhr, mit Knöpfen." else "Aus: Erinnerungen nur auf dem Handy.")
                }
                Switch(checked = prefs.watchNotifyOn, onCheckedChange = { prefs.changeWatchNotify(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changeWatchCalm(ctx, !prefs.watchCalm) }) {
                Column(Modifier.weight(1f)) {
                    Text("Stoppuhr auch auf der Smartwatch", fontWeight = FontWeight.SemiBold)
                    Muted(if (prefs.watchCalm) "Die Stoppuhr „Ruhe im Bauch“ erscheint auch auf einer Wear-OS-Uhr, mit „Jetzt ist Ruhe“. Dafür lässt sie sich auf dem Handy wegwischen." else "Aus: Die Stoppuhr bleibt fest in der Statusleiste, erscheint aber nicht auf der Uhr.")
                }
                Switch(checked = prefs.watchCalm, onCheckedChange = { prefs.changeWatchCalm(ctx, it) })
            }
        }

        SectionCard("Darstellung") {
            val opts = linkedMapOf("system" to "Automatisch (wie Gerät)", "light" to "Hell", "dark" to "Dunkel")
            ChipsSingle(opts.values.toList(), opts[prefs.theme] ?: "Automatisch (wie Gerät)") { v -> prefs.changeTheme(opts.entries.first { it.value == v }.key) }
            Text("Schriftgröße in der App", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            val sizes = linkedMapOf("system" to "Wie Handy", "limit" to "Begrenzt", "normal" to "Normal", "small" to "Klein")
            ChipsSingle(sizes.values.toList(), sizes[prefs.textSize] ?: "Wie Handy") { v -> prefs.changeTextSize(sizes.entries.first { it.value == v }.key) }
            val sys = ctx.resources.configuration.fontScale
            Muted("Am Handy eingestellt: ${(sys * 100).toInt()} %. " + when (prefs.textSize) {
                "limit" -> "Die App wird höchstens 110 % groß, der Rest des Handys bleibt, wie er ist."
                "normal" -> "Die App nutzt immer die normale Größe (100 %)."
                "small" -> "Die App nutzt eine etwas kleinere Schrift (90 %)."
                else -> "Die App folgt der Schriftgröße des Handys. Bricht Text unschön um, hilft „Begrenzt“."
            })
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changePortrait(!prefs.portrait) }) {
                Column(Modifier.weight(1f)) {
                    Text("Immer Hochformat", fontWeight = FontWeight.SemiBold)
                    Muted(if (prefs.portrait) "Die App dreht sich nicht mit, wenn du das Handy quer hältst." else "Die App folgt der Drehung des Handys (wenn die automatische Drehung an ist).")
                }
                Switch(checked = prefs.portrait, onCheckedChange = { prefs.changePortrait(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changeStreak(!prefs.streakOn) }) {
                Column(Modifier.weight(1f)) {
                    Text("Tagesring und „Tage in Folge“", fontWeight = FontWeight.SemiBold)
                    Muted(if (prefs.streakOn) "Zeigt im Tagebuch, welche Bereiche heute eingetragen sind und wie viele Tage du schon dabei bist." else "Aus: kein Tagesring im Tagebuch.")
                }
                Switch(checked = prefs.streakOn, onCheckedChange = { prefs.changeStreak(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changeUsual(!prefs.usualOn) }) {
                Column(Modifier.weight(1f)) {
                    Text("Vorschlag „… wie immer?“", fontWeight = FontWeight.SemiBold)
                    Muted(if (prefs.usualOn) "Das Tagebuch schlägt zur Essenszeit deine übliche Mahlzeit vor. Mit ✕ blendest du ihn für die Mahlzeit heute aus." else "Aus: Das Tagebuch schlägt keine übliche Mahlzeit vor.")
                }
                Switch(checked = prefs.usualOn, onCheckedChange = { prefs.changeUsual(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clickable { prefs.changeUrine(!Flags.urine.value) }) {
                Column(Modifier.weight(1f)) {
                    Text("Kachel „Urin“ (Wasserlassen)", fontWeight = FontWeight.SemiBold)
                    Muted("Fünfte Kachel im Tagebuch: Harndrang, Urinfarbe, nachts, Brennen. Sinnvoll bei Reizblase, häufigem Harndrang oder vor einem Urologen-Termin.")
                }
                Switch(Flags.urine.value, { prefs.changeUrine(it) })
            }
        }

        SectionCard("Lebensmittelsuche") {
            Text("Bevorzugte Läden", fontWeight = FontWeight.SemiBold)
            Explain("Deine Läden zuerst in der Suche", "Produkte aus diesen Läden stehen in der Online-Suche oben (erkannt am Laden oder an der Eigenmarke, z. B. Milbona → Lidl). Andere Treffer bleiben darunter sichtbar.")
            Spacer(Modifier.height(6.dp))
            ChipsMulti(Shops.ALL.associate { it.key to it.name }, prefs.shops) { k -> prefs.changeShops(if (k in prefs.shops) prefs.shops - k else prefs.shops + k) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("FODMAP-Ampel", fontWeight = FontWeight.SemiBold)
                    Muted("Zeigt bei Lebensmitteln und Mahlzeiten, ab welcher Menge FODMAPs (schwer verdauliche Zucker) viel werden.")
                }
                Switch(Flags.fodmap.value, { prefs.changeFodmap(it) })
            }
            var fInfo by remember { mutableStateOf(false) }
            TextButton(onClick = { fInfo = true }, contentPadding = PaddingValues(0.dp)) { Text("Was ist FODMAP?") }
            if (fInfo) FodmapInfoDialog { fInfo = false }
            Muted("Die Suche versteht auch mehrere Wörter („Bratkartoffeln mit Speck und Zwiebel“), schaut dabei in die Zutaten und korrigiert kleine Tippfehler.", Modifier.padding(top = 6.dp))
        }

        FavoritesSection(profileNow, analysis().entries) { l -> scope.launch { repo.saveProfile(repo.profileOnce().copy(favs = l)) } }

        DishesSection(dishes, onEditDish) { id -> scope.launch { repo.delete(id) } }

        AutoBackupSection()

        SectionCard("Export und Backup") {
            Explain("Sicherung auf Google Drive möglich", "Beim Speichern kannst du Google Drive als Ziel wählen. Außerdem sichert Android die App-Daten automatisch in deinem Google-Konto, wenn die Gerätesicherung aktiv ist.")
            Button(onClick = { pending = analysis().csv(); createDoc.launch("bauchgefuehl-$stamp.csv") }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("CSV exportieren (Excel, Google Tabellen)") }
            OutlinedButton(onClick = { scope.launch { pending = repo.exportJson(); createDoc.launch("bauchgefuehl-backup-$stamp.json") } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Backup speichern") }
            OutlinedButton(onClick = { openDoc.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Backup einlesen (auch aus der Web-Version)") }
        }

        DoctorReportCard(analysis(), prefs) { q -> scope.launch { repo.saveProfile(analysis().profile.copy(questions = q)) } }

        VisionSection()

        AiKeySection()

        UpdateSection()

        SectionCard("Datenschutz") {
            Muted("Alle Daten bleiben auf deinem Gerät. Ins Internet gehen nur: die Lebensmittelsuche (Barcode oder Suchbegriff an Open Food Facts), die Update-Prüfung, das einmalige Laden der Offline-Fotoerkennung (GitHub) und – nur wenn du sie nutzt – KI-Anfragen an den gewählten Anbieter (Claude API oder einen anderen; Foto, Beschreibung oder Auswertung, ohne Namen). Health-Connect-Daten werden nur gelesen.")
            Muted("Lebensmitteldaten: Open Food Facts (ODbL)", Modifier.padding(top = 8.dp))
        }

        SectionCard("Lizenzen und Quellen") {
            var open by remember { mutableStateOf(false) }
            Muted("Bauchgefühl ist kostenlos und nicht kommerziell. Alle Texte, Bilder, das Logo, die Nährwert-Richtwerte und die FODMAP-Mengen sind selbst erstellt; die FODMAP-Mengen sind eigene gerundete Schätzungen und keine Daten der Monash University.")
            TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp)) { Text(if (open) "Weniger" else "Verwendete Bausteine anzeigen") }
            if (open) listOf(
                "Open Food Facts – Lebensmitteldatenbank, © Open Food Facts contributors, Open Database License (ODbL); Bilder CC BY-SA",
                "Google AIY Vision Classifier Food V1 – Apache License 2.0",
                "Google ML Kit (Barcode, Texterkennung, Bildklassifizierung) – Google ML Kit Terms",
                "AndroidX, Jetpack Compose, Room, Health Connect, WorkManager – Apache License 2.0",
                "Kotlin, kotlinx.coroutines – Apache License 2.0",
                "Anthropic Java SDK – MIT License",
                "OkHttp, Okio – Apache License 2.0",
                "Jackson – Apache License 2.0",
                "ZXing – Apache License 2.0",
                "Guava, Error Prone, J2ObjC Annotations – Apache License 2.0",
                "OpenTelemetry, Swagger Core, victools jsonschema-generator, JSpecify – Apache License 2.0",
                "SLF4J, Checker Framework Annotations, Standard Webhooks – MIT License",
                "JSR-305 Annotations – BSD License",
            ).forEach { Muted("• $it", Modifier.padding(top = 2.dp)) }
        }

        InputLogSection()
    }
}

@Composable
private fun OpenStore(ctx: android.content.Context) {
    TextButton(onClick = {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }) { Text("Im Play Store öffnen") }
}

/** Zeigt je Datenart, ob sie freigegeben ist, wie viele Werte der letzten 7 Tage ankommen und aus welcher App. */
@Composable
private fun SourceCheck() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Health.Source>?>(null) }
    TextButton(onClick = { scope.launch { list = runCatching { Health.sources(ctx) }.getOrDefault(emptyList()) } }, modifier = Modifier.padding(top = 4.dp)) {
        Text(if (list == null) "Was liefert meine Uhr? (letzte 7 Tage)" else "Erneut prüfen")
    }
    list?.let { l ->
        l.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(s.label, Modifier.width(150.dp), fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp))
                Text(when { !s.allowed -> "nicht freigegeben"; s.count == 0 && s.error?.startsWith("letzter Wert") == true -> "in 7 Tagen keine Werte, ${s.error}"; s.count == 0 && s.error != null -> "Lesefehler – ${s.error}"; s.count == 0 -> "keine Werte"
                    else -> "${s.count} · ${s.apps.joinToString(", ")}" + (s.error?.let { " ($it)" } ?: "") },
                    fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp),
                    color = if (s.allowed && s.count > 0) MaterialTheme.colorScheme.onSurface else LocalExtra.current.muted)
            }
        }
        Muted("Einen Stresswert gibt es in Health Connect nicht – die App schätzt die „Anspannung laut Uhr“ selbst aus Ruhepuls und HRV, wenn sie ankommen. Fehlt eine Datenart, muss die Uhr-App sie freigeben: in der Health-Connect-App unter App-Berechtigungen → z. B. Mi Fitness → „Schreiben“ alles einschalten, oder in der Uhr-App unter Health Connect.", Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun RawCheck() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }
    TextButton(onClick = { scope.launch { text = runCatching { Health.rawToday(ctx) }.getOrElse { "Fehler: ${it.message}" } } }) { Text("Schritte & Kalorien prüfen (Rohdaten heute)") }
    text?.let { t ->
        AlertDialog(onDismissRequest = { text = null }, title = { Text("Rohdaten aus Health Connect") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(t, fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) } },
            confirmButton = { TextButton(onClick = {
                (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Rohdaten", t))
                Toast.makeText(ctx, "Kopiert", Toast.LENGTH_SHORT).show()
            }) { Text("Kopieren") } },
            dismissButton = { TextButton(onClick = { text = null }) { Text("Schließen") } })
    }
}

@Composable
private fun SleepCheck(granted: Set<String>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nights by remember { mutableStateOf<List<Health.Night>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val sleepPerm = androidx.health.connect.client.permission.HealthPermission.getReadPermission(androidx.health.connect.client.records.SleepSessionRecord::class)
    if (sleepPerm !in granted) { Muted("Schlaf ist nicht freigegeben. Tippe auf „Freigaben“ und erlaube Schlaf.", Modifier.padding(top = 10.dp)); return }
    TextButton(onClick = { scope.launch { err = null; runCatching { Health.sleepCheck(ctx) }.onSuccess { nights = it }.onFailure { err = "Schlaf konnte nicht gelesen werden." } } },
        modifier = Modifier.padding(top = 4.dp)) { Text(if (nights == null) "Schlaf der letzten 14 Nächte prüfen" else "Erneut prüfen") }
    err?.let { Muted(it) }
    nights?.let { list ->
        list.forEach { n ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(n.date.format(java.time.format.DateTimeFormatter.ofPattern("EE dd.MM.", java.util.Locale.GERMANY)), modifier = Modifier.width(92.dp))
                if (n.sessions == 0) Text("fehlt", color = LocalExtra.current.warn, fontWeight = FontWeight.SemiBold)
                else Column {
                    Text("%d:%02d Std.".format(n.minutes / 60, n.minutes % 60) + if (n.sessions > 1) " (${n.sessions} Einträge)" else "", fontWeight = FontWeight.SemiBold)
                    Muted(n.sources.joinToString(", ") { Health.appName(ctx, it) })
                }
            }
        }
        val missing = list.count { it.sessions == 0 }
        if (missing > 0) Muted("$missing Nächte fehlen in Health Connect. Das liegt meist an der Quell-App: In Samsung Health unter Einstellungen → Health Connect das Schreiben von Schlaf erlauben; " +
            "bei Uhren muss die Uhr vorher mit dem Handy synchronisiert haben. Fehlt eine Nacht hier, sieht sie auch keine andere App.", Modifier.padding(top = 8.dp))
        else Muted("Alle Nächte sind da. Mehrere Apps für dieselbe Nacht werden nicht doppelt gezählt, Wachphasen abgezogen.", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun AutoBackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val uri = remember(tick) { de.bauchgefuehl.app.AutoBackup.uri(ctx) }
    val last = remember(tick) { de.bauchgefuehl.app.AutoBackup.last(ctx) }
    val err = remember(tick) { de.bauchgefuehl.app.AutoBackup.error(ctx) }
    val name = remember(tick) { de.bauchgefuehl.app.AutoBackup.name(ctx) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u: Uri? ->
        if (u != null) scope.launch {
            busy = true
            val n = runCatching { ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull() ?: "Backup-Datei"
            val ok = de.bauchgefuehl.app.AutoBackup.enable(ctx, u, n)
            busy = false; tick++
            Toast.makeText(ctx, if (ok) "Automatische Sicherung eingerichtet" else "Datei ließ sich nicht beschreiben", Toast.LENGTH_SHORT).show()
        }
    }
    SectionCard("Automatische Sicherung") {
        if (uri == null) {
            Explain("Tägliche Sicherung in eine Datei", "Sichert deine Einträge einmal täglich von selbst in eine Datei, die du auswählst. Tipp: In der Dateiauswahl links „Drive“ wählen – dann liegt das Backup in deinem Google Drive. Ein extra Login ist nicht nötig.")
            Button(onClick = { pick.launch("bauchgefuehl-auto-backup.json") }, enabled = !busy, modifier = Modifier.padding(top = 10.dp)) { Text("Backup-Datei wählen") }
        } else {
            Text(name, fontWeight = FontWeight.SemiBold)
            Muted(if (last > 0) "Zuletzt gesichert: ${last.dmy()} ${last.hm()} Uhr · danach täglich" else "Noch nicht gesichert")
            err?.let { Text(it, color = LocalExtra.current.warn, modifier = Modifier.padding(top = 6.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = { scope.launch { busy = true; val ok = de.bauchgefuehl.app.AutoBackup.run(ctx); busy = false; tick++
                    Toast.makeText(ctx, if (ok) "Gesichert" else "Sicherung fehlgeschlagen", Toast.LENGTH_SHORT).show() } }, enabled = !busy) { Text(if (busy) "Sichert …" else "Jetzt sichern") }
                OutlinedButton(onClick = { pick.launch("bauchgefuehl-auto-backup.json") }, enabled = !busy) { Text("Andere Datei") }
            }
            TextButton(onClick = { de.bauchgefuehl.app.AutoBackup.disable(ctx); tick++ }) { Text("Ausschalten") }
            Muted("Wiederherstellen: unten „Backup einlesen“ und diese Datei wählen.")
        }
    }
}

@Composable
private fun VisionSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(FoodVision.ready(ctx)) }
    var dl by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    SectionCard("Fotoerkennung offline") {
        Explain("Erkennung auf dem Handy, ohne Internet", "„Foto vom Essen“ erkennt Gerichte direkt auf dem Handy – kostenlos, ohne Internet, das Foto bleibt auf dem Gerät. Erkannt werden rund 2000 Gerichte (z. B. Pizza, Lasagne, Schnitzel, Suppe, Kuchen), keine einzelnen Zutaten oder Mengen.")
        if (ready) {
            Text("✓ Eingerichtet (${FoodVision.MB} MB)", fontWeight = FontWeight.SemiBold, color = Sage, modifier = Modifier.padding(top = 10.dp))
            TextButton(onClick = { FoodVision.delete(ctx); ready = false; msg = null }) { Text("Modell löschen") }
        } else {
            Button(enabled = dl == null, onClick = {
                scope.launch {
                    dl = 0f; msg = null
                    runCatching { FoodVision.download(ctx) { dl = it } }.onSuccess { ready = true }.onFailure { msg = it.message ?: "Download fehlgeschlagen." }
                    dl = null
                }
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(dl?.let { "Lädt … ${(it * 100).toInt()} %" } ?: "Einrichten (einmalig ${FoodVision.MB} MB laden)") }
            dl?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding(top = 6.dp)) }
        }
        msg?.let { Text(it, color = LocalExtra.current.warn, modifier = Modifier.padding(top = 6.dp)) }
        Muted("Modell: Google AIY Food V1 (Apache 2.0)", Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun InputLogSection() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var on by remember { mutableStateOf(InputLog.enabled) }
    var count by remember { mutableStateOf(InputLog.size()) }
    var show by remember { mutableStateOf<String?>(null) }
    // Versteckt: nur eine unauffällige Zeile ganz unten, aufklappbar; beim Aufklappen mitscrollen
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(open) { if (open) { kotlinx.coroutines.delay(80); bring.bringIntoView() } }
    TextButton(onClick = { open = !open; count = InputLog.size() }, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text("Für Rückmeldungen: Eingabe-Protokoll " + if (open) "▴" else "▾", color = LocalExtra.current.muted)
    }
    if (open) Box(Modifier.bringIntoViewRequester(bring)) { SectionCard("Eingabe-Protokoll", collapsible = false) {
        Explain("Woher Lebensmittel und Medikamente kamen", "Hält fest, woher Lebensmittel und Medikamente kamen (Barcode, Suche, Foto, Zutatenliste, KI, Medikationsplan) und was die App daraus gemacht hat: Nährwerte, Auslöser und warum, Alkohol, Koffein, Süßstoff. Bleibt auf dem Handy, bis du es selbst teilst – zum Beispiel per WhatsApp zusammen mit einem Foto der Verpackung, wenn etwas falsch erkannt wurde.")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { on = !on; InputLog.setEnabled(ctx, on) }.padding(top = 8.dp)) {
            Text("Protokoll führen", Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = { on = it; InputLog.setEnabled(ctx, it) })
        }
        Muted("$count Einträge gespeichert")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(enabled = count > 0, onClick = {
                val t = "Bauchgefühl ${de.bauchgefuehl.app.BuildConfig.VERSION_NAME} – Eingabe-Protokoll\n\n" + InputLog.read()
                val f = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }.let { java.io.File(it, "eingabe-protokoll.txt") }.apply { writeText(t) }
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, "Bauchgefühl Eingabe-Protokoll").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "Protokoll teilen"))
            }) { Text("Teilen") }
            OutlinedButton(enabled = count > 0, onClick = { show = InputLog.read() }) { Text("Ansehen") }
            TextButton(enabled = count > 0, onClick = { InputLog.clear(); count = 0 }) { Text("Löschen") }
        }
    } }
    show?.let { t ->
        AlertDialog(onDismissRequest = { show = null }, title = { Text("Eingabe-Protokoll") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(t.lines().takeLast(400).joinToString("\n"), fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) } },
            confirmButton = { TextButton(onClick = { show = null }) { Text("Schließen") } })
    }
}

/** Favoriten der Lebensmittelsuche: Name und Standardmenge ändern, löschen. */
@Composable
private fun FavoritesSection(profile: de.bauchgefuehl.app.data.Profile, entries: List<de.bauchgefuehl.app.data.Entry>, onChange: (List<de.bauchgefuehl.app.data.Fav>) -> Unit) {
    val favs = profile.favs
    val use = remember(entries) { de.bauchgefuehl.app.data.FavUse.counts(entries.filterIsInstance<de.bauchgefuehl.app.data.Meal>()) }
    var edit by remember { mutableStateOf<de.bauchgefuehl.app.data.Fav?>(null) }
    SectionCard("Favoriten (${favs.size})") {
        Muted(if (favs.isEmpty()) "Noch keine Favoriten. Beim Eintragen einer Mahlzeit das ♡ neben einem Lebensmittel oder Getränk antippen. Favoriten stehen in der Suche ganz oben – passend zur Mahlzeit sortiert."
            else "Stehen in der Suche ganz oben, sortiert danach, wozu du sie meist isst. Antippen zum Ändern von Name und Standardmenge.")
        favs.sortedBy { it.key }.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Column(Modifier.weight(1f).clickable { edit = f }) {
                    Text("♥ " + f.item.name, fontWeight = FontWeight.SemiBold)
                    Muted((f.brand.takeIf { it.isNotBlank() }?.let { "$it · " } ?: "") + "${f.item.g.toInt()} g · ${f.item.kcal.toInt()} kcal" + (de.bauchgefuehl.app.data.FavUse.hint(use, f)?.let { " · $it" } ?: ""), maxLines = 2)
                }
                TextButton(onClick = { onChange(favs.filter { it.key != f.key }) }) { Text("Entfernen") }
            }
        }
    }
    edit?.let { f ->
        var name by remember(f) { mutableStateOf(f.item.name) }
        var g by remember(f) { mutableStateOf(f.item.g.toInt().toString()) }
        var brand by remember(f) { mutableStateOf(f.brand) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text("Favorit bearbeiten") },
            text = { Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(brand, { brand = it }, label = { Text("Marke (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(g, { g = it.filter { c -> c.isDigit() || c == ',' } }, label = { Text("Standardmenge (g bzw. ml)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            } },
            confirmButton = { TextButton(onClick = {
                val n = name.trim().ifBlank { f.item.name }
                val grams = g.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: f.item.g
                onChange(favs.map { if (it.key == f.key) it.copy(item = it.item.copy(name = n, g = grams), brand = brand.trim()) else it }); edit = null
            }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("Abbrechen") } })
    }
}

/** Eigene Gerichte und Lebensmittel: anlegen, bearbeiten, löschen. */
@Composable
private fun DishesSection(dishes: List<de.bauchgefuehl.app.data.Dish>, onEdit: (de.bauchgefuehl.app.data.Dish?) -> Unit, onDelete: (String) -> Unit) {
    var ask by remember { mutableStateOf<de.bauchgefuehl.app.data.Dish?>(null) }
    SectionCard("Meine Gerichte & Lebensmittel") {
        Muted(if (dishes.isEmpty()) "Häufige Gerichte einmal anlegen, z. B. dein Frühstück oder „Pellkartoffeln mit Quark“. Beim Eintragen einer Mahlzeit stehen sie dann oben in der Suche und unter „Meine Gerichte“."
            else "Antippen zum Bearbeiten. Beim Eintragen einer Mahlzeit stehen sie oben in der Suche und unter „Meine Gerichte“.")
        dishes.forEach { d ->
            val it = d.asItem()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Column(Modifier.weight(1f).clickable { onEdit(d) }) {
                    Text(d.name, fontWeight = FontWeight.SemiBold)
                    Muted("${it.g.toInt()} g · ${it.kcal.toInt()} kcal" + (it.fat?.let { f -> " · F ${f.toInt()} g" } ?: "") +
                        if (d.items.size > 1) " · " + d.items.joinToString(", ") { i -> i.name } else "", maxLines = 2)
                }
                val c = LocalContext.current
                IconButton(onClick = { de.bauchgefuehl.app.logic.DishShare.share(c, d) }) { Icon(androidx.compose.material.icons.Icons.Filled.Share, contentDescription = "„${d.name}“ teilen") }
                TextButton(onClick = { ask = d }) { Text("Löschen") }
            }
        }
        Button(onClick = { onEdit(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("+ Neues Gericht") }
        val c = LocalContext.current
        OutlinedButton(onClick = {
            val t = (c.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(c)?.toString()
            de.bauchgefuehl.app.logic.DishShare.decode(t)?.let { de.bauchgefuehl.app.logic.DishShare.pending.value = it }
                ?: android.widget.Toast.makeText(c, "Keine Gericht-Nachricht kopiert. In WhatsApp die Nachricht lange drücken und „Kopieren“ wählen.", android.widget.Toast.LENGTH_LONG).show()
        }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Geteiltes Gericht einfügen") }
        Muted("Das Teilen-Symbol schickt ein Gericht z. B. per WhatsApp. Wer Bauchgefühl hat, kopiert die Nachricht und tippt hier auf „Geteiltes Gericht einfügen“.", Modifier.padding(top = 4.dp))
    }
    ask?.let { d -> AlertDialog(onDismissRequest = { ask = null }, title = { Text("„${d.name}“ löschen?") },
        text = { Text("Bereits eingetragene Mahlzeiten bleiben unverändert.") },
        confirmButton = { TextButton(onClick = { onDelete(d.id); ask = null }) { Text("Löschen") } },
        dismissButton = { TextButton(onClick = { ask = null }) { Text("Abbrechen") } }) }
}

@Composable
private fun AiKeySection() {
    val ctx = LocalContext.current
    var provider by remember { mutableStateOf(OtherAi.provider(ctx)) }
    SectionCard("KI-Funktionen (optional)") {
        Explain("Kostenlos über die Claude-App", "Ohne Schlüssel und kostenlos: Fotos, Beschreibungen und die Einschätzung laufen über die Claude-App mit deinem claude.ai-Konto (senden, Antwort kopieren, zurück). Zutatenlisten liest die App selbst.")
        Muted("Optional bequemer – alles direkt in der App: eigener API-Schlüssel bei einem KI-Anbieter deiner Wahl.", Modifier.padding(top = 6.dp))
        Label("Anbieter")
        val opts = linkedMapOf("claude" to "Claude (Anthropic)").apply { OtherAi.PROVIDERS.forEach { put(it.key, it.name) } }
        ChipsSingle(opts.values.toList(), opts[provider] ?: "Claude (Anthropic)") { v ->
            provider = opts.entries.first { it.value == v }.key; OtherAi.setProvider(ctx, provider)
        }
        if (provider == "claude") ClaudeKeyBlock() else key(provider) { OtherKeyBlock(provider) }
        Muted("Der Schlüssel bleibt nur auf diesem Gerät und ist nicht im Backup. An den gewählten Anbieter gehen nur Foto, Beschreibung oder der Auswertungsbericht – ohne Namen.", Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun OtherKeyBlock(p: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = OtherAi.info(p) ?: return
    var key by remember { mutableStateOf(OtherAi.key(ctx, p)) }
    var model by remember { mutableStateOf(OtherAi.model(ctx, p)) }
    var base by remember { mutableStateOf(OtherAi.base(ctx, p)) }
    var input by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun save(k: String) = scope.launch {
        busy = true; msg = null
        val (err, better) = OtherAi.test(p, base, k, model)
        if (err == null) {
            val m = better ?: model
            OtherAi.save(ctx, p, k, m, base); key = k; model = m
            msg = true to "Gespeichert. Foto- und Textauswertung laufen jetzt über ${info.name}." + (better?.let { " Modell „$it“ gewählt, weil das eingetragene nicht angeboten wird." } ?: "")
        } else msg = false to err
        busy = false
    }
    Muted(info.hint, Modifier.padding(top = 8.dp))
    info.keyUrl?.let { u -> OutlinedButton(onClick = { open(u) }, modifier = Modifier.padding(top = 6.dp)) { Text("Schlüssel holen") } }
    if (p == "custom") OutlinedTextField(base, { base = it.trim() }, label = { Text("Adresse, z. B. https://…/v1") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    OutlinedTextField(model, { model = it.trim() }, label = { Text("Modell") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    Explain("Modell muss Bilder verstehen", "Für Fotos muss das Modell Bilder verstehen. Der Vorschlag passt; ändern nur, wenn du ein anderes nutzen möchtest.")
    if (key.isNotBlank()) {
        Text("✓ KI aktiv über ${info.name}", fontWeight = FontWeight.SemiBold, color = Sage, modifier = Modifier.padding(top = 10.dp))
        Muted("Schlüssel: ${key.take(6)}…${key.takeLast(4)}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(enabled = !busy, onClick = { save(key) }) { Text(if (busy) "Prüfe …" else "Modell speichern") }
            TextButton(onClick = { key = ""; OtherAi.clear(ctx, p); msg = null }) { Text("Entfernen") }
        }
    } else {
        Button(enabled = !busy, onClick = {
            val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
            val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
            if (t.isBlank()) msg = false to "Die Zwischenablage ist leer. Kopiere zuerst den Schlüssel." else save(t)
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (busy) "Prüfe …" else "Schlüssel aus Zwischenablage einfügen") }
        OutlinedTextField(input, { input = it.trim() }, label = { Text("oder Schlüssel von Hand") }, singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        if (input.isNotBlank()) Button(enabled = !busy, onClick = { save(input) }, modifier = Modifier.padding(top = 6.dp)) { Text("Prüfen und speichern") }
    }
    msg?.let { (ok, t) -> Text(t, color = if (ok) Sage else LocalExtra.current.warn, modifier = Modifier.padding(top = 8.dp)) }
}

@Composable
private fun ClaudeKeyBlock() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(ClaudeAi.key(ctx)) }
    var show by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun save(k: String) = scope.launch {
        busy = true; msg = null
        val err = ClaudeAi.test(k)
        if (err == null) { ClaudeAi.setKey(ctx, k); key = k; msg = true to "Schlüssel funktioniert und ist gespeichert. Foto- und Textauswertung sind jetzt aktiv." }
        else msg = false to err
        busy = false
    }
    run {
        Muted("Claude-Schlüssel: kostenlos, bezahlt wird nur die Nutzung vom Guthaben (etwa 1–3 Cent pro Foto).", Modifier.padding(top = 8.dp))
        if (key.isNotBlank()) {
            Text("✓ KI aktiv", fontWeight = FontWeight.SemiBold, color = Sage, modifier = Modifier.padding(top = 10.dp))
            Muted("Schlüssel: ${key.take(10)}…${key.takeLast(4)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { open("https://console.anthropic.com/settings/billing") }) { Text("Guthaben ansehen") }
                TextButton(onClick = { key = ""; ClaudeAi.setKey(ctx, ""); msg = null }) { Text("Entfernen") }
            }
        } else {
            Text("Schlüssel einrichten (optional)", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            @Composable fun Step(n: Int, text: String, button: String?, url: String?) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text("$n", fontWeight = FontWeight.Bold, color = Apricot, modifier = Modifier.width(22.dp))
                    Text(text, modifier = Modifier.weight(1f), fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp))
                    if (button != null && url != null) TextButton(onClick = { open(url) }) { Text(button) }
                }
            }
            Step(1, "Konto bei Anthropic anlegen (eigenes Konto, nicht claude.ai)", "Öffnen", "https://console.anthropic.com/")
            Step(2, "Unter Billing Guthaben aufladen, z. B. 5 €", "Billing", "https://console.anthropic.com/settings/billing")
            Step(3, "„Create Key“ tippen, Namen „Bauchgefühl“ eingeben, Schlüssel kopieren", "API Keys", "https://console.anthropic.com/settings/keys")
            Step(4, "Zurück in die App und hier einfügen", null, null)
            Button(enabled = !busy, onClick = {
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
                if (t.isBlank()) msg = false to "Die Zwischenablage ist leer. Kopiere den Schlüssel in Schritt 3." else save(t)
            }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (busy) "Prüfe …" else "Schlüssel aus Zwischenablage einfügen") }
            TextButton(onClick = { show = !show }) { Text(if (show) "Manuelle Eingabe ausblenden" else "Oder von Hand eingeben") }
            if (show) {
                var manual by remember { mutableStateOf("") }
                OutlinedTextField(manual, { manual = it.trim() }, label = { Text("sk-ant-…") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button(enabled = !busy && manual.isNotBlank(), onClick = { save(manual) }, modifier = Modifier.padding(top = 6.dp)) { Text("Prüfen und speichern") }
            }
        }
        msg?.let { (ok, t) -> Text(t, color = if (ok) Sage else LocalExtra.current.warn, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** QR-Code zur neuesten Version auf GitHub, dazu Link kopieren und teilen. */
@Composable
fun AppShareCard() {
    val ctx = LocalContext.current
    val url = "https://github.com/${de.bauchgefuehl.app.Updater.repo.ifBlank { "AndreIBUS/bauchgefuehl" }}/releases/latest"
    SectionCard("App teilen") {
        Muted("Andere scannen den Code mit der Handykamera und laden die neueste Version direkt von GitHub. Die App ist kostenlos und ohne Werbung.")
        val qr = remember(url) { qrBitmap(url, 600) }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.foundation.Image(qr, "QR-Code zur App", Modifier.size(220.dp).background(androidx.compose.ui.graphics.Color.White, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(10.dp))
        }
        Text(url.removePrefix("https://"), fontSize = 13.sp, color = LocalExtra.current.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            ShareAction("⧉", "Link kopieren") {
                ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Bauchgefühl", url))
                android.widget.Toast.makeText(ctx, "Link kopiert", android.widget.Toast.LENGTH_SHORT).show()
            }
            ShareAction(null, "Teilen") {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_SUBJECT, "Bauchgefühl – Tagebuch für den Bauch")
                    .putExtra(android.content.Intent.EXTRA_TEXT, "Bauchgefühl – kostenloses Tagebuch für Reizdarm und Verdauung (Android): $url")
                ctx.startActivity(android.content.Intent.createChooser(i, "App teilen"))
            }
        }
    }
}

@Composable
private fun ShareAction(symbol: String?, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp)) {
        androidx.compose.material3.FilledTonalIconButton(onClick = onClick) {
            if (symbol != null) Text(symbol, fontSize = 22.sp) else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Share, null)
        }
        Text(label, fontSize = 13.sp)
    }
}

/** QR-Code als Bild (schwarz auf weiß, damit er auch im Dunkelmodus scannbar ist). */
fun qrBitmap(text: String, size: Int): androidx.compose.ui.graphics.ImageBitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
