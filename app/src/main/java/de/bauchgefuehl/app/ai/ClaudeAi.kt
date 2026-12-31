package de.bauchgefuehl.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.*
import de.bauchgefuehl.app.data.K
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Optionale KI-Funktionen über die Claude API mit dem eigenen API-Schlüssel des Nutzers.
 * Der Schlüssel bleibt auf dem Gerät (nicht in Backups).
 */
object ClaudeAi {
    private const val MODEL = "claude-opus-5-5"

    data class AiItem(val name: String, val g: Double, val kcal100: Double, val fat100: Double?,
                      val carb100: Double? = null, val sugar100: Double? = null, val protein100: Double? = null) {
        fun item() = de.bauchgefuehl.app.data.Item(name, kcal100, g, fat100, carb100, sugar100, protein100)
    }
    data class AiMeal(val items: List<AiItem>, val tags: List<String>, val hidden: List<String>, val hint: String)

    class AiError(msg: String) : Exception(msg)

    fun key(c: Context): String = c.getSharedPreferences("secret", Context.MODE_PRIVATE).getString("anthropic_key", "") ?: ""
    fun setKey(c: Context, k: String) = c.getSharedPreferences("secret", Context.MODE_PRIVATE).edit().putString("anthropic_key", k.trim()).apply()
    /** KI direkt in der App: mit Claude-Schlüssel oder mit einem anderen eingerichteten Anbieter. */
    fun enabled(c: Context) = when (val p = OtherAi.provider(c)) { "claude" -> key(c).isNotBlank(); else -> OtherAi.enabled(c, p) }

    private var cached: Pair<String, AnthropicClient>? = null
    private fun client(c: Context): AnthropicClient {
        val k = key(c); if (k.isBlank()) throw AiError("Kein API-Schlüssel hinterlegt (Einstellungen → KI-Funktionen).")
        cached?.let { if (it.first == k) return it.second }
        return AnthropicOkHttpClient.builder().apiKey(k).build().also { cached = k to it }
    }

    /** Prüft einen Schlüssel mit einer kostenlosen Abfrage (Modellinfo, keine Tokens). null = gültig, sonst Fehlertext. */
    suspend fun test(key: String): String? = withContext(Dispatchers.IO) {
        if (!key.startsWith("sk-ant-")) return@withContext "Das sieht nicht wie ein Claude-API-Schlüssel aus (beginnt mit sk-ant-)."
        val c = AnthropicOkHttpClient.builder().apiKey(key).build()
        try { c.models().retrieve(MODEL); null }
        catch (e: UnauthorizedException) { "Schlüssel ungültig oder gelöscht." }
        catch (e: AnthropicServiceException) { if (e.statusCode() == 403) "Schlüssel gesperrt oder Konto ohne Zugriff." else null }
        catch (e: Exception) { null } // offline: speichern, Fehler zeigt sich bei der ersten Nutzung
        finally { runCatching { c.close() } }
    }

    /** Liest ein Bild, verkleinert es auf max. 1280 px und kodiert es als JPEG. */
    fun loadJpeg(c: Context, uri: Uri, max: Int = 1280): ByteArray {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1; while (maxOf(opts.outWidth, opts.outHeight) / sample > max * 2) sample *= 2
        val bmp = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw AiError("Bild konnte nicht gelesen werden.")
        val s = minOf(1f, max.toFloat() / maxOf(bmp.width, bmp.height))
        val scaled = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    internal val FORMAT = """
Antworte NUR mit einem JSON-Objekt in diesem Format, ohne weiteren Text:
{"komponenten":[{"name":"Name der Komponente auf Deutsch, z. B. Vollkornbrot","gramm":Zahl,"kcal100":Zahl,"fett100":Zahl,"kh100":Zahl,"zucker100":Zahl,"eiweiss100":Zahl}],"ausloeser":["…"],"vielleicht_versteckt":["…"],"hinweis":"ein kurzer Satz auf Deutsch"}
Erlaubte Werte für ausloeser und vielleicht_versteckt: ${K.TAGS.keys.joinToString(", ")}.
Bedeutung: fruktan=Zwiebel/Knoblauch/Lauch/Inulin, weizen=Weizen/Roggen/Gerste/Dinkel, laktose=Milchprodukte mit Laktose, fruktose=Fruktoseüberschuss (Apfel, Birne, Honig, Agave), polyole=Zuckeralkohole oder Steinobst/Pilze/Blumenkohl, gos=Hülsenfrüchte, fett=sehr fettig/frittiert, scharf, kaffee=Koffein, alkohol, kohlensaeure, suessstoff, ballast=sehr ballaststoffreich.
"vielleicht_versteckt" = Zutaten, die man nicht sieht, die in so einem Gericht aber üblich sind (z. B. Zwiebel in Soßen).
Fett ist wichtig, weil danach Verdauungsenzyme dosiert werden: schätze fett100 (g Fett pro 100 g) sorgfältig nach deutschen Richtwerten. kh100 = Kohlenhydrate, zucker100 = davon Zucker, eiweiss100 = Eiweiß, jeweils g pro 100 g.""".trimIndent()

    private suspend fun ask(c: Context, prompt: String, jpeg: ByteArray?, effort: BetaOutputConfig.Effort, maxTokens: Long): String {
        if (OtherAi.provider(c) != "claude") return OtherAi.ask(c, prompt, jpeg)
        return askClaude(c, prompt, jpeg, effort, maxTokens)
    }

    private suspend fun askClaude(c: Context, prompt: String, jpeg: ByteArray?, effort: BetaOutputConfig.Effort, maxTokens: Long): String = withContext(Dispatchers.IO) {
        val blocks = mutableListOf<BetaContentBlockParam>()
        if (jpeg != null) blocks += BetaContentBlockParam.ofImage(BetaImageBlockParam.builder()
            .source(BetaBase64ImageSource.builder().data(Base64.encodeToString(jpeg, Base64.NO_WRAP)).mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).build())
            .build())
        blocks += BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(prompt).build())
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(maxTokens)
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
            .outputConfig(BetaOutputConfig.builder().effort(effort).build())
            .addUserMessageOfContentBlockParams(blocks)
            .build()
        val msg = try { client(c).beta().messages().create(params) }
        catch (e: UnauthorizedException) { throw AiError("API-Schlüssel ungültig.") }
        catch (e: RateLimitException) { throw AiError("Gerade zu viele Anfragen. Bitte gleich noch einmal versuchen.") }
        catch (e: AnthropicServiceException) { throw AiError("Claude-Dienst meldet einen Fehler (${e.statusCode()}).") }
        catch (e: AiError) { throw e }
        catch (e: Exception) { throw AiError("Keine Verbindung zur Claude API.") }
        if (msg.stopReason().orElse(null) == BetaStopReason.REFUSAL) throw AiError("Die Anfrage wurde abgelehnt. Bitte manuell eintragen.")
        msg.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
    }

    internal fun parseMeal(text: String): AiMeal {
        val s = text.indexOf('{'); val e = text.lastIndexOf('}')
        if (s < 0 || e <= s) throw AiError("Antwort nicht lesbar. Bitte manuell eintragen.")
        val o = JSONObject(text.substring(s, e + 1))
        fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } }?.filter { it in K.TAGS } ?: emptyList()
        val items = o.optJSONArray("komponenten")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map {
                AiItem(it.optString("name", "").trim().takeUnless { n -> n.isBlank() || n.startsWith("deutscher Name") || n.startsWith("Name der Komponente") }?.take(60) ?: "Unbekannt (Name ergänzen)", it.optDouble("gramm", 100.0).coerceAtLeast(0.0),
                    it.optDouble("kcal100", 0.0).coerceAtLeast(0.0), it.optDouble("fett100").takeIf { f -> !f.isNaN() && f >= 0 },
                    it.optDouble("kh100").takeIf { f -> !f.isNaN() && f >= 0 }, it.optDouble("zucker100").takeIf { f -> !f.isNaN() && f >= 0 },
                    it.optDouble("eiweiss100").takeIf { f -> !f.isNaN() && f >= 0 })
            }
        } ?: emptyList()
        // Vorlage statt Antwort (z. B. die eigene Anweisung aus der Zwischenablage): nichts übernehmen
        if (items.isNotEmpty() && items.all { it.name.startsWith("Unbekannt") && it.kcal100 == 0.0 }) throw AiError("Das ist die Anweisung, nicht Claudes Antwort. Bitte in der Claude-App die Antwort kopieren.")
        val tags = strs("ausloeser")
        return AiMeal(items, tags, strs("vielleicht_versteckt") - tags.toSet(), o.optString("hinweis"))
    }

    val PROMPT_PHOTO get() = "Du hilfst bei einem Ernährungstagebuch für Reizdarm. Erkenne auf dem Foto die Speisen und Getränke, schätze die Portion in Gramm, kcal und Fett pro 100 g.\n$FORMAT"
    val PROMPT_PACKAGE get() = "Du hilfst bei einem Ernährungstagebuch für Reizdarm. Das Foto zeigt eine Lebensmittelverpackung (Vorderseite, Nährwerttabelle oder Zutatenliste). Lies Produktname, kcal und Fett pro 100 g und die Zutaten. Gib das Produkt als eine Komponente mit einer üblichen Portion an und leite die Auslöser aus der Zutatenliste ab. Ist keine Zutatenliste sichtbar, schreibe das in den Hinweis.\n$FORMAT"
    fun promptText(text: String) = "Du hilfst bei einem Ernährungstagebuch für Reizdarm. Zerlege diese Beschreibung einer Mahlzeit in Bestandteile mit geschätzter Menge, kcal und Fett pro 100 g:\n\"\"\"${text.take(500)}\"\"\"\n$FORMAT"

    suspend fun mealFromPhoto(c: Context, jpeg: ByteArray) = parseMeal(ask(c, PROMPT_PHOTO, jpeg, BetaOutputConfig.Effort.LOW, 4000))
    suspend fun mealFromPackage(c: Context, jpeg: ByteArray) = parseMeal(ask(c, PROMPT_PACKAGE, jpeg, BetaOutputConfig.Effort.LOW, 4000))
    suspend fun mealFromText(c: Context, text: String) = parseMeal(ask(c, promptText(text), null, BetaOutputConfig.Effort.LOW, 4000))
    suspend fun assessment(c: Context, report: String, literature: String = ""): String = ask(c, promptAssessment(report, literature), null, BetaOutputConfig.Effort.MEDIUM, 16000)

    fun promptAssessment(report: String, literature: String = "") = """
Du bist eine medizinische Informationshilfe für Menschen mit Reizdarm-Beschwerden in Deutschland. Grundlage: S3-Leitlinie Reizdarmsyndrom der DGVS und Rom-IV-Kriterien. Du stellst keine Diagnose.
Bewerte die folgenden Tagebuchdaten. Berücksichtige Alter, Geschlecht, Vorerkrankungen, Medikamente (inkl. Wirkung auf die Verdauung), Enzymersatz und dessen Dosierung, und Lebensstil.
Antworte auf Deutsch in einfacher Sprache, als reiner Text ohne Markdown-Zeichen, mit diesen Abschnitten:
1. Kurz gesagt (2-3 Sätze)
2. Was die Daten zeigen
3. Mögliche Einflüsse (Ernährung, Medikamente, Enzymdosis, Stress, Schlaf, Zyklus) – jeweils mit Hinweis, wie sicher das bei der Datenmenge ist
4. Warnzeichen – was ärztlich abgeklärt werden sollte und wie dringend
5. Fragen für den nächsten Arzttermin
6. Was du selbst ausprobieren kannst (leitliniennah, z. B. FODMAP-Auslassdiät nur mit Ernährungsfachkraft, Flohsamen, Bewegung, Stressreduktion). Keine eigenen Dosisänderungen empfehlen.
Schreibe nichts, was über die Daten hinausgeht.

DATEN:
$report""".trimIndent() + if (literature.isBlank()) "" else """


FACHLITERATUR (aus PubMed, englische Kurzfassungen zu Themen aus den Daten):
$literature

Nutze die Fachliteratur nur, wo sie zu den Daten passt, und nenne dann die PMID in Klammern, z. B. (PMID 12345678). Erfinde keine Quellen."""
}
