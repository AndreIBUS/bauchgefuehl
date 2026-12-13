package de.bauchgefuehl.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.hm
import de.bauchgefuehl.app.logic.localDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

sealed interface Edit {
    data class M(val e: Meal?) : Edit
    data class S(val e: Stool?) : Edit
    data class O(val e: Mood?) : Edit
    data class D(val e: Med?) : Edit
}

private val DE = Locale.GERMANY
fun LocalDate.long(): String = format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", DE))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryScreen(entries: List<Entry>, days: List<HealthDay>, update: de.bauchgefuehl.app.Updater.Release? = null, onSkipUpdate: () -> Unit = {}, onEdit: (Edit) -> Unit) {
    var day by remember { mutableStateOf(LocalDate.now()) }
    val today = LocalDate.now()
    val list = entries.filter { it.ts.localDate() == day }.sortedBy { it.ts }
    val hd = days.firstOrNull { it.date == day.toString() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Header("Bauchgefühl", today.long()) }
        if (update != null) item { SectionCard { UpdateBox(update, onSkipUpdate) } }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("meal", "Mahlzeit", Edit.M(null)), Triple("stool", "Stuhlgang", Edit.S(null)), Triple("mood", "Befinden", Edit.O(null)), Triple("med", "Medikament", Edit.D(null)))
                    .forEach { (k, label, e) ->
                        Surface(onClick = { onEdit(e) }, shape = RoundedCornerShape(16.dp), color = if (k == "meal") Apricot else LocalExtra.current.soft,
                            modifier = Modifier.weight(1f).height(92.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                QuickIcon(k)
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = if (k == "meal") Color(0xFF2A1406) else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (day == today) "Heute" else day.long(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorheriger Tag") }
                IconButton(onClick = { day = day.plusDays(1) }, enabled = day < today) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Tag") }
            }
        }
        if (hd != null) item {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                hd.steps?.let { Pill("%,d Schritte".format(DE, it)) }
                hd.sleepMin?.let { Pill("Schlaf ${it / 60}:${"%02d".format(it % 60)} h") }
                hd.restHr?.let { Pill("Ruhepuls $it") }
                hd.hrv?.let { Pill("HRV ${it.roundToInt()} ms") }
                hd.weight?.let { Pill("%.1f kg".format(DE, it)) }
            }
        }
        if (list.isEmpty()) item {
            Muted("Noch nichts eingetragen. Fang mit der nächsten Mahlzeit an.", Modifier.padding(24.dp))
        }
        items(list, key = { it.id }) { e -> EntryRowView(e) { onEdit(it) } }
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
private fun EntryRowView(e: Entry, onEdit: (Edit) -> Unit) {
    val edit = when (e) { is Meal -> Edit.M(e); is Stool -> Edit.S(e); is Mood -> Edit.O(e); is Med -> Edit.D(e) }
    Row(Modifier.fillMaxWidth().clickable { onEdit(edit) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(e.ts.hm(), fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
        if (e is Stool && !e.empty) BristolIcon(e.bristol, Modifier.size(34.dp, 22.dp).padding(end = 6.dp))
        Column(Modifier.weight(1f)) {
            when (e) {
                is Meal -> {
                    Text(e.meal + if (e.kcal > 0) " · ${e.kcal.roundToInt()} kcal" else "", fontWeight = FontWeight.Bold)
                    Text(e.items.joinToString(", ") { it.name }.ifEmpty { e.note }, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { e.tags.forEach { Pill(K.TAGS[it] ?: it, hot = true) } }
                }
                is Stool -> {
                    Text(if (e.empty) "Toilettengang ohne Erfolg" else "Stuhlgang · Bristol ${e.bristol}", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill((if (e.empty) "Drang " else "Dringlichkeit ") + e.urgency); Pill("Schmerz ${e.pain}"); Pill("Blähungen ${e.bloating}")
                        e.flags.filter { it != "ohne" }.forEach { Pill(K.SFLAGS[it] ?: it, hot = true) }
                    }
                }
                is Mood -> {
                    Text("Befinden · Stress ${e.stress}", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Pill("Stimmung ${e.mood}"); e.sleepQ?.let { Pill("Schlaf $it/10") }; e.sleepH?.let { Pill("%.1f Std.".format(DE, it).replace(",0 ", " ")) }
                        e.anx?.let { Pill("Toilettensorge $it/10", hot = it >= 5) }
                        e.flags.forEach { Pill(K.OUTINGS[it] ?: K.OFLAGS[it] ?: it) }
                    }
                }
                is Med -> {
                    Text("Medikament · ${e.name}", fontWeight = FontWeight.Bold)
                    Text(listOf(e.dose, e.kind).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 14.sp)
                }
            }
            val note = when (e) { is Stool -> e.note; is Mood -> e.note; is Med -> e.note; else -> "" }
            if (note.isNotBlank()) Muted(note)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = LocalExtra.current.line)
}
