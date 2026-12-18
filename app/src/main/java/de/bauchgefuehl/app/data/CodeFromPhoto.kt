package de.bauchgefuehl.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Liest große, dichte 2D-Codes (z. B. den Data-Matrix-Code des Medikationsplans) aus einem Foto.
 * Die Live-Kamera von Google erkennt solche Codes oft nicht; ein scharfes Foto in voller Auflösung klappt besser.
 */
object CodeFromPhoto {
    private val HINTS = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.DATA_MATRIX, BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "ISO-8859-1",
    )

    /** Text eines erkannten Codes; der Medikationsplan ist ISO-8859-1-kodiert, dann fehlt rawValue manchmal. */
    fun text(b: com.google.mlkit.vision.barcode.common.Barcode): String? {
        val v = b.rawValue
        val bytes = b.rawBytes
        val latin = bytes?.let { String(it, Charsets.ISO_8859_1) }
        return when {
            v != null && v.contains("<MP") -> v
            latin != null && latin.contains("<MP") -> latin
            else -> v ?: latin
        }
    }

    /** Ergebnis mit Angaben für das Eingabe-Protokoll. */
    data class Result(val text: String?, val log: List<String>)

    suspend fun readLogged(c: Context, uri: Uri): Result {
        val log = mutableListOf<String>()
        // 1. ML Kit auf dem Standbild (findet Codes auch schräg und mit Umgebung gut)
        val ml = runCatching {
            val img = com.google.mlkit.vision.common.InputImage.fromFilePath(c, uri)
            log += "Foto: ${img.width} × ${img.height}"
            val opts = com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_DATA_MATRIX, com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
            val found: List<com.google.mlkit.vision.barcode.common.Barcode> = com.google.mlkit.vision.barcode.BarcodeScanning.getClient(opts).process(img).await()
            log += "ML Kit: ${found.size} Code(s)" + found.joinToString("") { " [Format ${it.format}, Text ${it.rawValue?.length ?: "–"} Zeichen, Bytes ${it.rawBytes?.size ?: "–"}]" }
            found.firstNotNullOfOrNull { text(it) }
        }.onFailure { log += "ML Kit Fehler: ${it.message}" }.getOrNull()
        if (ml != null) return Result(ml, log)
        // 2. ZXing in verschiedenen Größen, Drehungen und Ausschnitten
        val z = runCatching { read(c, uri) }.onFailure { log += "ZXing Fehler: ${it.message}" }.getOrNull()
        log += if (z != null) "ZXing: gefunden" else "ZXing: nichts gefunden"
        return Result(z, log)
    }

    suspend fun read(c: Context, uri: Uri): String? = withContext(Dispatchers.Default) {
        val full = load(c, uri) ?: return@withContext null
        // Verschiedene Größen und Drehungen probieren; ZXing findet Codes am besten, wenn sie nicht zu klein und nicht riesig sind.
        for (maxSide in listOf(2000, 1400, 3000, 1000)) {
            val b = scale(full, maxSide)
            for (deg in listOf(0, 90, 180, 270)) {
                val r = if (deg == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
                decode(r)?.let { return@withContext it }
            }
        }
        // Ausschnitte: Der Code sitzt oben rechts auf dem Plan, auf Fotos oft irgendwo – Mitte und Viertel probieren
        val b = scale(full, 3000)
        val w = b.width; val h = b.height
        val crops = listOf(Triple(0.2f, 0.2f, 0.6f), Triple(0f, 0f, 0.6f), Triple(0.4f, 0f, 0.6f), Triple(0f, 0.4f, 0.6f), Triple(0.4f, 0.4f, 0.6f), Triple(0.5f, 0f, 0.5f))
        for ((fx, fy, fs) in crops) {
            val cw = (w * fs).toInt(); val ch = (h * fs).toInt()
            val cr = Bitmap.createBitmap(b, (w * fx).toInt().coerceAtMost(w - cw), (h * fy).toInt().coerceAtMost(h - ch), cw, ch)
            decode(scale(cr, 1600))?.let { return@withContext it }
        }
        null
    }

    fun decode(b: Bitmap): String? {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val src = RGBLuminanceSource(b.width, b.height, px)
        for (bin in listOf(HybridBinarizer(src), GlobalHistogramBinarizer(src), HybridBinarizer(src.invert()))) {
            runCatching { return MultiFormatReader().decode(BinaryBitmap(bin), HINTS).text }
        }
        return null
    }

    private fun load(c: Context, uri: Uri): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 3000) sample *= 2
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        // Kamera-Ausrichtung (EXIF) berücksichtigen
        val rot = runCatching {
            c.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90; android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
        return if (rot == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
    }

    private fun scale(b: Bitmap, maxSide: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= maxSide) return b
        val f = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
    }
}
