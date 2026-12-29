package de.bauchgefuehl.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.bauchgefuehl.app.data.Feedback
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Feedback & Wünsche als Chat mit dem Entwickler. */
@Composable
fun FeedbackScreen(load: (suspend (android.content.Context) -> List<Feedback.Msg>)? = null,
                   loadImage: suspend (android.content.Context, Int) -> ByteArray? = { c, id -> Feedback.image(c, id) }, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msgs by remember { mutableStateOf<List<Feedback.Msg>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var kind by remember { mutableStateOf("wunsch") }
    var text by remember { mutableStateOf("") }
    var withDevice by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    // Angehängte Bilder (schon verkleinert) und Großansicht
    var picked by remember { mutableStateOf<List<ByteArray>>(emptyList()) }
    var big by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(Feedback.MAX_IMAGES)) { uris ->
        scope.launch { picked = (picked + uris.mapNotNull { Feedback.prepare(ctx, it) }).take(Feedback.MAX_IMAGES) }
    }
    val list = rememberLazyListState()
    // Für die Benachrichtigung bei einer Antwort
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    suspend fun reload() { msgs = load?.invoke(ctx) ?: Feedback.thread(ctx); Feedback.markRead(ctx, msgs); loading = false; if (msgs.isNotEmpty()) list.scrollToItem(msgs.size) }
    // Beim Öffnen laden und, solange der Chat offen ist, alle 30 Sekunden nach Antworten schauen
    LaunchedEffect(Unit) { reload(); while (load == null) { kotlinx.coroutines.delay(30_000); runCatching { reload() } } }
    val fmt = remember { DateTimeFormatter.ofPattern("d.M. HH:mm") }

    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Feedback & Wünsche", "Direkt an André, den Entwickler")
        Row(Modifier.padding(horizontal = 16.dp)) { TextButton(onClick = onDone, contentPadding = PaddingValues(0.dp)) { Text("‹ Zurück") } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                Muted("Fehler gefunden, Idee oder Frage? Schreib mir einfach. Ich antworte hier – du siehst es im Tagebuch, sobald eine Antwort da ist.\n" +
                    "Gesendet wird nur, was du abschickst, an meinen eigenen Server (${Feedback.HOST}) – ohne Namen und ohne Konto. Dein Tagebuch bleibt auf dem Handy.",
                    Modifier.padding(bottom = 8.dp))
            }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
            items(msgs) { m ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = if (m.admin) Alignment.Start else Alignment.End) {
                    Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (m.admin) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        // Farben ausdrücklich setzen, sonst ist die Schrift im dunklen Design schwarz auf dunkel
                        val fg = if (m.admin) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        if (m.kind.isNotEmpty()) Text(Feedback.KINDS[m.kind] ?: m.kind, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (m.admin) fg else MaterialTheme.colorScheme.primary)
                        if (m.body.isNotBlank()) Text(m.body, color = fg)
                        if (m.images.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            m.images.forEach { id ->
                                val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, id) { value = loadImage(ctx, id)?.let(::bitmapOf) }
                                Box(Modifier.size(88.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = bmp != null) { big = bmp }, contentAlignment = Alignment.Center) {
                                    bmp?.let { Image(it, "Bild", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                        ?: CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                    Muted((if (m.admin) "André · " else "") + Instant.ofEpochMilli(m.ts).atZone(ZoneId.systemDefault()).format(fmt), Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                ChipsSingle(Feedback.KINDS.values.toList(), Feedback.KINDS[kind] ?: "") { l -> kind = Feedback.KINDS.entries.first { it.value == l }.key }
                OutlinedTextField(text, { text = it; err = null }, Modifier.fillMaxWidth().padding(top = 6.dp), placeholder = { Text("Deine Nachricht …") }, minLines = 2, maxLines = 6,
                    trailingIcon = { if (picked.size < Feedback.MAX_IMAGES) IconButton(onClick = {
                        pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("📎", fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = "Bild anhängen" }) } })
                if (picked.isNotEmpty()) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        picked.forEachIndexed { i, b ->
                            val bmp = remember(b) { bitmapOf(b) }
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))) {
                                bmp?.let { Image(it, "Anhang", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.scrim.copy(alpha = .6f),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(22.dp).clickable { picked = picked.filterIndexed { j, _ -> j != i } }) {
                                    Icon(androidx.compose.material.icons.Icons.Default.Close, "Entfernen", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.padding(3.dp))
                                }
                            }
                        }
                    }
                    Muted("Achte darauf, dass auf Screenshots nichts Privates zu sehen ist (z. B. Gesundheitsdaten).", Modifier.padding(top = 4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(withDevice, { withDevice = it })
                    Text("Handymodell mitsenden (hilft bei Fehlern)", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Button(enabled = (text.isNotBlank() || picked.isNotEmpty()) && !busy, onClick = {
                        busy = true
                        scope.launch {
                            val dev = if (withDevice) "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}" else null
                            Feedback.send(ctx, kind, text.trim(), version, dev, picked)
                                .onSuccess { text = ""; picked = emptyList(); reload(); de.bauchgefuehl.app.FeedbackCheck.schedule(ctx)
                                    if (android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                                        notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                                .onFailure { err = it.message ?: "Senden hat nicht geklappt. Bist du online?" }
                            busy = false
                        }
                    }) { Text("Senden", fontWeight = FontWeight.Bold) }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
            }
        }
    }
    big?.let { b ->
        androidx.compose.ui.window.Dialog({ big = null }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).clickable { big = null }, contentAlignment = Alignment.Center) {
                Image(b, "Bild groß", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
            }
        }
    }
}

private fun bitmapOf(b: ByteArray): androidx.compose.ui.graphics.ImageBitmap? =
    runCatching { android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
