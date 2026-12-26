package de.bauchgefuehl.app.ui

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.Entry
import de.bauchgefuehl.app.data.Practice
import de.bauchgefuehl.app.data.Repo
import de.bauchgefuehl.app.data.newId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Geführte Übungen für Bauch und Kopf. Angelehnt an Verfahren, die die S3-Leitlinie Reizdarmsyndrom empfiehlt
 * (darmgerichtete Hypnose, Entspannung, Elemente der Verhaltenstherapie). Ersetzt keine Therapie.
 */
object Practices {
    data class Step(val text: String, val sec: Int)
    data class Ex(val key: String, val title: String, val sub: String, val about: String, val steps: (Int) -> List<Step>, val breathing: Boolean = false, val choices: List<Int> = emptyList())

    private val calm = listOf(
        Step("Setz oder leg dich bequem hin. Wenn du magst, schließe die Augen.", 15),
        Step("Atme ein paar Mal ruhig ein und langsam wieder aus. Mit jedem Ausatmen darf dein Körper etwas schwerer werden.", 30),
        Step("Lege eine Hand flach auf deinen Bauch. Spüre, wie er sich beim Atmen sanft hebt und senkt.", 30),
        Step("Stell dir vor, von deiner Hand geht eine angenehme Wärme aus. Sie breitet sich langsam im Bauch aus, wie ein warmes Kirschkernkissen.", 45),
        Step("Die Wärme macht die Muskeln im Bauch weich und locker. Was angespannt war, darf jetzt loslassen.", 45),
        Step("Stell dir deinen Darm wie einen ruhigen Fluss vor. Das Wasser fließt gleichmäßig und gemächlich. Nicht zu schnell, nicht zu langsam.", 60),
        Step("Wo der Fluss vorher unruhig war, glätten sich die Wellen. Er findet seinen eigenen, ruhigen Rhythmus.", 60),
        Step("Sag dir in Gedanken: Mein Bauch ist ruhig. Mein Bauch ist warm. Ich bin sicher.", 40),
        Step("Bleib noch einen Moment bei diesem Gefühl. Je öfter du übst, desto leichter findet dein Bauch auch im Alltag zu dieser Ruhe.", 45),
        Step("Komm langsam zurück. Atme tief ein, bewege Finger und Zehen, und öffne die Augen, wenn du so weit bist.", 20),
    )

    private val pmr: List<Step> = listOf(Step("Setz dich bequem hin. Du spannst gleich nacheinander einzelne Muskeln kurz an und lässt sie dann los. Spanne nur so fest, dass es nicht wehtut.", 15)) +
        listOf(
            "Balle beide Hände zu Fäusten." to "Hände und Unterarme",
            "Winkle die Arme an und drücke die Ellbogen an den Körper." to "Oberarme",
            "Zieh die Schultern hoch zu den Ohren." to "Schultern",
            "Kneife die Augen zusammen und presse die Lippen aufeinander." to "Gesicht",
            "Spanne den Bauch leicht an, als wolltest du ihn flach machen. Nur so fest, wie es angenehm ist." to "Bauch",
            "Drücke die Fersen in den Boden und spanne die Oberschenkel an." to "Beine",
            "Zieh die Zehen zu dir heran." to "Füße",
        ).flatMap { (tense, part) -> listOf(Step("$tense Halte die Spannung.", 7), Step("Und loslassen. Spüre, wie $part weich und warm werden.", 25)) } +
        listOf(Step("Spüre zum Schluss deinen ganzen Körper. Atme noch dreimal ruhig ein und aus.", 30))

    private val ground = listOf(
        Step("Wenn die Sorge groß wird, holt dich diese Übung ins Hier und Jetzt.", 10),
        Step("Nenne in Gedanken fünf Dinge, die du gerade siehst.", 25),
        Step("Vier Dinge, die du hörst.", 25),
        Step("Drei Dinge, die du spürst. Zum Beispiel die Füße auf dem Boden oder die Kleidung auf der Haut.", 25),
        Step("Zwei Dinge, die du riechst.", 20),
        Step("Eine Sache, die du schmeckst.", 15),
        Step("Atme einmal tief ein und langsam aus. Die Sorge darf da sein. Du hast schon oft erlebt, dass es gut ging.", 15),
    )

    val ALL = listOf(
        Ex("atmung", "Bauchatmung", "4 Sekunden ein, 6 aus", "Langsames Ausatmen beruhigt das Nervensystem und damit auch den Darm. Atme ein, wenn der Kreis wächst, und aus, wenn er kleiner wird. Die Hand auf dem Bauch hilft, tief in den Bauch zu atmen.",
            { m -> listOf(Step("Atme ein, wenn der Kreis wächst, und aus, wenn er kleiner wird.", m * 60)) }, breathing = true, choices = listOf(3, 5, 10)),
        Ex("bauch", "Bauch beruhigen", "Bilderreise, ca. 7 Min.", "Angelehnt an die darmgerichtete Hypnose: mit Wärme und ruhigen Bildern den Bauch beruhigen. Wirkt am besten, wenn du regelmäßig übst, z. B. einmal am Tag.", { calm }),
        Ex("pmr", "Muskeln entspannen", "Kurze Progressive Muskelentspannung, ca. 5 Min.", "Muskeln kurz anspannen und bewusst loslassen. Hilft, Anspannung zu erkennen und abzubauen, auch vor dem Einschlafen.", { pmr }),
        Ex("erden", "Akut: 5-4-3-2-1", "Gegen Sorge unterwegs, ca. 2 Min.", "Lenkt die Aufmerksamkeit von der Sorge auf die Sinne. Hilft, wenn die Angst vor der nächsten Toilette hochkommt.", { ground }),
    )

    fun title(k: String) = ALL.firstOrNull { it.key == k }?.title ?: k
    fun minutes(e: Ex, choice: Int) = if (e.breathing) choice else (e.steps(choice).sumOf { it.sec } + 30) / 60

    fun lastText(entries: List<Entry>): String {
        val l = entries.filterIsInstance<Practice>().maxByOrNull { it.ts } ?: return "Bauchatmung, Bilderreise, Entspannung"
        val days = java.time.temporal.ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(l.ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate(), java.time.LocalDate.now())
        return "Zuletzt: ${title(l.kind)}, " + when (days) { 0L -> "heute"; 1L -> "gestern"; else -> "vor $days Tagen" }
    }
}

/** Liest die Texte auf Deutsch vor (Sprachausgabe des Handys). */
private class Voice(ctx: android.content.Context) {
    private var ready = false
    private val tts = TextToSpeech(ctx) { st -> ready = st == TextToSpeech.SUCCESS }.also { t -> runCatching { t.language = Locale.GERMAN; t.setSpeechRate(0.85f) } }
    fun say(t: String) { if (ready) runCatching { tts.language = Locale.GERMAN; tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "u") } }
    fun stop() = runCatching { tts.stop() }
    fun close() = runCatching { tts.stop(); tts.shutdown() }
}

@Composable
fun PracticeScreen(existing: Practice?, repo: Repo, onDone: () -> Unit) {
    if (existing != null) { PracticeEditor(existing, repo, onDone); return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var voiceOn by remember { mutableStateOf(sp.getBoolean("practice_voice", true)) }
    var ex by remember { mutableStateOf<Practices.Ex?>(null) }
    var choice by remember { mutableIntStateOf(5) }
    var phase by remember { mutableStateOf("choose") } // choose, before, run, after
    var before by remember { mutableStateOf<Int?>(5) }
    var after by remember { mutableStateOf<Int?>(3) }
    var started by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableIntStateOf(0) }

    fun save() = scope.launch {
        val e = ex ?: return@launch
        val mins = if (e.breathing) maxOf(1, (elapsed + 30) / 60) else Practices.minutes(e, choice)
        repo.save(Practice(newId(), started, e.key, mins, before, after))
        onDone()
    }

    when (phase) {
        "choose" -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Header("Übungen", "Für Bauch und Kopf")
            Row(Modifier.padding(horizontal = 16.dp)) { TextButton(onClick = onDone, contentPadding = PaddingValues(0.dp)) { Text("‹ Zurück") } }
            Practices.ALL.forEach { e ->
                SectionCard {
                    Column(Modifier.fillMaxWidth().clickable { ex = e; choice = e.choices.firstOrNull() ?: 0; phase = "before" }) {
                        Text(e.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Muted(e.sub)
                        Text(e.about, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                        Text("Starten ›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Vorlesen", fontWeight = FontWeight.SemiBold)
                        Muted("Das Handy liest die Anleitung vor. Mit Kopfhörern am angenehmsten.")
                    }
                    Switch(voiceOn, { voiceOn = it; sp.edit().putBoolean("practice_voice", it).apply() })
                }
            }
            Muted("Angelehnt an Verfahren, die die S3-Leitlinie Reizdarmsyndrom empfiehlt: darmgerichtete Hypnose, Entspannung und Elemente der Verhaltenstherapie. " +
                "Die Übungen ersetzen keine Therapie. Eine darmgerichtete Hypnose- oder Verhaltenstherapie kannst du ärztlich ansprechen. " +
                "Quellen: Layer P et al., S3-Leitlinie Reizdarmsyndrom (DGVS), Z Gastroenterol 2021;59:1323–1415; Peters SL et al., Aliment Pharmacol Ther 2016;44:447–459.",
                Modifier.padding(16.dp))
        }
        "before" -> RateStep(ex!!, "Vor der Übung", "Wie unruhig oder angespannt ist dein Bauch gerade?", before, { before = it },
            choices = ex!!.choices, choice = choice, onChoice = { choice = it }, go = "Los geht's", onBack = { phase = "choose" }) {
            started = System.currentTimeMillis(); elapsed = 0; phase = "run"
        }
        "run" -> RunStep(ex!!, choice, voiceOn, { elapsed = it }, onStop = { phase = "after" })
        "after" -> RateStep(ex!!, "Geschafft", "Und jetzt: Wie unruhig oder angespannt ist dein Bauch?", after, { after = it }, go = "Speichern", onBack = null) { save() }
    }
}

@Composable
private fun RateStep(ex: Practices.Ex, title: String, q: String, v: Int?, onV: (Int?) -> Unit, choices: List<Int> = emptyList(), choice: Int = 0,
                     onChoice: (Int) -> Unit = {}, go: String, onBack: (() -> Unit)?, onGo: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(ex.title, title)
        SectionCard {
            if (choices.isNotEmpty()) {
                Label("Dauer")
                ChipsSingle(choices.map { "$it Min." }, "$choice Min.") { onChoice(it.removeSuffix(" Min.").toInt()) }
            }
            Text(q, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            if (v != null) LabeledSlider("Unruhe im Bauch", v, 0..10, { onV(it) }, "ganz ruhig", "sehr unruhig")
            TextButton(onClick = { onV(if (v == null) 5 else null) }, contentPadding = PaddingValues(0.dp)) { Text(if (v == null) "Doch bewerten" else "Ohne Bewertung") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (onBack != null) OutlinedButton(onClick = onBack) { Text("Zurück") }
                Button(onClick = onGo) { Text(go) }
            }
        }
    }
}

@Composable
private fun RunStep(ex: Practices.Ex, choice: Int, voiceOn: Boolean, onElapsed: (Int) -> Unit, onStop: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val voice = remember { Voice(ctx) }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; voice.close() } }
    val steps = remember(ex, choice) { ex.steps(choice) }
    val total = steps.sumOf { it.sec }
    var idx by remember { mutableIntStateOf(0) }
    var sec by remember { mutableIntStateOf(0) } // Sekunden im aktuellen Schritt
    var done by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val scale = remember { Animatable(0.45f) }
    var inhale by remember { mutableStateOf(true) }

    LaunchedEffect(idx) { if (voiceOn) { delay(400); voice.say(steps[idx].text) } }
    LaunchedEffect(paused) {
        if (paused) { voice.stop(); return@LaunchedEffect }
        while (true) {
            delay(1000)
            sec++; done++; onElapsed(done)
            if (sec >= steps[idx].sec) { if (idx + 1 < steps.size) { idx++; sec = 0 } else { onStop(); return@LaunchedEffect } }
        }
    }
    if (ex.breathing) LaunchedEffect(paused) {
        while (!paused) {
            inhale = true; scale.animateTo(1f, tween(4000, easing = LinearEasing))
            if (paused) break
            inhale = false; scale.animateTo(0.45f, tween(6000, easing = LinearEasing))
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ex.title, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        val left = total - done
        Muted("noch %d:%02d".format(left / 60, left % 60))
        LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (ex.breathing) {
                val c = MaterialTheme.colorScheme.primary
                Canvas(Modifier.fillMaxWidth(0.8f).aspectRatio(1f)) {
                    drawCircle(c.copy(alpha = 0.12f), size.minDimension / 2)
                    drawCircle(c.copy(alpha = 0.55f), size.minDimension / 2 * scale.value)
                }
                Text(if (paused) "Pause" else if (inhale) "Einatmen" else "Ausatmen", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(steps[idx].text, fontSize = 22.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
            OutlinedButton(onClick = { paused = !paused }) { Text(if (paused) "Weiter" else "Pause") }
            Button(onClick = onStop) { Text("Beenden") }
        }
    }
}

@Composable
private fun PracticeEditor(p: Practice, repo: Repo, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val time = remember { TimeState(p.ts) }
    var mins by remember { mutableStateOf(p.minutes.toString()) }
    var before by remember { mutableStateOf(p.before) }
    var after by remember { mutableStateOf(p.after) }
    var note by remember { mutableStateOf(p.note) }
    EditorScaffold("Übung", onDone, { scope.launch { repo.delete(p.id); onDone() } }, onSave = {
        scope.launch { repo.save(p.copy(ts = time.resolve(), minutes = mins.toIntOrNull() ?: p.minutes, before = before, after = after, note = note.trim())); onDone() }
    }) {
        TimeButton(time)
        Text(Practices.title(p.kind), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        NumField("Minuten", mins, { mins = it }, Modifier.fillMaxWidth().padding(top = 8.dp), decimal = false)
        Label("Unruhe im Bauch vorher")
        before?.let { b -> LabeledSlider("Vorher", b, 0..10, { before = it }) } ?: TextButton(onClick = { before = 5 }) { Text("Bewerten") }
        Label("Unruhe im Bauch nachher")
        after?.let { a -> LabeledSlider("Nachher", a, 0..10, { after = it }) } ?: TextButton(onClick = { after = 3 }) { Text("Bewerten") }
        OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}
