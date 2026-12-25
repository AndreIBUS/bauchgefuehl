package de.bauchgefuehl.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.MedReminder
import de.bauchgefuehl.app.data.*
import java.time.LocalDate

/** Einstellungen: Erinnerung an regelmäßige Medikamente mit Uhrzeiten und Zuordnung. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedReminderSection(prefs: Prefs, profile: Profile) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { MedReminder.schedule(ctx) }
    fun change(on: Boolean = prefs.medOn, times: List<Pair<Int, Int>> = prefs.medTimes, slots: Map<String, Set<Int>> = prefs.medSlots) {
        val turnedOn = on && !prefs.medOn
        prefs.changeMed(on, times, slots)
        if (turnedOn && Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else MedReminder.schedule(ctx)
    }
    val all = MedRoutine.slots(profile, prefs.medSlots)
    SectionCard("Erinnerung an Medikamente") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Regelmäßige Medikamente", fontWeight = FontWeight.SemiBold)
                Explain("Fragt zur Einnahmezeit nach", "Fragt zur Einnahmezeit „Medikamente eingenommen?“. Ein Tipp auf „Eingenommen“ trägt alle auf einmal ein. Kommt nicht, wenn schon alles eingetragen ist.")
            }
            Switch(prefs.medOn, { change(on = it) })
        }
        if (!prefs.medOn) return@SectionCard
        if (all.isEmpty()) { Muted("Noch keine regelmäßigen Medikamente: im Profil eintragen oder den Medikationsplan scannen.", Modifier.padding(top = 8.dp)); return@SectionCard }
        Label("Uhrzeiten")
        MedRoutine.SLOTS.forEachIndexed { i, s ->
            val used = all.values.any { i in it }
            if (!used) return@forEachIndexed
            val (h, m) = prefs.medTimes[i]
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(s, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { TimePickerDialog(ctx, { _, hh, mm -> change(times = prefs.medTimes.toMutableList().also { it[i] = hh to mm }) }, h, m, true).show() }) { Text("%02d:%02d Uhr".format(h, m)) }
            }
        }
        Label("Was wann")
        Muted("Aus dem Einnahmeschema des Medikationsplans (z. B. 1-0-1-0) übernommen, sonst morgens. Antippen zum Ändern.")
        all.forEach { (name, slots) ->
            Text(name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MedRoutine.SLOTS.forEachIndexed { i, s ->
                    FilterChip(i in slots, { change(slots = prefs.medSlots + (name to (if (i in slots) slots - i else slots + i))) }, label = { Text(s) })
                }
            }
        }
        TextButton(onClick = {
            val slot = (0 until 4).firstOrNull { s -> all.values.any { s in it } } ?: 0
            MedReminder.show(ctx, slot, MedRoutine.doses(profile, prefs.medSlots, slot))
        }, modifier = Modifier.padding(top = 6.dp)) { Text("Jetzt testen") }
    }
}

/** Tagebuch: offene Einnahmen von heute (Uhrzeit erreicht), mit einem Tipp bestätigen. */
@Composable
fun MedTodayCard(profile: Profile, entries: List<Entry>, times: List<Pair<Int, Int>>, overrides: Map<String, Set<Int>>, onTaken: (List<Med>) -> Unit, onSingle: () -> Unit) {
    val today = LocalDate.now(); val now = System.currentTimeMillis()
    val meds = entries.filterIsInstance<Med>()
    val due = (0 until 4).mapNotNull { s ->
        if (now < MedRoutine.startMs(today, times[s]) - 30 * 60_000L) return@mapNotNull null
        val open = MedRoutine.open(MedRoutine.doses(profile, overrides, s), meds, MedRoutine.window(today, times, s))
        if (open.isEmpty()) null else s to open
    }
    if (due.isEmpty()) return
    SectionCard("Medikamente eingenommen?") {
        due.forEach { (s, open) ->
            Text("${MedRoutine.SLOTS[s]} (%02d:%02d Uhr)".format(times[s].first, times[s].second), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            Text(open.joinToString(", ") { it.label }, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                Button(onClick = { onTaken(MedRoutine.toMeds(open, System.currentTimeMillis(), s)) }) { Text("Eingenommen") }
                TextButton(onClick = onSingle) { Text("Einzeln eintragen") }
            }
        }
    }
}

/** Tagebuch: übliche Mahlzeit für die Tageszeit mit einem Tipp eintragen (nur wenn heute noch keine dieser Art). */
@Composable
fun UsualMealCard(entries: List<Entry>, quickSave: Boolean, onSave: (Meal) -> Unit, onOpen: (Meal) -> Unit) {
    val h = java.time.LocalTime.now().hour
    val type = when (h) { in 5..10 -> "Frühstück"; in 11..14 -> "Mittagessen"; in 17..21 -> "Abendessen"; else -> return }
    val meals = entries.filterIsInstance<Meal>()
    val today = LocalDate.now()
    if (meals.any { it.meal == type && java.time.Instant.ofEpochMilli(it.ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today }) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    if (!sp.getBoolean("usual_on", true)) return
    val hideKey = "$today|$type"
    var hidden by remember(hideKey) { mutableStateOf(sp.getString("usual_hidden", "") == hideKey) }
    if (hidden) return
    val sg = remember(meals.size, type) { Usual.suggestions(meals, type, today) }
    if (sg.isEmpty()) return
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$type wie immer?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { sp.edit().putString("usual_hidden", hideKey).apply(); hidden = true }) {
                Icon(androidx.compose.material.icons.Icons.Default.Close, contentDescription = "Für heute ausblenden")
            }
        }
        sg.take(2).forEach { s ->
            Muted(s.label, Modifier.padding(top = 4.dp))
            Text(s.text, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { val m = Usual.copy(s.meal, type = type); if (quickSave) onSave(m) else onOpen(m) }) { Text(if (quickSave) "Eintragen" else "Übernehmen") }
                TextButton(onClick = { onOpen(Usual.copy(s.meal, type = type)) }) { Text("Anpassen") }
            }
        }
    }
}
