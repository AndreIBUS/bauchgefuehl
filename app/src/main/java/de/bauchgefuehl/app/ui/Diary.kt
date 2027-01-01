package de.bauchgefuehl.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Cycle
import de.bauchgefuehl.app.logic.hm
import de.bauchgefuehl.app.logic.localDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

sealed interface Edit {
    data class M(val e: Meal?, val preset: String? = null, val ts: Long? = null, val template: Meal? = null) : Edit
    data class S(val e: Stool?) : Edit
    data class O(val e: Mood?) : Edit
    data class D(val e: Med?) : Edit
    data class P(val e: Menses?) : Edit
    /** Geführte Übung starten (null) oder Eintrag bearbeiten. */
    data class X(val e: Practice?) : Edit
    /** Toiletten-Hilfe unterwegs (Karte zum Vorzeigen, Toiletten in der Nähe). */
    data object T : Edit
    /** Einrichtungs-Assistent (Profil Schritt für Schritt). */
    data object W : Edit
    /** Tour durch die App, ab Seite [page]. */
    data class U(val page: Int = 0) : Edit
    /** Eigenes Gericht anlegen (null) oder bearbeiten. */
    data class G(val d: Dish?) : Edit
    /** Geführtes Wiedereinführen der FODMAPs. */
    data object R : Edit
    /** Feedback & Wünsche (Chat mit dem Entwickler). */
    data object F : Edit
    /** Wasserlassen (optional). */
    data class Y(val e: Urine?) : Edit
}

private val DE = Locale.GERMANY
fun LocalDate.long(): String = format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", DE))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryScreen(entries: List<Entry>, days: List<HealthDay>, update: de.bauchgefuehl.app.Updater.Release? = null, onSkipUpdate: () -> Unit = {}, profile: Profile = Profile(),
                onCalm: (Stool, Int) -> Unit = { _, _ -> }, waterGoal: Int = 2000, glassMl: Int = 250, kcalGoal: Int = 0,
                onWater: (LocalDate, Double) -> Unit = { _, _ -> }, repairCount: Int = 0, repairBusy: Boolean = false,
                onRepair: () -> Unit = {}, onHideRepair: () -> Unit = {}, cycleWorse: Boolean = false,
                onPeriodStart: () -> Unit = {}, onPeriodEnd: (Menses) -> Unit = {}, onCheck: (Check) -> Unit = {},
                onReintro: (Reintro.Challenge, Meal?) -> Unit = { _, _ -> }, feedbackUnread: Int = 0,
                medOn: Boolean = false, medTimes: List<Pair<Int, Int>> = MedRoutine.DEFAULT_TIMES, medSlots: Map<String, Set<Int>> = emptyMap(),
                onSaveAll: (List<Entry>) -> Unit = {}, onEdit: (Edit) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    CalmTimer.load(ctx)
    val calm = CalmTimer.state.value
    var day by remember { mutableStateOf(LocalDate.now()) }
    androidx.activity.compose.BackHandler(enabled = day != LocalDate.now()) { day = LocalDate.now() }
    val today = LocalDate.now()
    val list = entries.filter { it.ts.localDate() == day }.sortedBy { it.ts }
    val hd = days.firstOrNull { it.date == day.toString() }
    val bodyStress = remember(days, entries) { de.bauchgefuehl.app.logic.BodyStress.of(days, entries.filterIsInstance<Mood>()) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val upScope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item { val now = java.time.LocalTime.now(); Header(Greeting.hello(now.hour), Greeting.prompt(now.hour, entries.filter { it.ts.localDate() == today }), kicker = today.long()) }
        if (update != null) item { SectionCard { UpdateBox(update, onSkipUpdate) } }
        // Laufende Stoppuhr „Ruhe im Bauch“ immer oben zeigen (war beim Design-Umbau verloren gegangen)
        // Laufende Test-Pause einer Nahrungsergänzung
        profile.supps.filter { Supplements.paused(it) }.forEach { s -> item {
            SectionCard("Pause: ${s.name}") {
                Text("Tag ${Supplements.pauseDay(s)} von ${Supplements.PAUSE_DAYS}", fontWeight = FontWeight.Bold)
                Muted("Bitte in dieser Zeit nicht einnehmen und Stuhlgang wie gewohnt eintragen. Das Ergebnis steht danach in der Auswertung unter „Nahrungsergänzung“.")
            }
        } }
        if (calm != null) item { CalmCard(calm, entries.filterIsInstance<Stool>().firstOrNull { it.id == calm.stoolId }, onCalm, onEdit) }
        if (feedbackUnread > 0) item {
            SectionCard {
                Text(if (feedbackUnread == 1) "💬 Neue Antwort auf dein Feedback" else "💬 $feedbackUnread neue Antworten auf dein Feedback", fontWeight = FontWeight.Bold)
                Button(onClick = { onEdit(Edit.F) }, modifier = Modifier.padding(top = 8.dp)) { Text("Lesen") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val five = de.bauchgefuehl.app.data.Flags.urine.value
                (listOf(Triple("meal", "Mahlzeit", Edit.M(null)), Triple("stool", "Stuhlgang", Edit.S(null))) +
                    (if (five) listOf(Triple("urine", "Urin", Edit.Y(null))) else emptyList()) +
                    listOf(Triple("mood", "Befinden", Edit.O(null)), Triple("med", "Einnahme", Edit.D(null))))
                    .forEach { (k, label, e) ->
                        QuickTile(k, label, Modifier.weight(1f), compact = five) { onEdit(e) }
                    }
            }
        }
        if (day == today && profile.sex.isEmpty() && profile.born == null && profile.sub.isEmpty() && !ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getBoolean("welcome_hide", false)) item(key = "welcome") {
            var hide by remember { mutableStateOf(false) }
            if (!hide) SectionCard {
                Text("Willkommen bei Bauchgefühl!", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Muted("Richte in ein paar Minuten dein Profil ein, dann werden Auswertung und Arztbericht viel genauer. Die Tour zeigt dir, was wo eingetragen wird.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Button(onClick = { onEdit(Edit.W) }) { Text("Einrichten") }
                    OutlinedButton(onClick = { onEdit(Edit.U(0)) }) { Text("Tour") }
                }
                TextButton(onClick = { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).edit().putBoolean("welcome_hide", true).apply(); hide = true },
                    contentPadding = PaddingValues(0.dp)) { Text("Später – findest du unter Einstellungen → Hilfe") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HelperTile("Übung", "für Bauch und Kopf", Modifier.weight(1f)) { onEdit(Edit.X(null)) }
                HelperTile("Toilette", "Hilfe unterwegs", Modifier.weight(1f)) { onEdit(Edit.T) }
            }
        }
        if (day == today && ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getBoolean("streak_on", true)) item { StreakCard(entries, medOn) }
        if (day == today) listOf("sev", "phq").firstOrNull { Checks.due(profile.checks, it) }?.let { k -> item(key = "check") { CheckDue(k, profile, onCheck) } }
        if (profile.cycleOn && (profile.sex == "w" || entries.any { it is Menses })) item { CycleCard(entries, cycleWorse, onPeriodStart, onPeriodEnd, onEdit) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (day == today) "Heute" else day.long(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorheriger Tag") }
                IconButton(onClick = { day = day.plusDays(1) }, enabled = day < today) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Tag") }
            }
        }
        if (hd == null) bodyStress[day]?.let { bs -> item {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Pill("Anspannung laut Uhr: ${bs.label}", hot = bs.level == 2) }
        } }
        if (hd != null) item {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                hd.steps?.let { Pill("%,d Schritte".format(DE, it)) }
                hd.sleepMin?.let { Pill("Schlaf ${it / 60}:${"%02d".format(it % 60)} h" + (if (hd.sleepStart != null && hd.sleepEnd != null) " · ${hd.sleepStart}–${hd.sleepEnd}" else "")) }
                hd.wakes?.let { Pill(if (it == 0) "durchgeschlafen" else "$it× wach") }
                bodyStress[day]?.let { Pill("Anspannung laut Uhr: ${it.label}", hot = it.level == 2) }
                hd.bpSys?.let { Pill("Blutdruck $it/${hd.bpDia ?: "–"}", hot = it >= 160 || it < 90) }
                hd.glucose?.let { Pill("Zucker Ø ${it.roundToInt()}" + (hd.glucoseMax?.takeIf { m -> m > it + 5 }?.let { m -> ", max ${m.roundToInt()}" } ?: ""), hot = (hd.glucoseMax ?: it) >= 200) }
                hd.mindMin?.let { Pill("Achtsamkeit $it Min.") }
                hd.restHr?.let { Pill("Ruhepuls $it") }
                hd.hrv?.let { Pill("HRV ${it.roundToInt()} ms") }
                hd.hrAvg?.let { Pill("Puls Ø $it") }
                hd.spo2?.let { Pill("SpO₂ ${it.roundToInt()} %", hot = (hd.spo2Min ?: 100.0) < 90) }
                hd.exerciseMin?.takeIf { it > 0 }?.let { Pill("Training $it Min.") }
                hd.tempMax?.let { Pill("%.1f °C".format(DE, it), hot = it >= 38) }
                hd.weight?.let { Pill("%.1f kg".format(DE, it)) }
            }
        }
        val meals = list.filterIsInstance<Meal>()
        item { DaySummary(meals.filter { !it.id.startsWith("water-") }, entries, hd, profile, day == today,
            de.bauchgefuehl.app.logic.Energy.baseGoal(profile, de.bauchgefuehl.app.logic.Energy.latestWeight(days), kcalGoal)) }
        val presetTs = if (day == today) null else day.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val goal = de.bauchgefuehl.app.logic.Energy.baseGoal(profile, de.bauchgefuehl.app.logic.Energy.latestWeight(days), kcalGoal)
        item { MealsCard(meals, goal) { onEdit(Edit.M(null, it, presetTs)) } }
        item { WaterCard(meals, Water.ml(entries, day), waterGoal, glassMl, { onWater(day, it) }) { onEdit(Edit.M(null, "Getränk", presetTs)) } }
        // Enzym-Einnahmen zur Mahlzeit stehen schon bei der Mahlzeit
        val timeline = list.filter { it !is Med || it.mealId == null || meals.none { m -> m.id == it.mealId } }
        item { Text("Verlauf", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)) }
        if (timeline.isEmpty()) item {
            Muted("Noch nichts eingetragen. Fang mit der nächsten Mahlzeit an.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        items(timeline, key = { it.id }) { e -> EntryRowView(e, entries, profile) { onEdit(it) } }
    }
    UpArrow(listState.firstVisibleItemIndex > 1, Modifier.align(Alignment.TopEnd).statusBarsPadding()) { upScope.launch { listState.animateScrollToItem(0) }.let { } }
    }
}

@Composable
fun Pill(t: String, hot: Boolean = false) {
    Surface(shape = RoundedCornerShape(99.dp), color = if (hot) MaterialTheme.colorScheme.primaryContainer else LocalExtra.current.soft, modifier = Modifier.padding(top = 4.dp)) {
        Text(t, fontSize = 13.sp, color = if (hot) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryRowView(e: Entry, all: List<Entry>, profile: Profile, onEdit: (Edit) -> Unit) {
    val edit = when (e) { is Meal -> Edit.M(e); is Stool -> Edit.S(e); is Mood -> Edit.O(e); is Med -> Edit.D(e); is Menses -> Edit.P(e); is Practice -> Edit.X(e); is Urine -> Edit.Y(e) }
    Row(Modifier.fillMaxWidth().clickable { onEdit(edit) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(if (e is Menses) "" else e.ts.hm(), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 56.dp).padding(end = 6.dp))
        if (e is Stool && !e.empty) BristolIcon(e.bMax.takeIf { e.mixed } ?: e.bristol, Modifier.size(34.dp, 22.dp).padding(end = 6.dp))
        Column(Modifier.weight(1f)) {
            when (e) {
                is Meal -> {
                    Text(e.meal + if (e.kcal > 0) " · ${e.kcal.roundToInt()} kcal" else "", fontWeight = FontWeight.Bold)
                    Text(e.items.joinToString(", ") { i -> Portions.describe(i.name, i.g)?.let { "${i.name} ($it)" } ?: i.name }.ifEmpty { e.note }, fontSize = 14.sp)
                    val fat = e.fat
                    val mealMedsTaken = all.filterIsInstance<Med>().filter { it.mealId == e.id }
                    val mac = e.macros
                    val line = listOfNotNull(mac.carb?.let { "KH ${it.roundToInt()} g" + (mac.sugar?.takeIf { s -> s >= 1 }?.let { s -> " (Zucker ${s.roundToInt()})" } ?: "") },
                        mac.protein?.let { "E ${it.roundToInt()} g" }, fat?.let { "F ${it.roundToInt()} g" + if (e.fatUnknown.isNotEmpty()) "*" else "" })
                    if (line.isNotEmpty()) Muted(line.joinToString(" · "))
                    val fm = remember(e.items) { Fodmap.meal(e.items).filter { it.level > Fodmap.Level.GREEN } }
                    if (fm.isNotEmpty() && Flags.fodmap.value) Row(verticalAlignment = Alignment.CenterVertically) {
                        FodmapDot(fm.maxOf { it.level }, 9.dp)
                        Muted(" FODMAP: " + fm.joinToString(", ") { "${it.group.label} ${it.level.label}" })
                    }
                    profile.mealMeds.forEach { mm ->
                        val rec = mm.piecesFor(MealMeds.amount(mm.basis, e))
                        val tk = mealMedsTaken.firstOrNull { mm.matches(it) }?.let { mm.taken(it) }
                        if ((rec ?: 0) > 0 || tk != null) Muted("${mm.name}: " + when {
                            rec == null -> "${mm.pieces(tk!!)} genommen"
                            tk == null -> "$rec empfohlen · nicht eingetragen"
                            tk == rec -> "$tk genommen ✓"
                            else -> "$tk genommen ($rec empfohlen)" })
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { e.tags.forEach { Pill(K.TAGS[it] ?: it, hot = true) } }
                }
                is Stool -> {
                    Text(if (e.empty) "Toilettengang ohne Erfolg" else "Stuhlgang · Bristol ${e.bLabel}", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill((if (e.empty) "Drang " else "Dringlichkeit ") + e.urgency); Pill("Schmerz ${e.pain}"); Pill("Blähungen ${e.bloating}")
                        e.flags.filter { it != "ohne" }.forEach { Pill(K.SFLAGS[it] ?: it, hot = true) }
                        e.odor?.takeIf { it >= 2 }?.let { Pill("Geruch " + K.ODOR[it], hot = it == 3) }
                        e.color?.takeIf { it != "braun" }?.let { Pill(K.COLOR[it] ?: it, hot = it in setOf("schwarz", "rot", "hell")) }
                        e.amount?.takeIf { it != 2 }?.let { Pill("Menge " + K.AMOUNT[it]) }
                    }
                }
                is Mood -> {
                    Text("Befinden · Stress ${e.stress}", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill("Stimmung ${e.mood}"); e.sleepQ?.let { Pill("Schlaf $it/10") }; e.wakes?.let { Pill(if (it == 0) "durchgeschlafen" else if (it >= 5) "5×+ wach" else "$it× wach") }; e.sleepScore?.let { Pill("Ring/Uhr $it") }; e.bpSys?.let { Pill("Blutdruck $it/${e.bpDia}", hot = it >= 160 || it < 90) }; e.glucose?.let { Pill("Zucker $it", hot = it >= 200) }; if (e.bed != null && e.up != null) Pill("${e.bed}–${e.up}"); e.sleepH?.let { Pill("%.1f Std.".format(DE, it).replace(",0 ", " ")) }
                        e.anx?.let { Pill("Toilettensorge $it/10", hot = it >= 5) }
                        e.temp?.let { Pill("%.1f °C".format(DE, it), hot = it >= 38) }
                        e.flags.forEach { Pill(K.OUTINGS[it] ?: K.OFLAGS[it] ?: de.bauchgefuehl.app.data.DayKind.SHIFTS[it] ?: K.BODY[it] ?: it.removePrefix("x:"), hot = it in K.BODY) }
                    }
                }
                is Menses -> {
                    Text("Periode", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill(e.last?.let { "bis ${Cycle.fmt(it)}" } ?: "läuft")
                        e.flow?.let { Pill(FLOW[it - 1]) }; e.cramps?.let { Pill("Regelschmerz $it/10", hot = it >= 7) }
                        if (e.src == "hc") Pill("Health Connect")
                    }
                }
                is Practice -> {
                    Text("Übung · ${Practices.title(e.kind)}", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill("${e.minutes} Min.")
                        if (e.before != null && e.after != null) Pill("Bauch ${e.before} → ${e.after}", hot = e.after < e.before)
                    }
                }
                is Urine -> {
                    Text("Wasserlassen", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        e.color?.let { c -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(de.bauchgefuehl.app.data.UrineScale.COLORS[c - 1])))
                            Pill("Farbe $c", hot = c >= 6) } }
                        e.urgency?.let { Pill("Drang $it/10", hot = it >= 7) }
                        if (e.night) Pill("nachts"); e.amount?.let { Pill(it) }
                        if (e.burn) Pill("Brennen", hot = true)
                        e.flags.forEach { f -> de.bauchgefuehl.app.data.UrineScale.FLAGS[f]?.let { Pill(it, hot = f == "blut") } }
                    }
                }
                is Med -> {
                    Text((if (Supplements.isSupp(profile, e.name)) "Ergänzung · " else "Medikament · ") + e.name, fontWeight = FontWeight.Bold)
                    Text(listOf(e.dose, e.kind, e.pzn.takeIf { it.isNotBlank() }?.let { "PZN $it" } ?: "").filter { it.isNotBlank() }.joinToString(" · "), fontSize = 14.sp)
                }
            }
            val note = when (e) { is Stool -> e.note; is Mood -> e.note; is Med -> e.note; is Menses -> e.note; is Practice -> e.note; is Urine -> e.note; else -> "" }
            if (note.isNotBlank()) Muted(note)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = LocalExtra.current.line)
}

/** FODMAP-Zusammenfassung des Tages: je Mahlzeit bewertet (zwischen den Mahlzeiten addiert sich nichts). */
@Composable
private fun FodmapDay(meals: List<Meal>) {
    val res = remember(meals) { meals.sortedBy { it.ts }.map { m -> m to Fodmap.meal(m.items) } }
    val rated = res.filter { it.second.isNotEmpty() || it.first.items.isNotEmpty() }
    if (rated.isEmpty()) return
    val top = rated.mapNotNull { r -> r.second.maxOfOrNull { it.level } }.maxOrNull() ?: Fodmap.Level.GREEN
    fun word(l: Fodmap.Level) = when (l) { Fodmap.Level.GREEN -> "wenig"; Fodmap.Level.UNKNOWN -> "enthält"; Fodmap.Level.YELLOW -> "mittel"; Fodmap.Level.RED -> "viel" }
    val counts = rated.groupingBy { r -> r.second.maxOfOrNull { it.level } ?: Fodmap.Level.GREEN }.eachCount()
    val countText = listOf(Fodmap.Level.RED, Fodmap.Level.YELLOW, Fodmap.Level.UNKNOWN, Fodmap.Level.GREEN).mapNotNull { l ->
        counts[l]?.let { n -> "$n× ${if (l == Fodmap.Level.GREEN) "arm" else word(l)}" } }.joinToString(" · ")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        FodmapDot(top)
        Text(" FODMAP je Mahlzeit: " + if (top == Fodmap.Level.GREEN) "alle arm" else countText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
    // je Gruppe die schwerste Mahlzeit
    val worst = rated.flatMap { (m, gs) -> gs.filter { it.level >= Fodmap.Level.YELLOW }.map { Triple(it.group, it.level, m.meal) } }
        .groupBy { it.first }.map { (g, l) -> val mx = l.maxOf { it.second }; Triple(g, mx, l.filter { it.second == mx }.map { it.third }.distinct()) }
        .sortedByDescending { it.second }
    if (worst.isNotEmpty()) Muted(worst.joinToString(" · ") { (g, l, ms) -> "${g.label} ${word(l)} (${ms.joinToString(", ")})" }, Modifier.padding(top = 2.dp))
}

@Composable
private fun DaySummary(meals: List<Meal>, all: List<Entry>, hd: HealthDay?, profile: Profile, isToday: Boolean, goal: Int?) {
    val kcalIn = meals.sumOf { it.kcal }
    val fat = meals.sumOf { it.fat ?: 0.0 }
    val active = hd?.kcalActive ?: 0.0
    val budget = goal?.let { it + active }
    SectionCard(if (isToday) null else "Tagesbilanz") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SideStat("Gegessen", kcalIn.roundToInt().toString(), Modifier.weight(1f))
            Box(Modifier.weight(2f).aspectRatio(1.2f), contentAlignment = Alignment.Center) {
                KcalArc(if (budget != null && budget > 0) (kcalIn / budget).toFloat() else 0f)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 20.dp)) {
                    if (budget != null) {
                        val left = (budget - kcalIn).roundToInt()
                        Muted(if (left >= 0) (if (isToday) "Übrig heute" else "Übrig") else "Zu viel")
                        Text("%,d".format(DE, kotlin.math.abs(left)), fontSize = 32.sp, fontWeight = FontWeight.Bold,
                            color = if (left >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                        Muted("Ziel %,d kcal".format(DE, goal), Modifier.padding(top = 2.dp))
                    } else {
                        Text("%,d".format(DE, kcalIn.roundToInt()), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Muted("kcal gegessen")
                    }
                }
            }
            SideStat("Bewegung", if (hd?.kcalActive != null) "+${active.roundToInt()}" else "–", Modifier.weight(1f))
        }
        val mac = Macros.of(meals.flatMap { it.items }).copy(fat = fat)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MacroBar("Kohlenhydrate", mac.carb ?: 0.0, goal?.let { (it * 0.5 / 4).roundToInt() }, Color(0xFF8E9BE0), Modifier.weight(1f),
                mac.sugar?.takeIf { it >= 1 }?.let { "Zucker ${it.roundToInt()} g" })
            MacroBar("Eiweiß", mac.protein ?: 0.0, goal?.let { (it * 0.2 / 4).roundToInt() }, Color(0xFFE48FA6), Modifier.weight(1f))
            MacroBar("Fett", fat, goal?.let { de.bauchgefuehl.app.logic.Energy.fatGoal(it) }, Apricot, Modifier.weight(1f))
        }
        val it = de.bauchgefuehl.app.logic.Intake.day(meals)
        IntakeLines(it, hd?.weight)
        if (Flags.fodmap.value) FodmapDay(meals)
        if (meals.isNotEmpty()) profile.mealMeds.forEach { mm ->
            val ids = meals.map { it.id }.toSet()
            val taken = all.filterIsInstance<Med>().filter { it.mealId in ids && mm.matches(it) }.sumOf { mm.taken(it) ?: 0 }
            if (mm.recommends) {
                val rec = meals.sumOf { m -> mm.piecesFor(MealMeds.amount(mm.basis, m)) ?: 0 }
                if (rec > 0 || taken > 0) Muted("${mm.name}: ${mm.pieces(rec)} empfohlen · $taken eingetragen", Modifier.padding(top = 2.dp))
            } else if (taken > 0) Muted("${mm.name}: ${mm.pieces(taken)} eingetragen", Modifier.padding(top = 2.dp))
        }
        if (!isToday) hd?.kcalTotal?.let { Muted("Gesamtverbrauch laut Health Connect: %,d kcal".format(DE, it.roundToInt()), Modifier.padding(top = 2.dp)) }
        if (goal == null) Muted("Für ein Kalorienziel Geschlecht, Geburtsjahr und Größe im Profil eintragen (Gewicht kommt aus Health Connect) – oder ein Ziel in den Einstellungen festlegen.", Modifier.padding(top = 6.dp))
        if (hd?.kcalActive == null) Explain("Bewegung: Kalorien freigeben", "Bewegung kommt aus Health Connect – in den Einstellungen unter „Freigaben“ Kalorien erlauben.", Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun MacroBar(label: String, v: Double, goal: Int?, color: Color, m: Modifier, sub: String? = null) {
    Column(m) {
        FitText(label, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
        LinearProgressIndicator(progress = { goal?.let { (v / it).toFloat().coerceIn(0f, 1f) }?.takeIf { it >= 0.01f } ?: 0f }, gapSize = 0.dp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(6.dp), color = color, trackColor = LocalExtra.current.soft, drawStopIndicator = {})
        Text("${v.roundToInt()}" + (goal?.let { " / $it g" } ?: " g"), fontSize = 13.sp)
        sub?.let { Muted(it) }
    }
}

@Composable
private fun SideStat(label: String, value: String, m: Modifier) {
    Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
        FitText(label, androidx.compose.ui.text.TextStyle(fontSize = 14.sp), color = LocalExtra.current.muted); FitText(value, androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun KcalArc(progress: Float) {
    val track = LocalExtra.current.soft
    val over = MaterialTheme.colorScheme.error
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val stroke = 12.dp.toPx()
        val d = minOf(size.width, size.height * 1.2f) - stroke
        val tl = androidx.compose.ui.geometry.Offset((size.width - d) / 2, stroke / 2 + 2.dp.toPx())
        val sz = androidx.compose.ui.geometry.Size(d, d)
        val st = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(track, 150f, 240f, false, tl, sz, style = st)
        if (progress >= 0.01f) { if (progress > 1f) drawArc(over, 150f, 240f, false, tl, sz, style = st)
            else drawArc(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFFB067), Color(0xFFFF7A59)), tl, androidx.compose.ui.geometry.Offset(tl.x + d, tl.y)),
                150f, 240f * progress, false, tl, sz, style = st) }
    }
}

@Composable
private fun SumCell(v: String, l: String, m: Modifier) {
    Column(m) { Text(v, fontSize = 24.sp, fontWeight = FontWeight.Bold); Muted(l) }
}

@Composable
private fun CalmCard(r: CalmTimer.Running, stool: Stool?, onCalm: (Stool, Int) -> Unit, onEdit: (Edit) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(r) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val sec = ((now - r.start) / 1000).coerceAtLeast(0)
    SectionCard {
        Text("Bis wieder Ruhe im Bauch", fontWeight = FontWeight.Bold)
        Text(if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60), fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(onClick = {
                val m = CalmTimer.minutes(r)
                if (stool != null) { onCalm(stool, m); CalmTimer.clear(ctx) }
                else { if (r.stoolId != null) CalmTimer.start(ctx, r.start); onEdit(Edit.S(null)) }
            }) { Text(if (stool != null) "Jetzt ist Ruhe" else "Eintrag fertigstellen") }
            OutlinedButton(onClick = { CalmTimer.clear(ctx) }) { Text("Verwerfen") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaterCard(meals: List<Meal>, water: Double, goal: Int, glass: Int, onWater: (Double) -> Unit, onOther: () -> Unit) {
    val total = meals.filter { it.meal == "Getränk" }.sumOf { m -> m.items.sumOf { it.g } }
    val other = total - water
    val n = (goal + glass - 1) / glass
    val full = (total / glass).toInt()
    val l = { ml: Double -> "%.2f".format(DE, ml / 1000).trimEnd('0').trimEnd(',').let { if (it.contains(',')) it else "$it,0" } }
    SectionCard("Getränke") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${l(total)} l", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("  von ${l(goal.toDouble())} l", fontSize = 15.sp, modifier = Modifier.padding(bottom = 3.dp))
            Spacer(Modifier.weight(1f))
            if (total >= goal) Text("Ziel erreicht", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaterBlue)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
            repeat(maxOf(n, full + 1)) { i ->
                val fill = ((total - i * glass) / glass).coerceIn(0.0, 1.0).toFloat()
                // Wie bei Lifesum: nächstes leeres Glas füllt, letztes volles leert (nur Wasser)
                val action: (() -> Unit)? = when {
                    i == full && fill < 1f -> { { onWater(glass.toDouble()) } }
                    i == full - 1 && water >= glass -> { { onWater(-glass.toDouble()) } }
                    else -> null
                }
                WaterGlass(fill, i == full, action)
            }
        }
        val parts = listOfNotNull("Wasser ${l(water)} l", other.takeIf { it > 0 }?.let { "andere ${l(it)} l" }, "Glas $glass ml")
        Muted(parts.joinToString(" · "), Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            FilledTonalButton(onClick = { onWater(glass.toDouble()) }) { Text("+ Glas Wasser") }
            if (water > 0) OutlinedButton(onClick = { onWater(-minOf(glass.toDouble(), water)) }) { Text("−") }
            TextButton(onClick = onOther) { Text("Anderes") }
        }
    }
}

private val WaterBlue = Color(0xFF3B8FD9)

@Composable
private fun WaterGlass(fill: Float, next: Boolean, onClick: (() -> Unit)?) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.3f
    androidx.compose.foundation.Canvas(
        Modifier.size(width = 34.dp, height = 48.dp).let { if (onClick != null) it.clickable(onClick = onClick) else it }
    ) {
        val w = size.width; val h = size.height
        val rimH = h * 0.16f                 // Höhe der Öffnungs-Ellipse (Blick leicht von oben)
        val top = rimH / 2; val bottom = h - h * 0.07f
        val inset = w * 0.14f
        fun xl(y: Float) = inset * ((y - top) / (bottom - top))
        fun xr(y: Float) = w - xl(y)
        val botW = w - 2 * inset; val botH = rimH * 0.7f
        // weicher Schatten unter dem Glas
        drawOval(Color.Black.copy(alpha = if (dark) 0.35f else 0.12f), Offset(inset - w * 0.06f, bottom - botH * 0.1f), Size(botW + w * 0.12f, botH * 0.9f))
        // Glaskörper: zarter Verlauf, rundum zu den Rändern etwas dunkler
        val body = Path().apply {
            moveTo(0f, top); lineTo(inset, bottom)
            arcTo(Rect(inset, bottom - botH / 2, w - inset, bottom + botH / 2), 180f, -180f, false)
            lineTo(w, top); close() }
        drawPath(body, Brush.horizontalGradient(listOf(Color(0x33A9C7E8), Color(0x14FFFFFF), Color(0x10FFFFFF), Color(0x33A9C7E8))))
        if (fill > 0f) {
            val wy = bottom - (bottom - top) * fill * 0.86f
            val ww = xr(wy) - xl(wy); val wh = rimH * (ww / w)
            val water = Path().apply {
                moveTo(xl(wy), wy); lineTo(inset, bottom)
                arcTo(Rect(inset, bottom - botH / 2, w - inset, bottom + botH / 2), 180f, -180f, false)
                lineTo(xr(wy), wy); close() }
            drawPath(water, Brush.horizontalGradient(listOf(Color(0xFF1F6FC2), Color(0xFF4FA6EE), Color(0xFF6BB8F5), Color(0xFF2A7BCF)), startX = 0f, endX = w))
            // Wasseroberfläche als helle Ellipse
            drawOval(Brush.verticalGradient(listOf(Color(0xFFB9E0FF), Color(0xFF7CC0F7)), startY = wy - wh / 2, endY = wy + wh / 2), Offset(xl(wy), wy - wh / 2), Size(ww, wh))
        }
        val edge = if (next) WaterBlue else Color(0xFF9DB3CC)
        val sw = 1.6.dp.toPx()
        drawLine(edge, Offset(0f, top), Offset(inset, bottom), sw); drawLine(edge, Offset(w, top), Offset(w - inset, bottom), sw)
        drawArc(edge, 0f, 180f, false, Offset(inset, bottom - botH / 2), Size(botW, botH), style = Stroke(sw))
        // Glasrand (Öffnung)
        drawOval(edge, Offset(0f, 0f), Size(w, rimH), style = Stroke(sw))
        // Lichtreflex links
        drawLine(Color.White.copy(alpha = 0.75f), Offset(w * 0.2f, top + rimH * 0.8f), Offset(w * 0.27f, bottom - botH * 1.2f), w * 0.07f, cap = StrokeCap.Round)
        if (next && fill == 0f) {
            val c = Offset(w / 2, h * 0.58f); val r = w * 0.16f
            drawLine(WaterBlue, c.copy(x = c.x - r), c.copy(x = c.x + r), 2.2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(WaterBlue, c.copy(y = c.y - r), c.copy(y = c.y + r), 2.2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

private val MEAL_SPLIT = linkedMapOf("Frühstück" to (0.20 to 0.30), "Mittagessen" to (0.30 to 0.40), "Abendessen" to (0.30 to 0.40), "Snack" to (0.05 to 0.10))

/** Mahlzeiten des Tages wie bei Lifesum: je Art kcal, Empfehlung und Plus. */
@Composable
private fun MealsCard(meals: List<Meal>, goal: Int?, onAdd: (String) -> Unit) {
    SectionCard("Mahlzeiten") {
        MEAL_SPLIT.forEach { (k, r) ->
            val ms = meals.filter { it.meal == k }
            val mac = Macros.of(ms.flatMap { it.items })
            Row(Modifier.fillMaxWidth().clickable { onAdd(k) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MealIcon(k)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(k + if (ms.isNotEmpty()) " · ${mac.kcal.roundToInt()} kcal" else "", fontWeight = FontWeight.SemiBold)
                    Muted(if (ms.isNotEmpty()) ms.flatMap { it.items }.joinToString(", ") { it.name }.take(60)
                          else goal?.let { "Empfohlen ${(it * r.first / 10).roundToInt() * 10}–${(it * r.second / 10).roundToInt() * 10} kcal" } ?: "Noch nichts eingetragen", maxLines = 1)
                }
                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = LocalExtra.current.soft, modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text("+", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}


val FLOW = listOf("leicht", "mittel", "stark")

/** Fieber in den letzten 3 Tagen zusammen mit Durchfall oder Blut: Warntext, sonst null. */
fun feverAlarm(entries: List<Entry>, today: LocalDate = LocalDate.now(), days: List<HealthDay> = emptyList()): String? {
    val from = today.minusDays(2)
    val recent = entries.filter { !it.ts.localDate().isBefore(from) && !it.ts.localDate().isAfter(today) }
    val moods = recent.filterIsInstance<Mood>().filter { it.fever }
    val hcTemps = days.filter { val d = LocalDate.parse(it.date); !d.isBefore(from) && !d.isAfter(today) }.mapNotNull { it.tempMax }.filter { it >= 38.0 }
    if (moods.isEmpty() && hcTemps.isEmpty()) return null
    val stools = recent.filterIsInstance<Stool>().filter { !it.empty }
    val diarrhea = stools.any { it.bMax >= 6 }; val blood = stools.any { "blut" in it.flags }
    if (!diarrhea && !blood) return null
    val t = (moods.mapNotNull { it.temp } + hcTemps).maxOrNull()
    return "Fieber" + (t?.let { " (bis %.1f °C)".format(DE, it) } ?: "") + " zusammen mit " + listOfNotNull("Durchfall".takeIf { diarrhea }, "Blut im Stuhl".takeIf { blood }).joinToString(" und ") +
        " passt nicht zum Reizdarm, sondern eher zu einer Infektion oder Entzündung. Bitte ärztlich abklären lassen – " +
        "rasch bei hohem Fieber, starken Schmerzen, Blut im Stuhl oder Zeichen von Austrocknung (wenig Urin, Schwindel). Viel trinken."
}

@Composable
private fun FeverCard(text: String) {
    val ex = LocalExtra.current
    SectionCard {
        Text("⚠ Fieber und Darmbeschwerden", fontWeight = FontWeight.Bold, color = ex.warn, fontSize = 17.sp)
        Text(text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
        Muted("Diese Tage zählen nicht zur Auslöser-Suche.", Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CycleCard(entries: List<Entry>, worse: Boolean, onStart: () -> Unit, onEnd: (Menses) -> Unit, onEdit: (Edit) -> Unit) {
    val c = remember(entries) { Cycle(entries) }
    val last = remember(entries) { entries.filterIsInstance<Menses>().maxByOrNull { it.ts } }
    SectionCard("Zyklus") {
        when {
            !c.hasData -> Muted("Trage den Beginn deiner Periode ein. Dann zeigt die App den Zyklustag, wann die nächste Periode etwa kommt und ob dein Bauch rund um die Periode unruhiger ist.")
            c.ongoing -> Text("Periode, Tag ${c.cycleDay}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            else -> {
                val d = c.daysToNext; val n = c.nextStart
                Text("Zyklustag ${c.cycleDay ?: "–"}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                if (d != null && n != null) FitText("Nächste etwa ${Cycle.fmt(n)} (${Cycle.inDays(d)})" + if (!c.lengthKnown) " ~" else "", MaterialTheme.typography.bodyLarge)
                if (d != null && d <= 3) {
                    if (worse) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("⚠", color = LocalExtra.current.warn, modifier = Modifier.padding(end = 6.dp))
                        Explain("Bauch um Periode oft unruhig", "Erfahrungsgemäß sind die Tage rund um die Periode bei dir unruhiger für den Bauch. Plane Termine mit etwas Puffer." +
                            if (!c.lengthKnown) "\n\nDer Termin ist mit 28 Tagen geschätzt, bis mehr Zyklen eingetragen sind." else "")
                    } else Explain("Auf den Bauch achten", "Achte in den nächsten Tagen darauf, ob sich dein Bauch verändert." +
                        if (!c.lengthKnown) "\n\nDer Termin ist mit 28 Tagen geschätzt, bis mehr Zyklen eingetragen sind." else "", Modifier.padding(top = 6.dp))
                }
            }
        }
        Row(Modifier.padding(top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            val label = if (c.ongoing && last != null && last.end == null) "Periode beendet" else "Periode beginnt heute"
            Button(onClick = { if (c.ongoing && last != null && last.end == null) onEnd(last) else onStart() }, modifier = Modifier.weight(1f)) {
                FitText(label, MaterialTheme.typography.labelLarge) }
            OutlinedIconButton(onClick = { onEdit(Edit.P(null)) }, modifier = Modifier.padding(start = Space.s)) {
                Icon(Icons.Default.DateRange, "Anderer Tag") }
        }
    }
}

/** Begrüßung je nach Tageszeit und eine passende, freundliche Frage. */
object Greeting {
    fun hello(h: Int) = when (h) { in 5..10 -> "Guten Morgen"; in 11..17 -> "Hallo"; in 18..22 -> "Guten Abend"; else -> "Hallo" }
    fun prompt(h: Int, today: List<Entry>): String {
        val meals = today.filterIsInstance<Meal>().filter { !it.id.startsWith("water-") }
        return when {
            h in 5..10 && meals.isEmpty() -> "Schon gefrühstückt?"
            h in 11..14 && meals.none { java.time.Instant.ofEpochMilli(it.ts).atZone(java.time.ZoneId.systemDefault()).hour >= 11 } -> "Was gab's zu Mittag?"
            h >= 18 && today.none { it is Mood } -> "Wie war dein Tag? Kurz das Befinden eintragen."
            today.isEmpty() -> "Wie geht's deinem Bauch heute?"
            else -> "Schön, dass du dabei bist."
        }
    }
    /** Tage in Folge mit mindestens einem Eintrag, bis heute (oder gestern, falls heute noch nichts eingetragen ist). */
    fun streak(entries: List<Entry>, today: LocalDate = LocalDate.now()): Int {
        val days = entries.map { it.ts.localDate() }.toSet()
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }
}

private fun catColor(k: String) = when (k) { "meal" -> Cat.meal; "stool" -> Cat.stool; "mood" -> Cat.mood; "urine" -> Cat.urine; else -> Cat.med }

/** Eintragen-Kachel: weiß, mit farbigem Symbolkreis; gibt beim Antippen leicht nach. */
@Composable
internal fun HelperTile(title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 2.dp, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Column(Modifier.weight(1f)) {
                FitText(title, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                FitText(sub, androidx.compose.ui.text.TextStyle(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
    }
}

@Composable
private fun QuickTile(k: String, label: String, modifier: Modifier, compact: Boolean = false, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.94f else 1f, label = "tile")
    Surface(onClick = onClick, interactionSource = src, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 3.dp,
        modifier = modifier.height(82.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val ic = if (compact) 36.dp else 42.dp
            if (k == "meal") Column(Modifier.size(if (compact) 38.dp else 46.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Collage aus den vier Mahlzeit-Symbolen
                listOf(listOf("Frühstück", "Mittagessen"), listOf("Abendessen", "Snack")).forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { r.forEach { MealIcon(it, Modifier.size(if (compact) 18.dp else 22.dp)) } }
                }
            }
            else Box(Modifier.size(ic).clip(CircleShape).background(catColor(k).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { QuickIcon(k, Modifier.size(ic * 0.66f)) }
            FitText(label, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 13.sp, fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 4.dp, start = 3.dp, end = 3.dp))
        }
    }
}

/** Tagesring (welche Bereiche heute schon eingetragen sind) und Serien-Hinweis – ohne Druck. */
@Composable
private fun StreakCard(entries: List<Entry>, medOn: Boolean) {
    val today = LocalDate.now()
    val t = entries.filter { it.ts.localDate() == today }
    val areas = buildList {
        add("meal" to t.any { it is Meal && !it.id.startsWith("water-") }); add("stool" to t.any { it is Stool }); add("mood" to t.any { it is Mood })
        if (medOn) add("med" to t.any { it is Med })
    }
    val done = areas.count { it.second }
    val streak = remember(entries) { Greeting.streak(entries, today) }
    var info by remember { mutableStateOf(false) }
    if (info) AlertDialog(onDismissRequest = { info = false }, confirmButton = { TextButton(onClick = { info = false }) { Text("OK") } },
        title = { Text("Tagesring") },
        text = { Column {
            Text("Der Ring zeigt, welche Bereiche heute schon eingetragen sind – jedes Stück in der Farbe seines Bereichs:")
            areas.forEach { (k, ok) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(catColor(k)))
                    Text((if (ok) "✓ " else "○ ") + when (k) { "meal" -> "Mahlzeit"; "stool" -> "Stuhlgang"; "mood" -> "Befinden"; else -> "Medikament" },
                        fontWeight = if (ok) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Text("„Tage in Folge“ zählt die Tage mit mindestens einem Eintrag. Fehlt ein Tag, beginnt die Zählung neu. Ausblenden: Einstellungen → Darstellung.",
                modifier = Modifier.padding(top = 10.dp))
        } })
    Card(onClick = { info = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
        Row(Modifier.padding(horizontal = Space.l, vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                val track = LocalExtra.current.soft
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val st = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    val n = areas.size; val gap = 14f; val seg = 360f / n
                    areas.forEachIndexed { i, (k, ok) ->
                        drawArc(if (ok) catColor(k) else track, -90f + i * seg + gap / 2, seg - gap, false,
                            topLeft = androidx.compose.ui.geometry.Offset(st.width / 2, st.width / 2),
                            size = androidx.compose.ui.geometry.Size(size.width - st.width, size.height - st.width), style = st)
                    }
                }
                Text("$done/${areas.size}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
            Column(Modifier.weight(1f).padding(start = Space.l)) {
                FitText(when { streak >= 2 -> "$streak Tage in Folge dabei"; done == areas.size -> "Heute alles eingetragen"; else -> "Heute ${done} von ${areas.size} Bereichen" },
                    MaterialTheme.typography.titleMedium)
                FitText(if (streak >= 2) "Je mehr Tage, desto genauer die Auswertung" else "Jeder Eintrag macht die Auswertung genauer",
                    androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 14.sp), color = LocalExtra.current.muted)
            }
            Text("ⓘ", color = MaterialTheme.colorScheme.primary, fontSize = 18.sp, modifier = Modifier.padding(start = Space.s))
        }
    }
}


/** Erinnerung an den monatlichen Fragebogen – nur, wenn er schon einmal ausgefüllt wurde; mit ✕ bis zum nächsten Mal ausblendbar. */
@Composable
private fun CheckDue(kind: String, profile: Profile, onCheck: (Check) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    val last = Checks.last(profile.checks, kind)?.ts ?: 0L
    var hidden by remember(last) { mutableStateOf(sp.getLong("check_hide_$kind", 0L) > last) }
    var open by remember { mutableStateOf(false) }
    if (hidden) return
    if (open) CheckDialog(kind, onDismiss = { open = false }) { c -> open = false; onCheck(c) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FitText(if (kind == "sev") "Beschwerde-Check fällig" else "Stimmungs-Check fällig", MaterialTheme.typography.titleMedium)
                FitText("Dauert eine Minute, zeigt den Verlauf", androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 14.sp), color = LocalExtra.current.muted)
            }
            Button(onClick = { open = true }) { Text("Los") }
            IconButton(onClick = { sp.edit().putLong("check_hide_$kind", System.currentTimeMillis()).apply(); hidden = true }) { Icon(Icons.Default.Close, "Ausblenden") }
        }
    }
}

/** Koffein, Alkohol und Zuckeraustauschstoffe des Tages, eingeordnet gegen Richtwerte. */
@Composable
fun IntakeLines(d: de.bauchgefuehl.app.logic.Intake.Day, weightKg: Double?) {
    val I = de.bauchgefuehl.app.logic.Intake
    val ex = LocalExtra.current
    val rows = listOfNotNull(
        I.caffeineLevel(d, weightKg)?.let { "Koffein ca. ${d.caffeineMg.roundToInt()} mg" + (if (it.short == "auf einmal") " – auf einmal ${it.text}" else " – ${it.text.substringAfter("– ")}") to it },
        I.alcoholLevel(d)?.let { "Alkohol ca. ${it.text}" + (if (d.alcoholBy.size > 1) " (" + d.alcoholBy.entries.joinToString(", ") { (k, v) -> "${k.label} ${v.roundToInt()} g" } + ")" else "") to it },
        I.polyolLevel(d)?.let { "Zuckeraustauschstoffe ca. ${it.text}" to it },
    )
    var open by remember { mutableStateOf(false) }
    if (rows.isNotEmpty()) Column(Modifier.padding(top = 6.dp).clickable { open = !open }) {
        rows.forEach { (t, l) -> Text(t, fontSize = 14.sp, color = if (l.level == 2) ex.warn else ex.muted) }
        if (open) rows.forEach { (_, l) -> Text("• " + l.why, fontSize = 13.sp, color = ex.muted, modifier = Modifier.padding(top = 2.dp)) }
        else Text("Antippen: Was bedeuten die Richtwerte?", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    }
    val other = listOfNotNull(
        if (d.polyolUnknown.isNotEmpty()) "Zuckeraustauschstoffe ohne Mengenangabe: ${d.polyolUnknown.joinToString(", ")}" else null,
        d.sweetener.takeIf { it.isNotEmpty() }?.let { "Süßstoff: ${it.joinToString(", ")}" },
    )
    if (other.isNotEmpty()) Muted(other.joinToString(" · "), Modifier.padding(top = 4.dp))
}
