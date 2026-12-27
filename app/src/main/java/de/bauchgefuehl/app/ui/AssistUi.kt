package de.bauchgefuehl.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.History
import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Profile

/** Einrichtungs-Assistent: geht die Abschnitte des Profils der Reihe nach durch und zeigt, was schon eingetragen ist. */
object Setup {
    data class Step(val key: String, val title: String, val intro: String, val summary: (Profile) -> String?)

    val STEPS = listOf(
        Step("person", "Über dich", "Geschlecht, Geburtsjahr und Größe. Daraus berechnet die App z. B. deinen Kalorienbedarf, und die Warnzeichen hängen vom Alter ab.") { p ->
            listOfNotNull(mapOf("w" to "weiblich", "m" to "männlich", "d" to "divers")[p.sex], p.born?.let { "geb. $it" }, p.height?.let { "$it cm" }).joinToString(", ").ifEmpty { null }
        },
        Step("reizdarm", "Dein Reizdarm", "Welcher Typ, seit wann und wie hat es angefangen? Das fragt fast jede Ärztin als Erstes.") { p ->
            listOfNotNull(K.SUBTYPES[p.sub]?.takeIf { p.sub.isNotEmpty() }, History.startText(p)).joinToString(" · ").ifEmpty { null }
        },
        Step("gesundheit", "Gesundheit", "Diagnosen, was schon untersucht wurde, Erkrankungen in der Familie und aktuelle Warnzeichen. Daraus leitet die App Hinweise ab, was noch abgeklärt werden sollte.") { p ->
            listOfNotNull(p.dx.size.takeIf { it > 0 }?.let { "$it Diagnosen" }, p.done.size.takeIf { it > 0 }?.let { "$it Untersuchungen" },
                p.fam.size.takeIf { it > 0 }?.let { "$it in der Familie" }, p.dxo.takeIf { it.isNotBlank() }).joinToString(", ").ifEmpty { null }
        },
        Step("lebensstil", "Rauchen und Vapen", "Ärztinnen fragen danach, weil Nikotin die Darmbewegung beeinflusst. Auch „früher“ ist wichtig.") { p -> History.smokeText(p) },
        Step("medis", "Medikamente", "Was du regelmäßig nimmst, z. B. per Scan des Medikationsplans, und bekannte Unverträglichkeiten. Manche Mittel verursachen selbst Darmbeschwerden; die App weist darauf hin.") { p ->
            listOfNotNull(p.meds.takeIf { it.isNotBlank() }, p.plan.size.takeIf { it > 0 }?.let { "Medikationsplan ($it)" }, p.intol.takeIf { it.isNotBlank() }?.let { "Unverträglich: $it" }).joinToString(" · ").ifEmpty { null }
        },
        Step("enzyme", "Medikamente zur Mahlzeit", "Nimmst du zum Essen etwas ein, z. B. Enzyme wie Pangrol? Dann rechnet die App bei jeder Mahlzeit die passende Menge aus und prüft, ob es reicht.") { p ->
            p.mealMeds.joinToString(", ") { it.name }.ifEmpty { null }
        },
        Step("alltag", "Arbeit und Urlaub", "Arbeitstage und Urlaube. So sieht die Auswertung, ob der Bauch in der Freizeit oder im Urlaub anders reagiert als im Arbeitsalltag.") { p ->
            listOfNotNull(de.bauchgefuehl.app.data.DayKind.WORKING[p.working]?.takeIf { p.working.isNotEmpty() }, p.away.size.takeIf { it > 0 }?.let { "$it Urlaube" }).joinToString(", ").ifEmpty { null }
        },
        Step("behandlung", "Bisherige Behandlungen", "Was hast du schon ausprobiert, und hat es geholfen? Das erspart im Arztgespräch viel Erinnern.") { p -> History.treatText(p.tried) },
        Step("faktoren", "Eigene Faktoren", "Optional: Was willst du beobachten, z. B. Kaffee, Alkohol oder Wetterumschwung? Du hakst es dann im Befinden an.") { p -> p.factors.joinToString(", ").ifEmpty { null } },
        Step("frageboegen", "Fragebögen", "Zwei kurze Checks für Beschwerden und Stimmung. Alle 4 Wochen wiederholt zeigen sie, ob es besser wird.") { p ->
            p.checks.size.takeIf { it > 0 }?.let { "$it ausgefüllt" }
        },
        Step("erinnerungen", "Erinnerungen und Uhr", "Erinnerungen ans Befinden, Trinken und an Medikamente sowie Health Connect (Schlaf, Schritte, Puls) richtest du in den Einstellungen ein.") { _ -> null },
    )
}

@Composable
fun SetupScreen(profile: Profile, analysis: de.bauchgefuehl.app.logic.Analysis?, known: List<de.bauchgefuehl.app.data.Med>,
                onSave: (Profile) -> Unit, onSettings: () -> Unit, onTour: () -> Unit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(-1) } // -1 = Übersicht
    androidx.activity.compose.BackHandler { if (step >= 0) step = -1 else onDone() }
    val steps = Setup.STEPS
    if (step < 0) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Header("Einrichtung", "Dein Profil Schritt für Schritt")
            Row(Modifier.padding(horizontal = 16.dp)) { TextButton(onClick = onDone, contentPadding = PaddingValues(0.dp)) { Text("‹ Zurück") } }
            val open = steps.indexOfFirst { it.key != "erinnerungen" && it.summary(profile) == null }
            SectionCard {
                Text(if (open < 0) "Alles eingerichtet 👍" else "${steps.count { it.key != "erinnerungen" && it.summary(profile) != null }} von ${steps.size - 1} Punkten ausgefüllt", fontWeight = FontWeight.Bold)
                Muted("Je mehr du angibst, desto besser werden Auswertung, Warnzeichen und Arztbericht. Alles ist freiwillig, du kannst jederzeit zurückkommen und ändern.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    if (open >= 0) Button(onClick = { step = open }) { Text("Weiter bei Offenem") }
                    OutlinedButton(onClick = { step = 0 }) { Text("Alle durchgehen") }
                }
            }
            steps.forEachIndexed { i, s ->
                val sum = s.summary(profile)
                Surface(onClick = { step = i }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                        Text(if (sum != null) "✓" else "${i + 1}", fontWeight = FontWeight.Bold, color = if (sum != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(30.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, fontWeight = FontWeight.SemiBold)
                            Muted(sum ?: if (s.key == "erinnerungen") "in den Einstellungen" else "noch offen", maxLines = 2)
                        }
                        Text(if (sum != null) "Ändern ›" else "›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            OutlinedButton(onClick = onTour, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Tour durch die App") }
        }
        return
    }
    val s = steps[step]
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Header(s.title, "Schritt ${step + 1} von ${steps.size}")
            LinearProgressIndicator(progress = { (step + 1) / steps.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            Text(s.intro, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            s.summary(profile)?.let { Muted("Bereits eingetragen: $it. Du kannst es hier ändern.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            if (s.key == "erinnerungen") SectionCard {
                Muted("In den Einstellungen findest du: Erinnerung ans Befinden, Erinnerung an Medikamente, Erinnerung ans Trinken und Essen, Getränke (Trinkziel), Health Connect und Smartwatch.")
                Button(onClick = onSettings, modifier = Modifier.padding(top = 8.dp)) { Text("Zu den Einstellungen") }
            } else ProfileScreen(profile, known = known, analysis = analysis, step = s.key, onSave = onSave)
        }
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { step = if (step == 0) -1 else step - 1 }, modifier = Modifier.weight(1f)) { Text("Zurück") }
                TextButton(onClick = { step = -1 }) { Text("Übersicht") }
                Button(onClick = { step = if (step + 1 < steps.size) step + 1 else -1 }, modifier = Modifier.weight(1f)) { Text(if (step + 1 < steps.size) "Weiter" else "Fertig") }
            }
        }
    }
}

/** Tour durch die App: was wo eingetragen wird, bis zum Arztbericht. */
object Tour {
    /** action: "meal", "stool", "mood", "med", "practice", "toilet", "stats" oder null. */
    data class Page(val title: String, val text: String, val img: String, val action: String? = null, val actionLabel: String = "")

    val PAGES = listOf(
        Page("Das Tagebuch", "Dein Startbildschirm. Oben die vier Kacheln für Mahlzeit, Stuhlgang, Befinden und Medikament. Darunter Übung und Toilette, der Tagesring (welche Bereiche heute schon eingetragen sind) und alles von heute. Mit ‹ › blätterst du durch die Tage.", "tagebuch.jpg"),
        Page("Mahlzeiten", "Kachel „Mahlzeit“: Art wählen, Lebensmittel suchen, per Barcode scannen oder fotografieren, Menge anpassen. Häufiges merkst du dir mit ♡. Die App erkennt FODMAPs und mögliche Auslöser.", "mahlzeit.jpg", "meal", "Mahlzeit eintragen"),
        Page("Getränke", "Wasser trägst du in der Karte „Getränke“ im Tagebuch ein: einfach das nächste Glas antippen. Kaffee, Tee oder Saft über „Anderes“ oder als Mahlzeit-Art „Getränk“.", "getraenke.jpg"),
        Page("Medikamente zur Mahlzeit", "Hast du im Profil z. B. Pangrol hinterlegt, schlägt die App bei jeder Mahlzeit die passende Anzahl vor. Ein Tipp trägt die Einnahme ein, und die Auswertung zeigt, ob die Menge reicht.", "mahlzeit-medis.jpg"),
        Page("Stuhlgang", "Kachel „Stuhlgang“: Form nach der Bristol-Skala, Dringlichkeit, Bauchschmerz mit Ort am Bauch-Piktogramm, Blähungen und Auffälligkeiten. Die Stoppuhr misst, bis wieder Ruhe im Bauch ist.", "stuhl.jpg", "stool", "Stuhlgang eintragen"),
        Page("Befinden", "Kachel „Befinden“: Stress, Stimmung, Schlaf, Sorge vor Terminen, körperliche Beschwerden und eigene Faktoren. Kopf und Bauch hängen eng zusammen; die Auswertung zeigt, wie.", "koerper.jpg", "mood", "Befinden eintragen"),
        Page("Medikamente", "Kachel „Medikament“: aus dem Medikationsplan wählen, per PZN oder frei eintippen. Mit der Erinnerung an feste Zeiten hakst du die Einnahme direkt in der Benachrichtigung ab.", "medikamente-heute.jpg", "med", "Medikament eintragen"),
        Page("Übung und Toilette", "„Übung“: Bauchatmung, Bilderreise und Entspannung, mit Vorlesen. „Toilette“: eine Karte zum Vorzeigen in 6 Sprachen und Toiletten in der Nähe.", "uebungen.jpg", "practice", "Übungen ansehen"),
        Page("Auswertung", "Ab ein paar Tagen zeigt die Auswertung mögliche Auslöser, FODMAP-Gruppen, Stress, Schlaf, Bewegung, deine Faktoren und Warnzeichen. Je regelmäßiger du einträgst, desto verlässlicher.", "auswertung.jpg", "stats", "Zur Auswertung"),
        Page("Arztbericht", "In der Auswertung unten, Karte „Arztbericht“, erstellst du den Bericht als PDF: Vorgeschichte, Kernaussagen, Grafiken, Tagesprotokoll und deine Fragen fürs Gespräch. Zum Ausdrucken oder Mitschicken.", "arztbericht-karte.jpg", "stats", "Zum Arztbericht"),
        Page("Fertig!", "Die Tour und den Einrichtungs-Assistenten findest du jederzeit unter Einstellungen → Hilfe. Dort steht auch die ausführliche Anleitung mit Bildern.", "einstellungen-ueberblick.jpg"),
    )
}

@Composable
fun TourScreen(start: Int, onAction: (page: Int, action: String) -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var i by rememberSaveable { mutableIntStateOf(start.coerceIn(0, Tour.PAGES.lastIndex)) }
    androidx.activity.compose.BackHandler { if (i > 0) i-- else onDone() }
    val p = Tour.PAGES[i]
    val bmp = remember(p.img) { runCatching { ctx.assets.open("hilfe/${p.img}").use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull() }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Header(p.title, "Tour · ${i + 1} von ${Tour.PAGES.size}")
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Tour.PAGES.indices.forEach { k ->
                    Surface(shape = RoundedCornerShape(3.dp), color = if (k <= i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f).height(5.dp).clickable { i = k }) {}
                }
            }
            Text(p.text, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            if (p.action != null) Button(onClick = { onAction(i, p.action) }, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { Text(p.actionLabel) }
            bmp?.let {
                Image(it, null, contentScale = ContentScale.FillWidth, modifier = Modifier.padding(16.dp).fillMaxWidth().widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(16.dp)).align(Alignment.CenterHorizontally))
            }
        }
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (i > 0) i-- else onDone() }, modifier = Modifier.weight(1f)) { Text(if (i > 0) "Zurück" else "Schließen") }
                if (i < Tour.PAGES.lastIndex) TextButton(onClick = onDone) { Text("Beenden") }
                Button(onClick = { if (i < Tour.PAGES.lastIndex) i++ else onDone() }, modifier = Modifier.weight(1f)) { Text(if (i < Tour.PAGES.lastIndex) "Weiter" else "Fertig") }
            }
        }
    }
}
