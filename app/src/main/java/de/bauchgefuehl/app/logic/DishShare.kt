package de.bauchgefuehl.app.logic

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import de.bauchgefuehl.app.data.Codec
import de.bauchgefuehl.app.data.Dish
import de.bauchgefuehl.app.data.newId
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt

/**
 * Eigene Gerichte teilen (z. B. per WhatsApp): lesbare Nachricht mit einem Code am Ende. Wer die App hat,
 * übernimmt das Gericht über „Teilen → Bauchgefühl“ oder durch Einfügen der Nachricht in die Suche.
 * Es geht kein Server dazwischen – alles steckt in der Nachricht.
 */
object DishShare {
    const val MARK = "BG-GERICHT:"
    private val CODE = Regex("""BG-GERICHT:([A-Za-z0-9_-]+)""")

    /** Vom System oder aus der Suche empfangenes Gericht; die App zeigt dann den Übernehmen-Dialog. */
    val pending = mutableStateOf<Dish?>(null)

    fun code(d: Dish): String {
        val o = Codec.dishJson(d).apply { remove("id"); remove("ts"); remove("type") }
        val bos = ByteArrayOutputStream(); GZIPOutputStream(bos).use { it.write(o.toString().toByteArray()) }
        return MARK + Base64.getUrlEncoder().withoutPadding().encodeToString(bos.toByteArray())
    }

    fun message(d: Dish, appUrl: String): String {
        val i = d.asItem()
        val zut = d.items.joinToString(", ") { "${it.name} ${it.g.roundToInt()} g" }
        return "🍲 Gericht „${d.name}“ aus der App Bauchgefühl\n" +
            "Zutaten: $zut\n" +
            "Zusammen ${d.grams.roundToInt()} g · ${i.kcal.roundToInt()} kcal" + (i.fat?.let { " · ${it.roundToInt()} g Fett" } ?: "") + "\n\n" +
            "Übernehmen: Nachricht kopieren, in Bauchgefühl bei „Mahlzeit“ ins Suchfeld einfügen – oder Nachricht teilen an „Bauchgefühl“.\n" +
            "App: $appUrl\n\n" + code(d)
    }

    fun contains(text: String?) = text != null && CODE.containsMatchIn(text)

    fun decode(text: String?): Dish? = runCatching {
        val c = CODE.find(text ?: return null)?.groupValues?.get(1) ?: return null
        val raw = GZIPInputStream(ByteArrayInputStream(Base64.getUrlDecoder().decode(c))).use { it.readBytes() }.decodeToString()
        val o = JSONObject(raw).put("id", newId()).put("ts", System.currentTimeMillis())
        Codec.parseDish(o)?.takeIf { it.name.isNotBlank() && it.items.isNotEmpty() }
    }.getOrNull()

    /** Name frei machen, falls es schon ein Gericht mit dem Namen gibt. */
    fun freeName(name: String, taken: Collection<String>): String {
        if (taken.none { it.equals(name, true) }) return name
        var n = 2; while (taken.any { it.equals("$name ($n)", true) }) n++; return "$name ($n)"
    }

    fun share(ctx: Context, d: Dish) {
        val url = "https://github.com/${de.bauchgefuehl.app.Updater.repo.ifBlank { "AndreIBUS/bauchgefuehl" }}/releases/latest"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message(d, url)).putExtra(Intent.EXTRA_SUBJECT, "Gericht: ${d.name}")
        ctx.startActivity(Intent.createChooser(send, "Gericht teilen"))
    }
}
