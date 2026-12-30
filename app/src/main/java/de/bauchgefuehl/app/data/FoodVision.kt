package de.bauchgefuehl.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.common.model.LocalModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.custom.CustomImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Offline-Fotoerkennung: ein Bildklassifikator (Google AIY Food V1, 2023 Gerichte, Apache 2.0)
 * läuft direkt auf dem Handy. Das Modell (21 MB) wird einmalig aus dem App-Repository geladen,
 * danach braucht die Erkennung kein Internet. Die Laufzeit kommt aus den Google-Play-Diensten (hält die APK klein). Das Foto verlässt das Gerät nicht.
 */
object FoodVision {
    const val URL = "https://raw.githubusercontent.com/AndreIBUS/bauchgefuehl/main/models/aiy_food_v1.tflite"
    const val SIZE = 21_151_551L
    const val SHA256 = "03dd6d9129501f97be00775d9e17b5d9ad13be730149352adb8f4ca953b7a650"
    const val MB = 21

    fun file(c: Context) = File(c.filesDir, "models/aiy_food_v1.tflite")
    fun ready(c: Context) = file(c).length() == SIZE
    fun delete(c: Context) { file(c).delete() }

    /** Lädt das Modell, prüft die Prüfsumme und legt es ab. [progress] 0..1. */
    suspend fun download(c: Context, progress: (Float) -> Unit = {}) = withContext(Dispatchers.IO) {
        val target = file(c).apply { parentFile?.mkdirs() }
        val part = File(target.path + ".part")
        val con = (URL(URL).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000; setRequestProperty("User-Agent", "Bauchgefuehl-Android") }
        try {
            if (con.responseCode != 200) error("Download fehlgeschlagen (HTTP ${con.responseCode}).")
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L
            con.inputStream.use { inp -> part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n); md.update(buf, 0, n); done += n
                    progress((done.toFloat() / SIZE).coerceAtMost(1f))
                }
            } }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (done != SIZE || hex != SHA256) { part.delete(); error("Die geladene Datei ist unvollständig. Bitte noch einmal versuchen.") }
            if (!part.renameTo(target)) { part.delete(); error("Modell konnte nicht gespeichert werden.") }
        } finally { con.disconnect(); if (part.exists() && !target.exists()) part.delete() }
    }

    private var labels: List<String>? = null
    private fun labels(c: Context) = labels ?: c.assets.open("vision/food_labels.txt").bufferedReader().readLines().also { labels = it }

    /** Erkennt Gerichte auf dem Foto: (englischer Name, Sicherheit 0–1), beste zuerst. */
    suspend fun classify(c: Context, uri: Uri): List<Pair<String, Float>> {
        check(ready(c)) { "Offline-Erkennung ist noch nicht eingerichtet." }
        val model = LocalModel.Builder().setAbsoluteFilePath(file(c).absolutePath).build()
        val opts = CustomImageLabelerOptions.Builder(model).setConfidenceThreshold(0.03f).setMaxResultCount(10).build()
        val labeler = ImageLabeling.getClient(opts)
        try {
            val img = withContext(Dispatchers.IO) { InputImage.fromFilePath(c, uri) }
            val names = labels(c)
            val res = try { labeler.process(img).await() } catch (e: com.google.mlkit.common.MlKitException) {
                if (e.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE)
                    error("Die Google-Play-Dienste richten die Bilderkennung gerade ein. Bitte in einer Minute noch einmal versuchen.")
                throw e
            }
            return res.map { l -> (l.text.ifBlank { names.getOrNull(l.index) ?: "" }) to l.confidence }
                .filter { it.first.isNotBlank() && it.first != "__background__" }
        } finally { labeler.close() }
    }

    /** Ausschnitte für einen Teller: ganzes Bild, 3×3 Raster (halbe Größe) und 2×2 (70 %). */
    fun crops(w: Int, h: Int): List<android.graphics.Rect> {
        val s = minOf(w, h); val out = mutableListOf(android.graphics.Rect(0, 0, w, h))
        listOf(0.5 to 3, 0.7 to 2).forEach { (f, n) -> val c = (s * f).toInt()
            for (yi in 0 until n) for (xi in 0 until n) { val x = (w - c) * xi / (n - 1); val y = (h - c) * yi / (n - 1); out += android.graphics.Rect(x, y, x + c, y + c) } }
        return out
    }

    /** Erkennt alle Teile auf dem Teller über mehrere Bildausschnitte. */
    suspend fun suggest(c: Context, uri: Uri): List<FoodMap.Suggestion> {
        check(ready(c)) { "Offline-Erkennung ist noch nicht eingerichtet." }
        val bmp = withContext(Dispatchers.IO) {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
                val m = maxOf(info.size.width, info.size.height); if (m > 1024) d.setTargetSampleSize(m / 1024)
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
        }
        val model = LocalModel.Builder().setAbsoluteFilePath(file(c).absolutePath).build()
        val labeler = ImageLabeling.getClient(CustomImageLabelerOptions.Builder(model).setConfidenceThreshold(0.03f).setMaxResultCount(5).build())
        val names = labels(c)
        try {
            val res = crops(bmp.width, bmp.height).map { r ->
                val part = android.graphics.Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height())
                val l = try { labeler.process(InputImage.fromBitmap(part, 0)).await() } catch (e: com.google.mlkit.common.MlKitException) {
                    if (e.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE)
                        error("Die Google-Play-Dienste richten die Bilderkennung gerade ein. Bitte in einer Minute noch einmal versuchen.")
                    throw e
                }
                l.map { (it.text.ifBlank { names.getOrNull(it.index) ?: "" }) to it.confidence }
            }
            return FoodMap.suggestCrops(res)
        } finally { labeler.close() }
    }
}
