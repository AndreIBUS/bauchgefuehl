package de.bauchgefuehl.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Toiletten-Hilfe unterwegs: Karte zum Vorzeigen, Toiletten in der Nähe, Tipps. */
object Toilet {
    data class Lang(val key: String, val name: String, val title: String, val text: String, val thanks: String, val search: String)
    val LANGS = listOf(
        Lang("de", "Deutsch", "Bitte um Hilfe", "Ich habe eine chronische Darmerkrankung und muss dringend auf die Toilette. Darf ich bitte Ihre Toilette benutzen?", "Vielen Dank!", "Toilette"),
        Lang("en", "English", "Please help", "I have a chronic bowel condition and urgently need a toilet. May I please use yours?", "Thank you very much!", "public toilet"),
        Lang("tr", "Türkçe", "Lütfen yardım edin", "Kronik bir bağırsak hastalığım var ve acilen tuvalete gitmem gerekiyor. Tuvaletinizi kullanabilir miyim?", "Çok teşekkür ederim!", "tuvalet"),
        Lang("es", "Español", "Por favor, ayúdeme", "Tengo una enfermedad intestinal crónica y necesito urgentemente un baño. ¿Puedo usar el suyo, por favor?", "¡Muchas gracias!", "baño público"),
        Lang("it", "Italiano", "Per favore, aiutatemi", "Ho una malattia intestinale cronica e ho urgente bisogno di un bagno. Posso usare il vostro, per favore?", "Grazie mille!", "bagno pubblico"),
        Lang("fr", "Français", "S'il vous plaît, aidez-moi", "J'ai une maladie intestinale chronique et j'ai besoin d'aller aux toilettes de toute urgence. Puis-je utiliser les vôtres, s'il vous plaît ?", "Merci beaucoup !", "toilettes publiques"),
    )
}

@Composable
fun ToiletScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(Toilet.LANGS.firstOrNull { it.key == sp.getString("toilet_lang", "de") } ?: Toilet.LANGS[0]) }
    var card by remember { mutableStateOf(false) }
    fun maps() = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(lang.search))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { android.widget.Toast.makeText(ctx, "Keine Karten-App gefunden.", android.widget.Toast.LENGTH_SHORT).show() }

    if (card) { ToiletCard(lang) { card = false }; return }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Toilette", "Hilfe unterwegs")
        Row(Modifier.padding(horizontal = 16.dp)) { TextButton(onClick = onDone, contentPadding = PaddingValues(0.dp)) { Text("‹ Zurück") } }
        SectionCard("Karte zum Vorzeigen") {
            Muted("Groß und hell auf dem Bildschirm, z. B. im Laden, Café oder an der Kasse. Kein Erklären nötig.")
            Label("Sprache")
            ChipsSingle(Toilet.LANGS.map { it.name }, lang.name) { n -> lang = Toilet.LANGS.first { it.name == n }; sp.edit().putString("toilet_lang", lang.key).apply() }
            Button(onClick = { card = true }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)) { Text("Karte zeigen", fontSize = 17.sp) }
        }
        SectionCard("Toiletten in der Nähe") {
            Muted("Öffnet deine Karten-App mit einer Suche nach „${lang.search}“ rund um deinen Standort.")
            OutlinedButton(onClick = { maps() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("In Karten suchen") }
            Text("Gut zu wissen", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            Bullet("„Die Nette Toilette“: In vielen Städten dürfen Gäste und Passanten die Toilette von Cafés und Geschäften mit diesem Aufkleber kostenlos benutzen.")
            Bullet("Euroschlüssel: öffnet viele barrierefreie Toiletten an Autobahnen, Bahnhöfen und in Innenstädten. Erhältlich für Menschen mit bestimmten Behinderungen oder chronischen Darmerkrankungen (z. B. Morbus Crohn, Colitis ulcerosa, Stoma). Ob er bei dir möglich ist, mit Arzt oder Ärztin klären; Bezug über den CBF Darmstadt.")
            Bullet("Toiletten-Apps und Karten-Apps zeigen öffentliche WCs, auch Raststätten und Bahnhöfe.")
        }
        SectionCard("Gut vorbereitet") {
            Bullet("Notfall-Set in der Tasche: Feuchttücher, Ersatzunterwäsche, kleine Tüte, Taschentücher, ggf. dein Akut-Medikament.")
            Bullet("Vor dem Losgehen in Ruhe zur Toilette, ohne Druck. Bei langen Fahrten Pausen einplanen.")
            Bullet("Steigt die Sorge, hilft die Übung „Akut: 5-4-3-2-1“. Sorge allein kann den Darm schon unruhig machen.")
            Bullet("Tipp: Halte das App-Symbol von Bauchgefühl gedrückt und zieh „Toilette“ auf den Startbildschirm. Dann ist die Karte mit einem Tipp da.")
        }
    }
}

@Composable
private fun Bullet(t: String) = Row(Modifier.padding(top = 6.dp)) { Text("•  "); Text(t, fontSize = 15.sp) }

@Composable
private fun ToiletCard(l: Toilet.Lang, onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onClose() }
    // Bildschirm hell und an, solange die Karte gezeigt wird
    DisposableEffect(Unit) {
        val w = (ctx as? Activity)?.window
        val old = w?.attributes?.screenBrightness
        w?.let { it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); it.attributes = it.attributes.apply { screenBrightness = 1f } }
        onDispose { w?.let { it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); it.attributes = it.attributes.apply { screenBrightness = old ?: -1f } } }
    }
    Column(Modifier.fillMaxSize().background(Color.White).clickable { onClose() }.padding(28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("WC", color = Color(0xFF1F5FBF), fontSize = 64.sp, fontWeight = FontWeight.Black)
        Text(l.title, color = Color.Black, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Text(l.text, color = Color.Black, fontSize = 26.sp, lineHeight = 36.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
        Text(l.thanks, color = Color.Black, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp))
        Text("Antippen zum Schließen", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 40.dp))
    }
}
