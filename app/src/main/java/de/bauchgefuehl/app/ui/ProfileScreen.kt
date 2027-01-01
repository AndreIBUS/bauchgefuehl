package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Profile

@Composable
fun ProfileScreen(p: Profile, dishes: List<de.bauchgefuehl.app.data.Dish> = emptyList(), onDeleteDish: (String) -> Unit = {}, known: List<de.bauchgefuehl.app.data.Med> = emptyList(),
                  analysis: de.bauchgefuehl.app.logic.Analysis? = null, step: String? = null, onSetup: (() -> Unit)? = null, onTour: (() -> Unit)? = null, onSave: (Profile) -> Unit) {
    fun show(k: String) = step == null || step == k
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
    var start by remember(p) { mutableStateOf(p.start.toSet()) }
    var tried by remember(p) { mutableStateOf(p.tried) }
    var factors by remember(p) { mutableStateOf(p.factors) }
    var checks by remember(p) { mutableStateOf(p.checks) }
    var startNote by remember(p) { mutableStateOf(p.startNote) }
    var smoke by remember(p) { mutableStateOf(p.smoke) }
    var vape by remember(p) { mutableStateOf(p.vape) }
    var smokeFrom by remember(p) { mutableStateOf(p.smokeFrom?.toString() ?: "") }
    var smokeTo by remember(p) { mutableStateOf(p.smokeTo?.toString() ?: "") }
    var smokePerDay by remember(p) { mutableStateOf(p.smokePerDay?.toString() ?: "") }
    var vapeFrom by remember(p) { mutableStateOf(p.vapeFrom?.toString() ?: "") }
    var vapeTo by remember(p) { mutableStateOf(p.vapeTo?.toString() ?: "") }
    var vapeNic by remember(p) { mutableStateOf(p.vapeNic) }
    var cycle by remember(p) { mutableStateOf(p.cycle) }
    var working by remember(p) { mutableStateOf(p.working) }
    var workDays by remember(p) { mutableStateOf(p.workDays) }
    var away by remember(p) { mutableStateOf(p.away) }
    var dieting by remember(p) { mutableStateOf(p.dieting) }
    fun current() = Profile(sex, born.toIntOrNull(), height.toIntOrNull(), sub, since.toIntOrNull(), dx.toList(), dxo.trim(), done.toList(), fam.toList(), sym.toList(),
        meds.trim(), intol.trim(), plan = plan, reintro = p.reintro, mealMeds = mealMeds, questions = p.questions, favs = p.favs, beliefs = beliefs,
        start = start.toList(), tried = tried, checks = checks, startNote = startNote.trim(), smoke = smoke, vape = vape,
        smokeFrom = smokeFrom.toIntOrNull(), smokeTo = smokeTo.toIntOrNull().takeIf { smoke == "frueher" }, smokePerDay = smokePerDay.toIntOrNull(),
        vapeFrom = vapeFrom.toIntOrNull(), vapeTo = vapeTo.toIntOrNull().takeIf { vape == "frueher" }, vapeNic = vapeNic, cycle = cycle, factors = factors, working = working, workDays = workDays, away = away, supps = p.supps, dieting = dieting)
    fun Set<String>.tog(k: String) = if (k in this) this - k else this + k
    // Im Einrichtungs-Assistenten: Änderungen automatisch speichern
    if (step != null) { val cur = current(); LaunchedEffect(cur) { if (cur != p) { kotlinx.coroutines.delay(700); onSave(cur) } } }

    Column(if (step == null) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
        if (step == null) Header("Dein Profil", "Fließt in Auswertung und Warnzeichen ein")
        if (step == null && onSetup != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HelperTile("Einrichtung", "Schritt für Schritt", Modifier.weight(1f), onSetup)
            onTour?.let { HelperTile("Tour", "durch die App", Modifier.weight(1f), it) }
        }
        if (show("person")) SectionCard("Über dich") {
            Label("Geschlecht")
            val sexes = linkedMapOf("" to "keine Angabe", "w" to "weiblich", "m" to "männlich", "d" to "divers")
            ChipsSingle(sexes.values.toList(), sexes[sex] ?: "keine Angabe") { v -> sex = sexes.entries.first { it.value == v }.key }
            if (sex == "w" || sex == "d") {
                Label("Zyklus erfassen")
                val cy = linkedMapOf("" to "ja", "wechsel" to "nein, Wechseljahre", "aus" to "nein, anderer Grund")
                ChipsSingle(cy.values.toList(), cy[cycle] ?: "ja") { v -> cycle = cy.entries.first { it.value == v }.key }
                if (cycle.isNotEmpty()) Muted("Zyklus-Karte, Haken „Periode“ und Zyklus-Hinweise sind ausgeblendet. Bisherige Einträge bleiben erhalten.")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                NumField("Geburtsjahr", born, { born = it }, Modifier.weight(1f), decimal = false)
                NumField("Größe (cm)", height, { height = it }, Modifier.weight(1f), decimal = false)
            }
            val w = analysis?.lastWeight
            val b = de.bauchgefuehl.app.logic.Weight.bmi(w, height.toIntOrNull())
            if (w != null) {
                Text("Gewicht zuletzt ${"%.1f".format(w).replace('.', ',')} kg" + (b?.let { " · BMI ${"%.1f".format(it).replace('.', ',')} (${de.bauchgefuehl.app.logic.Weight.bmiClass(it)})" } ?: ""),
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                analysis.weightChange?.takeIf { kotlin.math.abs(it.pct) >= 0.02 }?.let { c ->
                    Muted("Seit ${c.fromDate.format(java.time.format.DateTimeFormatter.ofPattern("d.M.yyyy"))}: ${if (c.pct > 0) "+" else "−"}${"%.1f".format(kotlin.math.abs(c.to - c.from)).replace('.', ',')} kg (${Math.round(kotlin.math.abs(c.pct) * 100)} %)") }
                Muted("Gewicht trägst du unter „Befinden“ ein oder es kommt über Health Connect. Der BMI berücksichtigt weder Muskeln noch Alter – nur ein grober Anhalt.")
            } else Muted("Gewicht unter „Befinden“ eintragen (oder über Health Connect), dann steht hier dein BMI.", Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable { dieting = !dieting }) {
                Column(Modifier.weight(1f)) {
                    Text("Ich nehme gerade bewusst ab", fontWeight = FontWeight.SemiBold)
                    Muted("Dann warnt die Auswertung nicht bei Gewichtsverlust.")
                }
                Switch(dieting, { dieting = it })
            }
        }
        if (show("reizdarm")) SectionCard("Reizdarm") {
            Label("Reizdarm-Typ")
            ChipsSingle(K.SUBTYPES.values.toList(), K.SUBTYPES[sub] ?: "unbekannt") { v -> sub = K.SUBTYPES.entries.first { it.value == v }.key }
            val calc = remember(analysis) { analysis?.let { de.bauchgefuehl.app.logic.Subtype.recent(it.stools) } }
            if (calc != null) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Explain("Laut Tagebuch: ${calc.label}", "Berechnet nach der Rom-IV-Regel aus den letzten 90 Tagen: ${calc.detail}. Mehr als 25 % harte Stuhlgänge (Typ 1–2) sprechen für RDS-O, mehr als 25 % weiche (Typ 6–7) für RDS-D, beides für RDS-M. Eine Diagnose stellt die Ärztin oder der Arzt.",
                    Modifier.weight(1f))
                if (calc.sub != sub) TextButton(onClick = { sub = calc.sub }) { Text("Übernehmen") }
            } else Muted("Ab ${de.bauchgefuehl.app.logic.Subtype.MIN} Stuhlgängen im Tagebuch schlägt die App den Typ vor.", Modifier.padding(top = 4.dp), maxLines = 1)
            NumField("Beschwerden seit (Jahr)", since, { since = it }, Modifier.fillMaxWidth().padding(top = 10.dp), decimal = false)
            Label("Begonnen nach"); ChipsMulti(de.bauchgefuehl.app.data.History.START, start) { start = start.tog(it) }
            OutlinedTextField(startNote, { startNote = it }, label = { Text("Näheres, z. B. Heimreise aus dem Urlaub") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (show("gesundheit")) SectionCard("Gesundheit") {
            Label("Diagnosen und Vorerkrankungen"); ChipsMulti(K.DX, dx) { dx = dx.tog(it) }
            OutlinedTextField(dxo, { dxo = it }, label = { Text("Weitere Vorerkrankungen / Operationen") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Label("Bereits abgeklärt"); ChipsMulti(K.DONE, done) { done = done.tog(it) }
            Label("In der Familie"); ChipsMulti(K.FAM, fam) { fam = fam.tog(it) }
            Label("Aktuell bemerkt"); ChipsMulti(K.SYM, sym) { sym = sym.tog(it) }
        }
        if (show("lebensstil")) SectionCard("Lebensstil") {
            val S = de.bauchgefuehl.app.data.History.SMOKE
            Label("Rauchen"); ChipsSingle(S.values.toList(), S[smoke] ?: "keine Angabe") { v -> smoke = S.entries.first { it.value == v }.key }
            if (smoke == "frueher" || smoke == "aktuell") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumField(if (smoke == "aktuell") "Seit (Jahr)" else "Von (Jahr)", smokeFrom, { smokeFrom = it }, Modifier.weight(1f), decimal = false)
                if (smoke == "frueher") NumField("Aufgehört", smokeTo, { smokeTo = it }, Modifier.weight(1f), decimal = false)
                NumField("Pro Tag", smokePerDay, { smokePerDay = it }, Modifier.weight(1f), decimal = false)
            }
            de.bauchgefuehl.app.data.History.packYears(current())?.let { py -> Explain("≈ ${"%.1f".format(java.util.Locale.GERMANY, py).removeSuffix(",0")} Packungsjahre",
                "Packungsjahre = Zigaretten pro Tag ÷ 20 × Jahre. Das übliche Maß, mit dem Ärztinnen und Ärzte die Belastung durch Rauchen einschätzen.", Modifier.padding(top = 4.dp)) }
            Label("E-Zigarette / Vapen"); ChipsSingle(S.values.toList(), S[vape] ?: "keine Angabe") { v -> vape = S.entries.first { it.value == v }.key }
            if (vape == "frueher" || vape == "aktuell") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    NumField(if (vape == "aktuell") "Seit (Jahr)" else "Von (Jahr)", vapeFrom, { vapeFrom = it }, Modifier.weight(1f), decimal = false)
                    if (vape == "frueher") NumField("Aufgehört", vapeTo, { vapeTo = it }, Modifier.weight(1f), decimal = false)
                }
                val N = linkedMapOf("" to "keine Angabe", "ja" to "mit Nikotin", "nein" to "ohne Nikotin")
                ChipsSingle(N.values.toList(), N[vapeNic] ?: "keine Angabe") { v -> vapeNic = N.entries.first { it.value == v }.key }
            }
        }
        if (show("medis")) SectionCard("Medikamente und Unverträglichkeiten") {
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
        if (show("alltag")) SectionCard("Arbeit und Urlaub") {
            Explain("Wozu?", "Die Auswertung vergleicht Arbeitstage, freie Tage und Urlaub: Ist der Bauch im Urlaub ruhiger, spricht das für Stress und Alltag als Auslöser. Ist er auf Reisen unruhiger, eher für anderes Essen, Wasser oder Tagesablauf.")
            Label("Berufstätig / feste Tage")
            val W = de.bauchgefuehl.app.data.DayKind.WORKING
            ChipsSingle(W.values.toList(), W[working] ?: "keine Angabe") { v -> working = W.entries.first { it.value == v }.key }
            if (working == "" || working == "ja") {
                Label("Arbeitstage")
                val D = de.bauchgefuehl.app.data.DayKind.DOW
                ChipsMulti(D.indices.associate { (it + 1).toString() to D[it] }, workDays.map { it.toString() }.toSet()) { k ->
                    val d = k.toInt(); workDays = (if (d in workDays) workDays - d else workDays + d).sorted() }
            }
            if (working == "" || working == "ja") Muted("Auch ohne klassisches Wochenende: einfach die Tage wählen, an denen du arbeitest.", Modifier.padding(top = 4.dp))
            if (working == "schicht") Muted("Im Befinden wählst du dann jeden Tag Früh-, Spät-, Nachtschicht oder Frei. Die Auswertung vergleicht die Schichten, denn gerade Nachtschichten bringen Essen, Schlaf und die innere Uhr des Darms durcheinander.", Modifier.padding(top = 4.dp))
            Label("Urlaub und freie Zeiten")
            away.sortedByDescending { it.from }.forEach { a ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(de.bauchgefuehl.app.data.DayKind.text(a), Modifier.weight(1f))
                    TextButton(onClick = { away = away - a; onSave(current()) }) { Text("Entfernen") }
                }
            }
            AwayAdd { a -> away = away + a; onSave(current()) }
            Muted("Unterwegs auf Reise ohne Eintrag hier? Im Befinden „Reise“ anhaken zählt ebenfalls als verreist.", Modifier.padding(top = 4.dp))
        }
        if (show("behandlung")) TriedSection(tried) { tried = it; onSave(current()) }
        if (show("faktoren")) SectionCard("Eigene Faktoren") {
            Explain("Was willst du beobachten?", "Eigene Punkte wie Kaffee, Alkohol, spät gegessen oder Wetterumschwung. Du hakst sie im Befinden an; die Statistik zeigt, ob der Bauch in den 24 Stunden danach unruhiger ist. Antippen entfernt einen Faktor, bisherige Einträge bleiben.")
            if (factors.isNotEmpty()) ChipsMulti(factors.associateWith { it }, factors.toSet()) { f -> factors = factors - f; onSave(current()) }
            var nf by remember { mutableStateOf("") }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(top = Space.s)) {
                OutlinedTextField(nf, { nf = it }, label = { Text("Neuer Faktor") }, singleLine = true, modifier = Modifier.weight(1f))
                TextButton(onClick = { val n = nf.trim().take(30); if (n.isNotEmpty() && factors.none { it.equals(n, true) }) { factors = factors + n; onSave(current()) }; nf = "" }) { Text("Hinzufügen") }
            }
        }
        if (show("frageboegen")) ChecksSection(checks) { checks = it; onSave(current()) }
        if (show("enzyme")) MealMedSection(mealMeds) { mealMeds = it; onSave(current()) }
        if (show("erfahrungen")) BeliefSection(beliefs, analysis) { beliefs = it; onSave(current()) }
        if (step == null) Button(onClick = {
            onSave(current())
        }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) { Text("Profil speichern") }
    }
}

/** Bisherige Behandlungen: antippen, was schon versucht wurde, dann die Wirkung wählen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TriedSection(tried: List<de.bauchgefuehl.app.data.Tried>, onChange: (List<de.bauchgefuehl.app.data.Tried>) -> Unit) {
    val H = de.bauchgefuehl.app.data.History
    SectionCard("Bisherige Behandlungen") {
        Explain("Was hast du schon ausprobiert?", "Antippen, was du schon versucht hast – Mittel, Ernährung oder Therapie – und dann wählen, ob es geholfen hat. Das fragt fast jede Ärztin und jeder Arzt; es erscheint im Arztbericht.")
        val names = tried.map { it.name }.toSet()
        fun tog(n: String) = onChange(if (n in names) tried.filter { it.name != n } else tried + de.bauchgefuehl.app.data.Tried(n))
        H.TREAT_GROUPS.forEach { (g, l) -> Label(g); ChipsMulti(l.associateWith { it }, names) { tog(it) } }
        tried.map { it.name }.filter { it !in H.TREAT }.takeIf { it.isNotEmpty() }?.let { own -> Label("Eigene"); ChipsMulti(own.associateWith { it }, names) { tog(it) } }
        tried.forEach { t ->
            Column(Modifier.padding(top = Space.m)) {
                FitText(t.name, MaterialTheme.typography.titleSmall)
                ChipsSingle(H.RES_SHORT.values.toList(), H.RES_SHORT[t.res] ?: "") { v ->
                    val r = H.RES_SHORT.entries.first { it.value == v }.key
                    onChange(tried.map { if (it.name == t.name) it.copy(res = if (it.res == r) "" else r) else it })
                }
            }
        }
        var other by remember { mutableStateOf("") }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(top = Space.s)) {
            OutlinedTextField(other, { other = it }, label = { Text("Weiteres") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton(onClick = { val n = other.trim(); if (n.isNotEmpty() && tried.none { it.name.equals(n, true) }) onChange(tried + de.bauchgefuehl.app.data.Tried(n)); other = "" }) { Text("Hinzufügen") }
        }
    }
}

/** Neuen Urlaub / freie Zeit von–bis anlegen. */
@Composable
internal fun AwayAdd(onAdd: (de.bauchgefuehl.app.data.Away) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf(false) }
    if (!open) { OutlinedButton(onClick = { open = true }, modifier = Modifier.padding(top = 6.dp)) { Text("+ Urlaub / freie Zeit") }; return }
    var from by remember { mutableStateOf(java.time.LocalDate.now()) }
    var to by remember { mutableStateOf(java.time.LocalDate.now().plusDays(6)) }
    var kind by remember { mutableStateOf("verreist") }
    var note by remember { mutableStateOf("") }
    fun pick(d: java.time.LocalDate, set: (java.time.LocalDate) -> Unit) =
        android.app.DatePickerDialog(ctx, { _, y, m, day -> set(java.time.LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    val f = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")
    Column(Modifier.padding(top = 6.dp)) {
        val A = de.bauchgefuehl.app.data.DayKind.AWAY
        ChipsSingle(A.values.toList(), A[kind] ?: "") { v -> kind = A.entries.first { it.value == v }.key }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = { pick(from) { from = it; if (to.isBefore(it)) to = it } }) { Text("von " + from.format(f)) }
            OutlinedButton(onClick = { pick(to) { to = maxOf(it, from) } }) { Text("bis " + to.format(f)) }
        }
        OutlinedTextField(note, { note = it }, label = { Text("Wohin / Notiz (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(onClick = { onAdd(de.bauchgefuehl.app.data.Away(from, to, kind, note.trim())); open = false }) { Text("Hinzufügen") }
            TextButton(onClick = { open = false }) { Text("Abbrechen") }
        }
    }
}
