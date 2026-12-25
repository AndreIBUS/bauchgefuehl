package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.data.MealMed
import de.bauchgefuehl.app.data.MealMeds
import de.bauchgefuehl.app.logic.de

private fun Double.short() = if (this % 1.0 == 0.0) toLong().toString() else toString().replace('.', ',')
private fun String.num() = replace(',', '.').trim().toDoubleOrNull()

/** Kurzbeschreibung, z. B. „nach Fett · 1 Kapsel je 20 g Fett (40.000 Einheiten, 2.000/g)“. */
fun MealMed.summary(): String {
    val b = b
    val calc = when {
        !b.recommend && basis == "kh" -> "nur protokollieren"
        perPiece == null -> "nur zählen"
        unitsPiece != null && unitsPerG != null -> "1 $form je ${perPiece!!.de()} ${b.noun} (${fmtUnits(unitsPiece)} Einheiten, ${fmtUnits(unitsPerG.toLong())}/g)"
        else -> "1 $form je ${perPiece!!.short()} ${b.noun}"
    }
    return (if (basis == "keine") "zu jeder Mahlzeit" else "nach ${b.label}") + " · " + calc
}

/** Liste im Profil: Medikamente zur Mahlzeit anlegen, ändern, entfernen. */
@Composable
fun MealMedSection(list: List<MealMed>, onChange: (List<MealMed>) -> Unit) {
    var edit by remember { mutableStateOf<MealMed?>(null) }
    var add by remember { mutableStateOf(false) }
    SectionCard("Medikamente zur Mahlzeit") {
        Explain("Mittel, die sich nach dem Essen richten", "Für Mittel, die sich nach dem Essen richten – z. B. Pankreatin (Pangrol, Kreon) nach Fett oder Laktase nach Laktose. Die App schlägt bei jeder Mahlzeit die Menge vor und du zählst, was du genommen hast. Optional: ohne Eintrag erscheint nichts davon.")
        list.forEach { mm ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(mm.name, fontWeight = FontWeight.SemiBold); Muted(mm.summary()) }
                TextButton(onClick = { edit = mm }) { Text("Ändern") }
            }
        }
        OutlinedButton(onClick = { add = true }, modifier = Modifier.padding(top = 10.dp)) { Text("+ Medikament zur Mahlzeit") }
    }
    if (add) MealMedDialog(null, { onChange(list + it); add = false }, null) { add = false }
    edit?.let { e -> MealMedDialog(e, { n -> onChange(list.map { if (it.id == e.id) n else it }); edit = null }, { onChange(list.filter { it.id != e.id }); edit = null }) { edit = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealMedDialog(e: MealMed?, onSave: (MealMed) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(e?.name ?: "") }
    var basis by remember { mutableStateOf(e?.basis ?: "fett") }
    var form by remember { mutableStateOf(e?.form ?: "Kapsel") }
    var byUnits by remember { mutableStateOf(e?.let { it.unitsPiece != null } ?: true) }
    var units by remember { mutableStateOf(e?.unitsPiece?.toString() ?: "") }
    var perG by remember { mutableStateOf(e?.unitsPerG?.short() ?: "") }
    var gPer by remember { mutableStateOf(e?.gPerPiece?.short() ?: "") }
    val b = MealMeds.basis(basis)
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (e == null) "Medikament zur Mahlzeit" else e.name) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { name = it }, label = { Text("Name, z. B. Pangrol 40000") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Richtet sich nach", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MealMeds.BASES.forEach { x -> FilterChip(basis == x.key, { basis = x.key; if (x.key != "fett") byUnits = units.isNotBlank() }, label = { Text(x.label) }) }
            }
            Muted("Z. B. ${b.example}. ${b.hint}", Modifier.padding(top = 4.dp))
            Text("Darreichung", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MealMeds.FORMS.forEach { f -> FilterChip(form == f, { form = f }, label = { Text(f) }) } }
            if (b.recommend) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    Text("Mit Einheiten rechnen (z. B. Lipase, FCC)", modifier = Modifier.weight(1f)); Switch(byUnits, { byUnits = it })
                }
                if (byUnits) {
                    NumField("Einheiten pro ${form}", units, { units = it }, Modifier.fillMaxWidth(), decimal = false)
                    if (units.isEmpty()) Regex("(\\d{4,6})").find(name)?.let { m -> TextButton(onClick = { units = m.value }) { Text("${m.value} übernehmen") } }
                    NumField("Einheiten pro ${b.noun}", perG, { perG = it }, Modifier.fillMaxWidth().padding(top = 6.dp))
                    if (basis == "fett") Muted("Häufig 1.000–2.000 Lipase-Einheiten pro g Fett – legt deine Ärztin oder dein Arzt fest.")
                } else NumField("1 $form reicht für … ${b.noun}", gPer, { gPer = it }, Modifier.fillMaxWidth())
                Muted("Leer lassen, wenn du es nicht weißt – dann zählst du nur.", Modifier.padding(top = 4.dp))
            }
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
            val rec = b.recommend
            onSave(MealMed(e?.id ?: de.bauchgefuehl.app.data.newId(), name.trim(), basis,
                if (rec && byUnits) units.toLongOrNull() else null, if (rec && byUnits) perG.num() else null, if (rec && !byUnits) gPer.num() else null, form))
        }) { Text("Speichern") } },
        dismissButton = { Row {
            if (onDelete != null) TextButton(onClick = onDelete) { Text("Entfernen") }
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        } })
}
