package de.bauchgefuehl.app.data

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Eingabe-Protokoll: hält fest, woher Lebensmittel und Medikamente kamen (Barcode, Suche, Foto, KI, Plan)
 * und welche Werte und Auslöser die App daraus gemacht hat. Bleibt auf dem Gerät, bis man es selbst teilt.
 */
object InputLog {
    private const val MAX_BYTES = 400_000
    private var file: File? = null
    @Volatile var enabled = true
    private val TIME = DateTimeFormatter.ofPattern("dd.MM. HH:mm:ss").withZone(ZoneId.systemDefault())

    fun init(c: Context) {
        file = File(c.filesDir, "eingabe-protokoll.txt")
        enabled = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("input_log", true)
    }

    fun setEnabled(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("input_log", on).apply()
    }

    /** Ein Eintrag: Überschrift und beliebig viele Zeilen. */
    @Synchronized fun add(title: String, vararg lines: String?) {
        val f = file ?: return
        if (!enabled) return
        runCatching {
            val text = buildString {
                append("[").append(TIME.format(Instant.now())).append("] ").append(title).append('\n')
                lines.filterNotNull().filter { it.isNotBlank() }.forEach { append("  ").append(it.replace("\n", "\n  ")).append('\n') }
            }
            f.appendText(text)
            if (f.length() > MAX_BYTES) {
                val t = f.readText()
                f.writeText(t.substring(t.indexOf('\n', t.length - MAX_BYTES / 2) + 1))
            }
        }
    }

    fun read(): String = runCatching { file?.readText() }.getOrNull().orEmpty()
    fun clear() { runCatching { file?.delete() } }
    fun size(): Int = read().lines().count { it.startsWith("[") }

    private fun n(v: Double?) = v?.let { if (it == it.roundToInt().toDouble()) it.roundToInt().toString() else "%.1f".format(java.util.Locale.GERMANY, it) } ?: "?"

    /** Kurzform eines Lebensmittels: Menge und Werte pro 100 g. */
    fun item(i: Item) = "${i.name}: ${n(i.g)} g · pro 100 g: ${n(i.kcal100)} kcal, F ${n(i.fat100)}, KH ${n(i.carb100)}, Zucker ${n(i.sugar100)}, E ${n(i.protein100)}" +
        (if (i.sweet.isNotEmpty()) " · Süßungsmittel: ${i.sweet.joinToString(", ")}" else "")

    /** Woher die Auslöser und Schätzungen (Alkohol, Koffein, Süßstoff) eines Textes kommen. */
    fun reasons(text: String?): String? = K.tagReasons(text).takeIf { it.isNotEmpty() }
        ?.entries?.joinToString("; ", "Auslöser: ") { (k, v) -> "${K.TAGS[k] ?: k} wegen „…$v…“" }

    fun meal(m: Meal, intake: de.bauchgefuehl.app.logic.Intake.Day) {
        add("Mahlzeit gespeichert: ${m.meal}${if (m.ean.isNotBlank()) " · EAN ${m.ean}" else ""}",
            *m.items.map { "• " + item(it) + (de.bauchgefuehl.app.logic.Intake.alcohol(it)?.takeIf { a -> a.second > 0 }?.let { a -> " · Alkohol ca. ${n(a.second)} g (${a.first.label}, aus dem Namen)" } ?: "") +
                (if (de.bauchgefuehl.app.logic.Intake.caffeine(it) > 0) " · Koffein ca. ${n(de.bauchgefuehl.app.logic.Intake.caffeine(it))} mg" else "") }.toTypedArray(),
            "Auslöser gesetzt: " + m.tags.joinToString(", ") { K.TAGS[it] ?: it }.ifEmpty { "keine" },
            m.note.takeIf { it.isNotBlank() }?.let { "Notiz: $it" },
            "Tag gesamt: Alkohol ${n(intake.alcoholG)} g, Koffein ${n(intake.caffeineMg)} mg" + (if (intake.sweetener.isNotEmpty()) ", Süßstoff: ${intake.sweetener.joinToString(", ")}" else ""))
    }

    fun product(how: String, p: OpenFoodFacts.Product) = add("$how: Open Food Facts ${p.code}",
        "Produkt: ${p.name}" + listOf(p.brand, p.store).filter { it.isNotBlank() }.joinToString(" · ", " (", ")").takeIf { p.brand.isNotBlank() || p.store.isNotBlank() }.orEmpty(),
        "pro 100 g: ${n(p.kcal100)} kcal, F ${n(p.fat100)}, KH ${n(p.carb100)}, Zucker ${n(p.sugar100)}, E ${n(p.protein100)} · Portion ${n(p.portion)} g",
        p.warning?.let { "⚠ $it" },
        "Zutaten: ${p.ingredients.ifBlank { "(keine in der Datenbank)" }}",
        reasons(p.ingredients),
        K.sweetenersIn(p.ingredients).takeIf { it.isNotEmpty() }?.let { "Süßungsmittel laut Zutaten: ${it.joinToString(", ")}" })
}
