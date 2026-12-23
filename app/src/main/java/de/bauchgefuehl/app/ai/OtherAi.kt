package de.bauchgefuehl.app.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Andere KI-Anbieter mit OpenAI-kompatibler Schnittstelle (Chat Completions).
 * Schlüssel und Modell bleiben wie der Claude-Schlüssel nur auf dem Gerät.
 */
object OtherAi {
    data class Provider(val key: String, val name: String, val base: String, val model: String, val keyUrl: String?, val hint: String)

    val PROVIDERS = listOf(
        Provider("openai", "OpenAI (ChatGPT)", "https://api.openai.com/v1", "gpt-4o-mini", "https://platform.openai.com/api-keys",
            "Konto bei platform.openai.com (nicht das ChatGPT-Abo), Guthaben aufladen, unter API Keys einen Schlüssel erstellen."),
        Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "https://aistudio.google.com/apikey",
            "Im Google AI Studio mit dem Google-Konto anmelden und „Create API key“ tippen. Es gibt ein kostenloses Kontingent."),
        Provider("mistral", "Mistral (Frankreich)", "https://api.mistral.ai/v1", "mistral-medium-latest", "https://console.mistral.ai/api-keys",
            "Konto bei console.mistral.ai anlegen und unter API Keys einen Schlüssel erstellen. Server in der EU."),
        Provider("openrouter", "OpenRouter (viele Modelle)", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", "https://openrouter.ai/keys",
            "Ein Schlüssel für viele Anbieter. Das Modell schreibst du als „anbieter/modell“."),
        Provider("custom", "Andere (eigene Adresse)", "", "", null,
            "Jeder Dienst mit OpenAI-kompatibler Schnittstelle, z. B. ein eigener Server. Adresse bis „…/v1“ eintragen."),
    )

    private fun sp(c: Context) = c.getSharedPreferences("secret", Context.MODE_PRIVATE)
    fun provider(c: Context): String = sp(c).getString("ai_provider", "claude") ?: "claude"
    fun setProvider(c: Context, p: String) = sp(c).edit().putString("ai_provider", p).apply()
    fun info(p: String) = PROVIDERS.firstOrNull { it.key == p }
    fun key(c: Context, p: String) = sp(c).getString("key_$p", "") ?: ""
    fun model(c: Context, p: String) = sp(c).getString("model_$p", null)?.takeIf { it.isNotBlank() } ?: info(p)?.model.orEmpty()
    fun base(c: Context, p: String) = (if (p == "custom") sp(c).getString("base_custom", "") ?: "" else info(p)?.base.orEmpty()).trimEnd('/')
    fun save(c: Context, p: String, key: String, model: String, base: String? = null) {
        sp(c).edit().putString("key_$p", key.trim()).putString("model_$p", model.trim()).apply {
            if (p == "custom" && base != null) putString("base_custom", base.trim())
        }.apply()
    }
    fun clear(c: Context, p: String) = sp(c).edit().remove("key_$p").apply()
    fun enabled(c: Context, p: String) = key(c, p).isNotBlank() && base(c, p).isNotBlank() && model(c, p).isNotBlank()
    fun label(c: Context): String = info(provider(c))?.name?.substringBefore(" (") ?: "Claude"

    private fun http(url: String, key: String, body: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 120000
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("HTTP-Referer", "https://github.com/AndreIBUS/bauchgefuehl"); conn.setRequestProperty("X-Title", "Bauchgefuehl")
        try {
            if (body != null) { conn.requestMethod = "POST"; conn.doOutput = true; conn.outputStream.use { it.write(body.toByteArray()) } }
            val code = conn.responseCode
            val text = (if (code >= 400) conn.errorStream else conn.inputStream)?.bufferedReader()?.readText().orEmpty()
            return code to text
        } finally { conn.disconnect() }
    }

    /** Anfrage im Format der Chat Completions; mit Bild als data-URL. */
    internal fun body(model: String, prompt: String, jpeg: ByteArray?): String {
        val content = JSONArray()
        if (jpeg != null) content.put(JSONObject().put("type", "image_url")
            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(jpeg))))
        content.put(JSONObject().put("type", "text").put("text", prompt))
        return JSONObject().put("model", model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content))).toString()
    }

    /** Text der Antwort; manche Dienste liefern ihn als Liste von Teilen. */
    internal fun answer(json: String): String {
        val msg = JSONObject(json).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: throw ClaudeAi.AiError("Antwort nicht lesbar.")
        return when (val c = msg.opt("content")) {
            is String -> c
            is JSONArray -> (0 until c.length()).mapNotNull { c.optJSONObject(it)?.optString("text") }.joinToString("")
            else -> throw ClaudeAi.AiError("Die KI hat keine Antwort geliefert.")
        }
    }

    internal fun errorText(code: Int, body: String, name: String): String {
        val detail = runCatching { JSONObject(body).let { o -> o.optJSONObject("error")?.optString("message") ?: o.optString("message") } }.getOrNull()
            ?.takeIf { it.isNotBlank() }?.take(160)
        return when (code) {
            401 -> "Schlüssel ungültig ($name)."
            402 -> "Kein Guthaben mehr bei $name."
            403 -> "Kein Zugriff – Schlüssel gesperrt oder Modell nicht freigeschaltet ($name)."
            404 -> "Modell oder Adresse nicht gefunden ($name)." + (detail?.let { " $it" } ?: "")
            429 -> "Gerade zu viele Anfragen oder Kontingent aufgebraucht ($name). Bitte später noch einmal."
            else -> "$name meldet einen Fehler ($code)." + (detail?.let { " $it" } ?: "")
        }
    }

    suspend fun ask(c: Context, prompt: String, jpeg: ByteArray?): String = withContext(Dispatchers.IO) {
        val p = provider(c); val name = info(p)?.name ?: p
        val k = key(c, p); if (k.isBlank()) throw ClaudeAi.AiError("Kein API-Schlüssel für $name hinterlegt (Einstellungen → KI-Funktionen).")
        val (code, text) = try { http(base(c, p) + "/chat/completions", k, body(model(c, p), prompt, jpeg)) }
        catch (e: Exception) { throw ClaudeAi.AiError("Keine Verbindung zu $name.") }
        if (code >= 400) throw ClaudeAi.AiError(errorText(code, text, name))
        answer(text)
    }

    /** Modell-IDs aus der Modellliste (Gemini liefert „models/…“). */
    internal fun modelIds(json: String): List<String> =
        JSONObject(json).optJSONArray("data")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id")?.removePrefix("models/") } } ?: emptyList()

    /** Passendes Modell, wenn das eingetragene nicht angeboten wird: kleine, aktuelle Chat-Modelle bevorzugt. */
    internal fun suggest(ids: List<String>, p: String): String? {
        val chat = ids.filterNot { Regex("embed|tts|whisper|audio|realtime|transcribe|image|dall|moderation|search|ocr|codestral|guard", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        val pref = when (p) {
            "openai" -> chat.filter { it.startsWith("gpt-") && it.endsWith("mini") }
            "gemini" -> chat.filter { it.startsWith("gemini-") && "flash" in it && "lite" !in it && "preview" !in it }
            "mistral" -> chat.filter { it.endsWith("-latest") && ("medium" in it || "small" in it) }
            else -> chat
        }
        return (pref.ifEmpty { chat }).maxWithOrNull(compareBy({ Regex("\\d+(\\.\\d+)?").find(it)?.value?.toDoubleOrNull() ?: 0.0 }, { it }))
    }

    /**
     * Prüft Schlüssel und Modell über die kostenlose Modellliste.
     * Ergebnis: Fehlertext (oder null) und ggf. ein besser passendes Modell.
     */
    suspend fun test(p: String, base: String, key: String, model: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val name = info(p)?.name ?: p
        if (base.isBlank() || !base.startsWith("https://") && !base.startsWith("http://")) return@withContext "Bitte eine Adresse eintragen, z. B. https://…/v1" to null
        val (code, text) = try { http(base.trimEnd('/') + "/models", key, null) } catch (e: Exception) { return@withContext null to null } // offline: speichern
        if (code >= 400) return@withContext errorText(code, text, name) to null
        val ids = runCatching { modelIds(text) }.getOrDefault(emptyList())
        if (ids.isEmpty() || model in ids) null to null else null to suggest(ids, p)
    }
}
