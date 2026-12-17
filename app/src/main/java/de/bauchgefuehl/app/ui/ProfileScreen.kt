package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Profile

@Composable
fun ProfileScreen(p: Profile, dishes: List<de.bauchgefuehl.app.data.Dish> = emptyList(), onDeleteDish: (String) -> Unit = {}, known: List<de.bauchgefuehl.app.data.Med> = emptyList(), onSave: (Profile) -> Unit) {
    var sex by remember(p) { mutableStateOf(p.sex) }
    var born by remember(p) { mutableStateOf(p.born?.toString() ?: "") }
    var height by remember(p) { mutableStateOf(p.height?.toString() ?: "") }
    var sub by remember(p) { mutableStateOf(p.sub) }
    var since by remember(p) { mutableStateOf(p.since?.toString() ?: "") }
    var dx by remember(p) { mutableStateOf(p.dx.toSet()) }
    var dxo by remember(p) { mutableStateOf(p.dxo) }
    var done by remember(p) { mutableStateOf(p.done.toSet()) }
    var fam by remember(p) { mutableStateOf(p.fam.toSet()) }
    var sym by remember(p) { mutableStateOf(p.sym.toSet()) }
    var meds by remember(p) { mutableStateOf(p.meds) }
    var intol by remember(p) { mutableStateOf(p.intol) }
    var enzName by remember(p) { mutableStateOf(p.enzName) }
    var enzUnits by remember(p) { mutableStateOf(p.enzUnits?.toString() ?: "") }
    var enzPerG by remember(p) { mutableStateOf(p.enzPerG?.toString() ?: "") }
    var plan by remember(p) { mutableStateOf(p.plan) }
    fun current() = Profile(sex, born.toIntOrNull(), height.toIntOrNull(), sub, since.toIntOrNull(), dx.toList(), dxo.trim(), done.toList(), fam.toList(), sym.toList(),
        meds.trim(), intol.trim(), enzName.trim(), enzUnits.toLongOrNull(), enzPerG.toIntOrNull(), plan)
    fun Set<String>.tog(k: String) = if (k in this) this - k else this + k

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Dein Profil", "Fließt in Auswertung und Warnzeichen ein")
        SectionCard {
            Label("Geschlecht")
            val sexes = linkedMapOf("" to "keine Angabe", "w" to "weiblich", "m" to "männlich", "d" to "divers")
            ChipsSingle(sexes.values.toList(), sexes[sex] ?: "keine Angabe") { v -> sex = sexes.entries.first { it.value == v }.key }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                NumField("Geburtsjahr", born, { born = it }, Modifier.weight(1f), decimal = false)
                NumField("Größe (cm)", height, { height = it }, Modifier.weight(1f), decimal = false)
            }
            Label("Reizdarm-Typ")
            ChipsSingle(K.SUBTYPES.values.toList(), K.SUBTYPES[sub] ?: "unbekannt") { v -> sub = K.SUBTYPES.entries.first { it.value == v }.key }
            NumField("Beschwerden seit (Jahr)", since, { since = it }, Modifier.fillMaxWidth().padding(top = 10.dp), decimal = false)
        }
        SectionCard("Gesundheit") {
            Label("Diagnosen und Vorerkrankungen"); ChipsMulti(K.DX, dx) { dx = dx.tog(it) }
            OutlinedTextField(dxo, { dxo = it }, label = { Text("Weitere Vorerkrankungen / Operationen") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Label("Bereits abgeklärt"); ChipsMulti(K.DONE, done) { done = done.tog(it) }
            Label("In der Familie"); ChipsMulti(K.FAM, fam) { fam = fam.tog(it) }
            Label("Aktuell bemerkt"); ChipsMulti(K.SYM, sym) { sym = sym.tog(it) }
            OutlinedTextField(meds, { meds = it }, label = { Text("Regelmäßige Medikamente (mit Komma)") }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            if (plan.isNotEmpty()) { Label("Aus dem Medikationsplan"); MedPlanList(plan) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                MedPlanScan(known, plan, if (plan.isEmpty()) "Medikationsplan scannen" else "Neu scannen") { l ->
                    plan = l
                    val have = meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                    meds = (have + l.filter { it.kind == "regelmäßig" }.map { it.name }.filter { n -> have.none { it.equals(n, true) } }).joinToString(", ")
                    onSave(current())
                }
                if (plan.isNotEmpty()) TextButton(onClick = { plan = emptyList(); onSave(current()) }) { Text("Plan entfernen") }
            }
            if (plan.isEmpty()) Muted("Den quadratischen Code oben rechts auf dem bundeseinheitlichen Medikationsplan scannen – die Medikamente stehen dann beim Eintragen zur Auswahl.", Modifier.padding(top = 4.dp))
            OutlinedTextField(intol, { intol = it }, label = { Text("Bekannte Unverträglichkeiten / Allergien") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        SectionCard("Enzym zu den Mahlzeiten") {
            Muted("Z. B. Pangrol oder Kreon. Die App schlägt dann bei jeder Mahlzeit die Kapselzahl nach Fettgehalt vor und gleicht sie mit deiner Einnahme ab.")
            OutlinedTextField(enzName, { enzName = it }, label = { Text("Präparat, z. B. Pangrol 40000") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumField("Lipase-Einheiten pro Kapsel", enzUnits, { enzUnits = it }, Modifier.weight(1f), decimal = false)
                NumField("Einheiten pro g Fett", enzPerG, { enzPerG = it }, Modifier.weight(1f), decimal = false)
            }
            if (enzUnits.isEmpty()) Regex("(\\d{4,6})").find(enzName)?.let { m -> TextButton(onClick = { enzUnits = m.value }) { Text("${m.value} Einheiten pro Kapsel übernehmen") } }
            Muted("Den Faktor pro Gramm Fett legt deine Ärztin oder dein Arzt fest (häufig 1.000–2.000). Leer lassen, wenn du ihn nicht kennst.", Modifier.padding(top = 6.dp))
        }
        SectionCard("Meine Gerichte & Lebensmittel") {
            if (dishes.isEmpty()) Muted("Noch keine gespeichert. Beim Eintragen einer Mahlzeit: Zutaten auswählen und „Zu Gericht zusammenfassen und speichern“ antippen – oder bei einem Lebensmittel ✎ → „Als eigenes Lebensmittel speichern“.")
            var ask by remember { mutableStateOf<de.bauchgefuehl.app.data.Dish?>(null) }
            dishes.forEach { d ->
                val it = d.asItem()
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Muted("${it.g.toInt()} g · ${it.kcal.toInt()} kcal" + (it.fat?.let { f -> " · F ${f.toInt()} g" } ?: "") +
                            if (d.items.size > 1) " · " + d.items.joinToString(", ") { i -> i.name } else "", maxLines = 2)
                    }
                    TextButton(onClick = { ask = d }) { Text("Löschen") }
                }
            }
            ask?.let { d -> AlertDialog(onDismissRequest = { ask = null }, title = { Text("„${d.name}“ löschen?") },
                text = { Text("Bereits eingetragene Mahlzeiten bleiben unverändert.") },
                confirmButton = { TextButton(onClick = { onDeleteDish(d.id); ask = null }) { Text("Löschen") } },
                dismissButton = { TextButton(onClick = { ask = null }) { Text("Abbrechen") } }) }
        }
        Button(onClick = {
            onSave(current())
        }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) { Text("Profil speichern") }
    }
}
