package de.bauchgefuehl.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** Liest Verpackungen kostenlos direkt auf dem Gerät (ohne KI, ohne Internet nach dem ersten Laden des Modells). */
object LabelReader {
    data class Label(val text: String, val tags: List<String>, val kcal100: Double?, val fat100: Double?, val ingredients: String?,
                     val carb100: Double? = null, val sugar100: Double? = null, val protein100: Double? = null,
                     val sweet: List<String> = emptyList(), val polyol100: Double? = null)

    suspend fun read(c: Context, uri: Uri): Label {
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromFilePath(c, uri)).await().text
        return parse(text)
    }

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull()

    fun parse(raw: String): Label {
        val t = raw.replace('\n', ' ').replace(Regex("\\s+"), " ")
        val ingr = Regex("(?i)zutaten\\s*:?\\s*(.{10,600}?)(?:\\.\\s|kann spuren|nährwert|durchschnittlich|mindestens haltbar|$)").find(t)?.groupValues?.get(1)?.trim()
        val kcal = Regex("(?i)(\\d{1,4}(?:[,.]\\d)?)\\s*kcal").find(t)?.groupValues?.get(1)?.let(::num)?.takeIf { it in 0.0..950.0 }
        val fat = Regex("(?i)\\bfett\\s*:?\\s*(<\\s*)?(\\d{1,3}(?:[,.]\\d{1,2})?)\\s*g").find(t)?.groupValues?.get(2)?.let(::num)?.takeIf { it in 0.0..100.0 }
        fun g(label: String) = Regex("(?i)$label\\s*:?\\s*(<\\s*)?(\\d{1,3}(?:[,.]\\d{1,2})?)\\s*g").find(t)?.groupValues?.get(2)?.let(::num)?.takeIf { it in 0.0..100.0 }
        return Label(raw, K.tagsFromText(ingr ?: t), kcal, fat, ingr,
            g("kohlenhydrate"), g("(?:davon\\s+)?zucker"), g("(?:eiwei(?:ß|ss)|protein)"), K.sweetenersIn(ingr ?: t), g("(?:davon\\s+)?(?:mehrwertige\\s+alkohole|polyole)"))
    }
}
