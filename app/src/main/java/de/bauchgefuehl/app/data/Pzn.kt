package de.bauchgefuehl.app.data

import android.net.Uri

/** Pharmazentralnummer: prüfen und aus Packungs-Codes lesen. */
object Pzn {
    /** Prüfziffer nach ABDA (Modulo 11). Akzeptiert PZN8 und alte PZN7. */
    fun valid(p: String): Boolean {
        val d = normalize(p) ?: return false
        val sum = (0..6).sumOf { (d[it] - '0') * (it + 1) } % 11
        return sum != 10 && sum == d[7] - '0'
    }

    /** 7 oder 8 Ziffern (auch mit „PZN“, „-“ oder Leerzeichen) → PZN8, sonst null. */
    fun normalize(p: String): String? {
        val d = p.replace(Regex("(?i)pzn|[\\s-]"), "")
        return when {
            Regex("\\d{8}").matches(d) -> d
            Regex("\\d{7}").matches(d) -> "0$d"
            else -> null
        }
    }

    /**
     * Liest die PZN aus dem Inhalt eines Packungs-Codes:
     * Code 39 („-12345678“), securPharm-Data-Matrix (PPN „9N11“ + PZN + 2 Prüfziffern
     * oder GS1 „01“ + NTIN 04150 + PZN) und EAN-13 mit Präfix 4150.
     */
    fun fromScan(raw: String): String? {
        val s = raw.trim()
        Regex("9N11(\\d{8})\\d{2}").find(s)?.let { return it.groupValues[1].takeIf(::valid) }
        Regex("(?:^|\\D|\u001d)01(04150|4150)?(\\d{8})\\d").find(s)?.takeIf { it.groupValues[1].isNotEmpty() }?.let { return it.groupValues[2].takeIf(::valid) }
        Regex("^0?4150(\\d{8})\\d$").find(s)?.let { return it.groupValues[1].takeIf(::valid) }
        return normalize(s.removePrefix("-"))?.takeIf(::valid)
    }

    /** Websuche nach der PZN (Fachinfo, Wirkstoff, Hilfsstoffe). */
    fun searchUri(p: String, leaflet: Boolean = false): Uri =
        Uri.parse("https://www.google.com/search?q=" + Uri.encode("PZN $p" + if (leaflet) " Beipackzettel" else " Wirkstoff"))
}
