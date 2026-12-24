package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.BuildConfig
import de.bauchgefuehl.app.Updater
import kotlinx.coroutines.launch
import java.io.File

/** Zeigt ein verfügbares Update mit Download- und Installationsknopf. */
@Composable
fun UpdateBox(r: Updater.Release, onDismiss: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    Text("Neue Version ${r.version} verfügbar", fontWeight = FontWeight.Bold)
    Muted("Installiert: ${BuildConfig.VERSION_NAME}. Deine Daten bleiben beim Update erhalten.")
    val news = Updater.news(r.notes)
    if (news.isNotEmpty()) Text("Neu:", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    news.forEach { Text("• $it", modifier = Modifier.padding(top = 2.dp)) }
    err?.let { Text(it, color = LocalExtra.current.warn, modifier = Modifier.padding(top = 6.dp)) }
    progress?.let { if (file == null) LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding(top = 8.dp)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        Button(enabled = progress == null || file != null, onClick = {
            val f = file
            when {
                !Updater.canInstall(ctx) -> { err = "Bitte erlaube „Unbekannte Apps installieren“ für Bauchgefühl und tippe danach erneut."; Updater.openInstallPermission(ctx) }
                f != null -> Updater.install(ctx, f)
                else -> scope.launch {
                    err = null; progress = 0f
                    runCatching { Updater.download(ctx, r) { p -> progress = p } }
                        .onSuccess { file = it; Updater.install(ctx, it) }
                        .onFailure { err = "Download fehlgeschlagen."; progress = null }
                }
            }
        }) { Text(if (file != null) "Installieren" else "Update laden") }
        onDismiss?.let { TextButton(onClick = it) { Text("Später") } }
    }
}

@Composable
fun UpdateSection() {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<String?>(null) }
    var rel by remember { mutableStateOf<Updater.Release?>(null) }
    SectionCard("App-Version ${BuildConfig.VERSION_NAME}") {
        Text("Bauchgefühl ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
        if (!Updater.enabled) { Muted("Diese Version ist ohne Update-Quelle gebaut."); return@SectionCard }
        Muted("Updates kommen direkt von github.com/${Updater.repo}. Die App prüft bei jedem Öffnen.")
        val ctx = LocalContext.current
        TextButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/${Updater.repo}/releases"))) } },
            contentPadding = PaddingValues(0.dp)) { Text("Alle Änderungen (Changelog) auf GitHub") }
        rel?.let { Spacer(Modifier.height(8.dp)); UpdateBox(it); return@SectionCard }
        state?.let { Muted(it, Modifier.padding(top = 6.dp)) }
        OutlinedButton(onClick = {
            scope.launch { state = "Suche …"; val r = runCatching { Updater.check() }
                r.onSuccess { if (it == null) state = "Du hast die neueste Version." else { rel = it; state = null } }.onFailure { state = "GitHub nicht erreichbar." } }
        }, modifier = Modifier.padding(top = 8.dp)) { Text("Nach Updates suchen") }
    }
}
