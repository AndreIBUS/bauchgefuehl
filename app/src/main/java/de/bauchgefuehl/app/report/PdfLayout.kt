package de.bauchgefuehl.app.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan

/**
 * Kleiner Seitensatz für den Arztbericht: Blöcke (Text, Tabellenzeilen, Kacheln, Grafiken) werden auf
 * A4-Seiten (595 × 842 pt) verteilt; Überschriften bleiben beim Folgeblock, Tabellenköpfe werden auf neuen Seiten wiederholt.
 */
object Pdf {
    const val W = 595f
    const val H = 842f
    const val M = 40f
    const val TOP = 40f
    const val BOTTOM = H - 46f

    val PLUM = Color.rgb(0x3E, 0x1F, 0x35)
    val APRICOT = Color.rgb(0xF0, 0x8A, 0x3C)
    val GOOD = Color.rgb(0x4E, 0x9A, 0x5B)
    val WARN = Color.rgb(0xE0, 0xA2, 0x1B)
    val BAD = Color.rgb(0xD0, 0x47, 0x3A)
    val GRAY = Color.rgb(0x6B, 0x63, 0x69)
    val LINE = Color.rgb(0xDD, 0xD5, 0xD9)
    val SOFT = Color.rgb(0xF6, 0xF1, 0xEE)
    val TEXT = Color.rgb(0x22, 0x1C, 0x20)

    /** Farbe aufgehellt (Anteil [f] der Farbe, Rest Weiß). */
    fun tint(c: Int, f: Float) = Color.rgb((255 - (255 - Color.red(c)) * f).toInt(), (255 - (255 - Color.green(c)) * f).toInt(), (255 - (255 - Color.blue(c)) * f).toInt())

    fun paint(size: Float, bold: Boolean = false, color: Int = TEXT) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val body = paint(9.5f)
    val small = paint(8f, color = GRAY)
    val bold = paint(9.5f, true)

    /** „**fett**“ im Text wird fett gesetzt. */
    fun rich(s: String): CharSequence {
        if (!s.contains("**")) return s
        val b = SpannableStringBuilder(); var bold = false
        s.split("**").forEach { part ->
            val start = b.length; b.append(part)
            if (bold && part.isNotEmpty()) b.setSpan(StyleSpan(Typeface.BOLD), start, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            bold = !bold
        }
        return b
    }

    fun layout(text: CharSequence, p: TextPaint, w: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt().coerceAtLeast(10)).setAlignment(align).setLineSpacing(1.5f, 1f).setIncludePad(false).build()

    fun drawLayout(c: Canvas, l: StaticLayout, x: Float, y: Float) { c.save(); c.translate(x, y); l.draw(c); c.restore() }
}

abstract class Block {
    open val keepWithNext = false
    /** Wird auf einer neuen Seite vor diesem Block wiederholt (Tabellenkopf). */
    open val repeatHeader: Block? = null
    abstract fun measure(w: Float): Float
    abstract fun draw(c: Canvas, x: Float, y: Float, w: Float)
}

class Gap(private val h: Float) : Block() {
    override fun measure(w: Float) = h
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {}
}

/** Erzwingt eine neue Seite. */
object PageBreak : Block() {
    override fun measure(w: Float) = 0f
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {}
}

class TextBlock(private val text: String, private val p: TextPaint = Pdf.body, private val before: Float = 0f, private val after: Float = 3f,
                private val bullet: String? = null, private val indent: Float = 0f) : Block() {
    private fun lay(w: Float) = Pdf.layout(Pdf.rich(text), p, w - indent - (if (bullet != null) 11f else 0f))
    override fun measure(w: Float) = before + lay(w).height + after
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        val tx = x + indent + if (bullet != null) 11f else 0f
        if (bullet != null) c.drawText(bullet, x + indent, y + before + p.textSize, Paint(p).apply { color = Pdf.APRICOT; isFakeBoldText = true })
        Pdf.drawLayout(c, lay(w), tx, y + before)
    }
}

class Heading(private val text: String, private val sub: String? = null) : Block() {
    private val p = Pdf.paint(13f, true, Pdf.PLUM)
    override val keepWithNext = true
    override fun measure(w: Float) = 14f + 17f + (sub?.let { Pdf.layout(it, Pdf.small, w).height + 2f } ?: 0f) + 6f
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        c.drawText(text, x, y + 14f + 13f, p)
        c.drawRect(x, y + 14f + 17f, x + w, y + 14f + 18.2f, Paint().apply { color = Pdf.APRICOT })
        sub?.let { Pdf.drawLayout(c, Pdf.layout(it, Pdf.small, w), x, y + 14f + 21f) }
    }
}

/** Farbiger Kasten mit Zeilen (z. B. Warnzeichen). */
class BoxBlock(private val title: String, private val lines: List<Pair<Int, String>>, private val accent: Int) : Block() {
    private val pad = 8f
    private fun lays(w: Float) = lines.map { Pdf.layout(Pdf.rich(it.second), Pdf.body, w - 2 * pad - 12f) }
    override fun measure(w: Float) = pad + 14f + lays(w).sumOf { (it.height + 3).toDouble() }.toFloat() + pad
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        val h = measure(w)
        val r = RectF(x, y, x + w, y + h)
        c.drawRoundRect(r, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pdf.tint(accent, 0.1f) })
        c.drawRect(x, y, x + 3.5f, y + h, Paint().apply { color = accent })
        c.drawText(title, x + pad + 2, y + pad + 10f, Pdf.paint(10f, true, accent))
        var yy = y + pad + 14f
        lays(w).forEachIndexed { i, l ->
            val dot = when (lines[i].first) { 2 -> Pdf.BAD; 1 -> Pdf.WARN; else -> Pdf.GOOD }
            c.drawCircle(x + pad + 5f, yy + 5.5f, 2.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dot })
            Pdf.drawLayout(c, l, x + pad + 12f, yy); yy += l.height + 3
        }
    }
}

/** Frage mit Kästchen und einer Linie für Notizen. */
class QuestionBlock(private val n: Int, private val text: String) : Block() {
    private fun lay(w: Float) = Pdf.layout("$n. $text", Pdf.paint(9.5f, true), w - 18f)
    override fun measure(w: Float) = lay(w).height + 22f
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pdf.PLUM; style = Paint.Style.STROKE; strokeWidth = 0.9f }
        c.drawRoundRect(RectF(x, y + 2f, x + 9f, y + 11f), 1.5f, 1.5f, box)
        val l = lay(w); Pdf.drawLayout(c, l, x + 16f, y + 1f)
        val ly = y + l.height + 16f
        c.drawLine(x + 16f, ly, x + w, ly, Paint().apply { color = Pdf.LINE; strokeWidth = 0.6f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f, 2f), 0f) })
    }
}

/** Kennzahlen als Kacheln (Wert groß, Beschriftung klein). */
class Tiles(private val tiles: List<Triple<String, String, Int?>>) : Block() {
    private val gap = 6f
    override fun measure(w: Float) = 46f + 6f
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        val tw = (w - gap * (tiles.size - 1)) / tiles.size
        tiles.forEachIndexed { i, (v, l, col) ->
            val tx = x + i * (tw + gap)
            c.drawRoundRect(RectF(tx, y, tx + tw, y + 46f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pdf.SOFT })
            c.drawText(v, tx + 7f, y + 21f, Pdf.paint(15f, true, col ?: Pdf.PLUM))
            Pdf.drawLayout(c, Pdf.layout(l, Pdf.paint(7.5f, color = Pdf.GRAY), tw - 12f), tx + 7f, y + 26f)
        }
    }
}

/** Tabellenzeile; [widths] als Anteile. Kopfzeilen fett auf Pflaumenfarbe. */
class Row(private val cells: List<String>, private val widths: List<Float>, private val header: Boolean = false,
          private val zebra: Boolean = false, private val colors: List<Int?> = emptyList(), override val repeatHeader: Block? = null) : Block() {
    private val padX = 4f; private val padY = 3f
    private fun p(i: Int) = if (header) Pdf.paint(8.5f, true, Color.WHITE) else Pdf.paint(8.8f, color = colors.getOrNull(i) ?: Pdf.TEXT)
    private fun lays(w: Float) = cells.mapIndexed { i, s -> Pdf.layout(Pdf.rich(s), p(i), w * widths[i] - 2 * padX) }
    override val keepWithNext get() = header
    override fun measure(w: Float) = lays(w).maxOf { it.height } + 2 * padY
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) {
        val h = measure(w)
        if (header) c.drawRect(x, y, x + w, y + h, Paint().apply { color = Pdf.PLUM })
        else if (zebra) c.drawRect(x, y, x + w, y + h, Paint().apply { color = Pdf.SOFT })
        var cx = x
        lays(w).forEachIndexed { i, l -> Pdf.drawLayout(c, l, cx + padX, y + padY); cx += w * widths[i] }
        if (!header) c.drawLine(x, y + h, x + w, y + h, Paint().apply { color = Pdf.LINE; strokeWidth = 0.5f })
    }
}

/** Grafik mit fester Höhe. */
class Chart(private val h: Float, private val drawFn: (Canvas, RectF) -> Unit) : Block() {
    override fun measure(w: Float) = h
    override fun draw(c: Canvas, x: Float, y: Float, w: Float) = drawFn(c, RectF(x, y, x + w, y + h))
}

/** Verteilt Blöcke auf Seiten und zeichnet sie samt Fußzeile. */
class PdfDoc(private val blocks: List<Block>, private val footer: String) {
    private val cw = Pdf.W - 2 * Pdf.M

    fun pages(): List<List<Pair<Block, Float>>> {
        val pages = mutableListOf<MutableList<Pair<Block, Float>>>(mutableListOf())
        var y = Pdf.TOP
        fun newPage() { pages += mutableListOf<Pair<Block, Float>>(); y = Pdf.TOP }
        var i = 0
        while (i < blocks.size) {
            val b = blocks[i]
            if (b === PageBreak) { if (pages.last().isNotEmpty()) newPage(); i++; continue }
            var h = b.measure(cw)
            // Überschrift/Tabellenkopf mit dem nächsten Block zusammenhalten
            var need = h
            var j = i
            while (blocks[j].keepWithNext && j + 1 < blocks.size) { j++; need += blocks[j].measure(cw) }
            if (y + need > Pdf.BOTTOM && pages.last().isNotEmpty()) {
                newPage()
                b.repeatHeader?.let { hb -> pages.last() += hb to y; y += hb.measure(cw) }
            }
            if (y + h > Pdf.BOTTOM && pages.last().isNotEmpty()) newPage()
            pages.last() += b to y
            y += h; i++
        }
        return pages.filter { it.isNotEmpty() }
    }

    fun render(begin: (Int) -> Canvas, end: (Int) -> Unit): Int {
        val ps = pages()
        ps.forEachIndexed { n, page ->
            val c = begin(n)
            c.drawColor(Color.WHITE)
            page.forEach { (b, y) -> b.draw(c, Pdf.M, y, cw) }
            val fp = Pdf.paint(7.5f, color = Pdf.GRAY)
            c.drawLine(Pdf.M, Pdf.H - 32f, Pdf.W - Pdf.M, Pdf.H - 32f, Paint().apply { color = Pdf.LINE; strokeWidth = 0.5f })
            c.drawText(footer, Pdf.M, Pdf.H - 21f, fp)
            val s = "Seite ${n + 1} von ${ps.size}"
            c.drawText(s, Pdf.W - Pdf.M - fp.measureText(s), Pdf.H - 21f, fp)
            end(n)
        }
        return ps.size
    }
}
