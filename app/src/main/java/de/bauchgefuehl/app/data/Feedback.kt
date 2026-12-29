package de.bauchgefuehl.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Feedback & Wünsche: kleiner Chat mit dem Entwickler über dessen eigenen Server.
 * Gesendet wird nur, was man selbst abschickt (Text, Art, App-Version, auf Wunsch das Handymodell).
 * Statt eines Kontos gibt es einen zufälligen Schlüssel, der nur auf diesem Handy liegt.
 */
object Feedback {
    const val HOST = "bauchgefuehl.speedy-pics.de"
    private const val API = "https://$HOST/api.php"
    val KINDS = linkedMapOf("wunsch" to "Wunsch", "fehler" to "Fehler", "frage" to "Frage", "lob" to "Lob")

    data class Msg(val ts: Long, val admin: Boolean, val kind: String, val body: String, val images: List<Int> = emptyList())
    const val MAX_IMAGES = 3

    private fun sp(c: Context) = c.getSharedPreferences("feedback", Context.MODE_PRIVATE)
    fun hasKey(c: Context) = sp(c).getString("key", null) != null
    private fun key(c: Context): String = sp(c).getString("key", null) ?: ByteArray(32).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }.also { sp(c).edit().putString("key", it).apply() }

    private fun call(c: Context?, a: String, body: JSONObject? = null): JSONObject {
        val con = URL("$API?a=$a").openConnection() as HttpURLConnection
        con.connectTimeout = 10000; con.readTimeout = 15000
        con.setRequestProperty("User-Agent", "Bauchgefuehl-Android")
        if (c != null) con.setRequestProperty("X-Key", key(c))
        if (body != null) {
            con.requestMethod = "POST"; con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = con.responseCode
        val txt = (if (code < 400) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        val j = runCatching { JSONObject(txt) }.getOrElse { JSONObject() }
        if (code == 429) error("Du hast gerade viele Nachrichten geschrieben – bitte später noch einmal.")
        if (code >= 400) error("Senden hat nicht geklappt (Fehler $code).")
        return j
    }

    /** Ist der Server erreichbar? (Dann zeigt die App den Bereich.) */
    suspend fun online(): Boolean = withContext(Dispatchers.IO) { runCatching { call(null, "ping").optBoolean("ok") }.getOrDefault(false) }

    suspend fun send(c: Context, kind: String, text: String, version: String, device: String?, images: List<ByteArray> = emptyList()): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call(c, "send", JSONObject().put("kind", kind).put("text", text).put("version", version).put("device", device ?: "")
                .put("images", JSONArray(images.take(MAX_IMAGES).map { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) })))
            Unit
        }
    }

    /** Verlauf vom Server; bei Fehler der zuletzt geladene. */
    suspend fun thread(c: Context): List<Msg> = withContext(Dispatchers.IO) {
        if (!hasKey(c)) return@withContext emptyList()
        runCatching { call(c, "thread").optJSONArray("messages") ?: JSONArray() }
            .onSuccess { sp(c).edit().putString("cache", it.toString()).apply() }
            .getOrElse { runCatching { JSONArray(sp(c).getString("cache", "[]")) }.getOrDefault(JSONArray()) }
            .let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { o -> Msg(o.optLong("ts") * 1000, o.optString("sender") == "admin", o.optString("kind"), o.optString("body"),
                (o.optJSONArray("images") ?: JSONArray()).let { a -> (0 until a.length()).map { a.optInt(it) } }) } }
    }

    /** Bild einer Nachricht laden (nur aus der eigenen Unterhaltung); einmal geladen bleibt es im Cache. */
    suspend fun image(c: Context, id: Int): ByteArray? = withContext(Dispatchers.IO) {
        val f = java.io.File(c.cacheDir, "feedback/$id")
        if (f.isFile) return@withContext f.readBytes()
        runCatching {
            val con = URL("$API?a=img&id=$id").openConnection() as HttpURLConnection
            con.connectTimeout = 10000; con.readTimeout = 20000
            con.setRequestProperty("User-Agent", "Bauchgefuehl-Android"); con.setRequestProperty("X-Key", key(c))
            if (con.responseCode != 200) error("img")
            con.inputStream.use { it.readBytes() }.also { f.parentFile?.mkdirs(); f.writeBytes(it) }
        }.getOrNull()
    }

    /** Ausgewähltes Bild verkleinern (längste Seite 1280 px, JPEG): schnell zu senden, kaum Datenvolumen. */
    suspend fun prepare(c: Context, uri: android.net.Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val src = android.graphics.ImageDecoder.createSource(c.contentResolver, uri)
            val bmp = android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val s = info.size; val f = minOf(1f, 1280f / maxOf(s.width, s.height))
                d.setTargetSize(maxOf(1, (s.width * f).toInt()), maxOf(1, (s.height * f).toInt()))
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
            java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        }.getOrNull()
    }

    /** Antworten des Entwicklers, die noch nicht gelesen wurden. */
    fun unread(c: Context, msgs: List<Msg>): Int { val seen = sp(c).getLong("seen", 0); return msgs.count { it.admin && it.ts > seen } }
    fun markRead(c: Context, msgs: List<Msg>) {
        msgs.filter { it.admin }.maxOfOrNull { it.ts }?.let { sp(c).edit().putLong("seen", it).putLong("notified", maxOf(it, sp(c).getLong("notified", 0))).apply() }
        runCatching { de.bauchgefuehl.app.FeedbackCheck.cancelNotification(c) }
    }
}
