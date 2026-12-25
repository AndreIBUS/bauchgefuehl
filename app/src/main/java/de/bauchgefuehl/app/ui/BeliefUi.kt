package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.data.Belief
import de.bauchgefuehl.app.data.Beliefs
import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.logic.Analysis

/** Profil: eigene Erfahrungen notieren; die App gleicht sie mit den Einträgen ab. */
@Composable
fun BeliefSection(beliefs: List<Belief>, analysis: Analysis?, onChange: (List<Belief>) -> Unit) {
    SectionCard("Meine Erfahrungen") {
        Explain("Eigene Beobachtungen, mit den Einträgen geprüft", "Was du an dir beobachtest, z. B. „Pflaumen machen mir ein mulmiges Gefühl“ oder „Wenig Schlaf bekommt mir nicht“. Die App prüft es an deinen Einträgen, und es steht im Arztbericht.")
        beliefs.forEachIndexed { i, b ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = LocalExtra.current.line)
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("„${b.text}“", fontWeight = FontWeight.SemiBold)
                    Muted("Geprüft an: ${Beliefs.label(b)}")
                    analysis?.check(b)?.let { c ->
                        Text(c.verdict, color = when (c.level) { 2 -> LocalExtra.current.warn; -1 -> LocalExtra.current.good; else -> LocalExtra.current.muted },
                            modifier = Modifier.padding(top = 2.dp))
                    }
                }
                TextButton(onClick = { onChange(beliefs.filterIndexed { j, _ -> j != i }) }) { Text("Entfernen") }
            }
        }
        // Neue Erfahrung
        var text by remember { mutableStateOf("") }
        var draft by remember { mutableStateOf<Belief?>(null) }
        var picked by remember { mutableStateOf(false) } // Art selbst gewählt: nicht mehr automatisch raten
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = LocalExtra.current.line)
        OutlinedTextField(text, { text = it; draft = when { it.isBlank() -> { picked = false; null }; picked -> draft?.copy(text = it); else -> Beliefs.guess(it) } },
            label = { Text("Neue Erfahrung") }, modifier = Modifier.fillMaxWidth())
        draft?.let { d ->
            Label("Prüfen anhand")
            ChipsSingle(Beliefs.KINDS.values.toList(), Beliefs.KINDS[d.kind] ?: "Nur notieren") { v ->
                val k = Beliefs.KINDS.entries.first { it.value == v }.key; picked = true
                draft = d.copy(kind = k, key = if (k == d.kind) d.key else when (k) { "tag" -> K.tagsFromText(d.text).firstOrNull() ?: "fruktan"; "food" -> ""; else -> "" })
            }
            when (d.kind) {
                "food" -> OutlinedTextField(d.key, { picked = true; draft = d.copy(key = it) }, label = { Text("Lebensmittel, z. B. Pflaumen") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                "tag" -> ChipsSingle(K.TAGS.filterKeys { it !in K.DRINK_TAGS }.values.toList(), K.TAGS[d.key] ?: "") { v -> picked = true; draft = d.copy(key = K.TAGS.entries.first { it.value == v }.key) }
            }
            Button(onClick = { onChange(beliefs + d.copy(text = text.trim())); text = ""; draft = null; picked = false },
                enabled = d.kind != "food" || d.key.isNotBlank(), modifier = Modifier.padding(top = 10.dp)) { Text("Hinzufügen") }
        }
    }
}
