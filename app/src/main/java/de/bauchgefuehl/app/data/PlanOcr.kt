package de.bauchgefuehl.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.tasks.await

/**
 * Namen der Medikamente vom gedruckten Medikationsplan lesen. Im Code steht bei Fertigarzneimitteln nur die PZN;
 * die Tabelle auf dem Papier hat die Spalten „Wirkstoff“, „Handelsname“, „Stärke“, … – deren Text wird per
 * Texterkennung gelesen und Zeile für Zeile den Einträgen aus dem Code zugeordnet.
 */
object PlanOcr {
    data class Box(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val cy get() = (top + bottom) / 2
        val h get() = bottom - top
    }

    suspend fun boxes(c: Context, uri: Uri): List<Box> {
        val img = com.google.mlkit.vision.common.InputImage.fromFilePath(c, uri)
        val r: com.google.mlkit.vision.text.Text = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS).process(img).await()
        return r.textBlocks.flatMap { b -> b.lines }.mapNotNull { l -> l.boundingBox?.let { Box(l.text.trim(), it.left, it.top, it.right, it.bottom) } }
    }

    private fun grund(m: PlanMed) = Regex("Grund: ([^·]+)").find(m.note)?.groupValues?.get(1)?.trim().orEmpty()

    /** Vorgeschlagener Name je Eintrag (null = nichts Sicheres gefunden). */
    fun names(boxes: List<Box>, meds: List<PlanMed>): List<String?> {
        val none = meds.map { null }
        fun head(w: String) = boxes.filter { it.text.contains(w, true) }.minByOrNull { it.top }
        val hName = head("Handelsname") ?: return none
        val hWirk = head("Wirkstoff")
        val hStark = boxes.filter { it.text.contains("Stärke", true) && kotlin.math.abs(it.cy - hName.cy) < hName.h * 2 }.minByOrNull { it.left }
        val nameL = hName.left - hName.h; val nameR = hStark?.left ?: (hName.right + (hName.right - hName.left))
        val wirkL = hWirk?.let { it.left - it.h } ?: Int.MIN_VALUE
        val below = boxes.filter { it.top > hName.bottom }
        // Zeile = Text im Namens- oder Wirkstoffbereich, zu dem es rechts davon (Stärke, Dosierung, Grund …) Text auf gleicher Höhe gibt
        fun rightOf(b: Box) = below.any { o -> o.left >= nameR - 4 && kotlin.math.abs(o.cy - b.cy) < maxOf(b.h, o.h) }
        val cells = below.filter { it.left >= wirkL && it.left < nameR && it.right <= nameR + hName.h * 2 }
        val rowsRaw = cells.filter(::rightOf).sortedBy { it.top }
        // Zeilen bündeln (Wirkstoff und Handelsname stehen nebeneinander)
        val rows = mutableListOf<MutableList<Box>>()
        for (b in rowsRaw) {
            val r = rows.lastOrNull()
            if (r != null && kotlin.math.abs(r.first().cy - b.cy) < b.h * 0.7) r += b else rows += mutableListOf(b)
        }
        fun nameOf(r: List<Box>): String? {
            val hn = r.filter { it.left >= nameL }.sortedBy { it.left }.joinToString(" ") { it.text }.trim()
            val wk = r.filter { it.left < nameL }.sortedBy { it.left }.joinToString(" ") { it.text }.trim()
            return hn.ifBlank { wk }.takeIf { it.length >= 2 }
        }
        // Erst über den Grund (steht im Code und auf dem Papier), sonst der Reihe nach
        val out = MutableList<String?>(meds.size) { null }
        val used = mutableSetOf<Int>()
        meds.forEachIndexed { i, m ->
            val g = grund(m).takeIf { it.length >= 3 } ?: return@forEachIndexed
            val gb = below.filter { it.left >= nameR && it.text.contains(g, true) }
            val ri = rows.indices.firstOrNull { ri -> ri !in used && gb.any { kotlin.math.abs(it.cy - rows[ri].first().cy) < rows[ri].first().h } }
            if (ri != null) { out[i] = nameOf(rows[ri]); used += ri }
        }
        if (rows.size == meds.size) meds.indices.forEach { i -> if (out[i] == null && i !in used) out[i] = nameOf(rows[i]) }
        else {
            val free = rows.indices.filter { it !in used }.iterator()
            meds.indices.filter { out[it] == null }.forEach { i -> if (free.hasNext()) out[i] = nameOf(rows[free.next()]) }
        }
        return out
    }
}
