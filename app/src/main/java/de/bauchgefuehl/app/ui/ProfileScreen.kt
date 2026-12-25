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
fun ProfileScreen(p: Profile, dishes: List<de.bauchgefuehl.app.data.Dish> = emptyList(), onDeleteDish: (String) -> Unit = {}, known: List<de.bauchgefuehl.app.data.Med> = emptyList(),
                  analysis: de.bauchgefuehl.app.logic.Analysis? = null, onSave: (Profile) -> Unit) {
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
    var mealMeds by remember(p) { mutableStateOf(p.mealMeds) }
    var plan by remember(p) { mutableStateOf(p.plan) }
    var beliefs by remember(p) { mutableStateOf(p.beliefs) }
    fun current() = Profile(sex, born.toIntOrNull(), height.toIntOrNull(), sub, since.toIntOrNull(), dx.toList(), dxo.trim(), done.toList(), fam.toList(), sym.toList(),
        meds.trim(), intol.trim(), plan = plan, reintro = p.reintro, mealMeds = mealMeds, questions = p.questions, favs = p.favs, beliefs = beliefs)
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
        MealMedSection(mealMeds) { mealMeds = it; onSave(current()) }
        BeliefSection(beliefs, analysis) { beliefs = it; onSave(current()) }
        Button(onClick = {
            onSave(current())
        }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) { Text("Profil speichern") }
    }
}
