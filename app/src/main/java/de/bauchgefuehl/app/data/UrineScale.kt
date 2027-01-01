package de.bauchgefuehl.app.data

/** Urinfarbskala (angelehnt an die übliche 8-stufige Farbtafel): 1–3 gut getrunken, 4–5 etwas mehr trinken, 6–8 deutlich zu wenig. */
object UrineScale {
    val COLORS = listOf(0xFFF8F6D8, 0xFFF6F0A8, 0xFFF2E67A, 0xFFEDD24E, 0xFFE3BA2F, 0xFFD39E22, 0xFFB9801A, 0xFF8E5A14)
    fun label(c: Int) = when (c) { in 1..3 -> "hell – gut getrunken"; in 4..5 -> "gelb – etwas mehr trinken"; else -> "dunkel – deutlich mehr trinken" }
    const val AMOUNTS = "wenig,normal,viel"
    /** Hinweis nach dem Speichern, wenn etwas ärztlich abgeklärt werden sollte. */
    fun warning(u: de.bauchgefuehl.app.data.Urine): String? = when {
        u.burn -> "Brennen oder Schmerzen beim Wasserlassen bitte ärztlich abklären lassen (z. B. Blasenentzündung), vor allem mit Fieber oder Blut im Urin."
        (u.color ?: 0) >= 8 -> "Sehr dunkler, bräunlicher Urin trotz ausreichendem Trinken sollte ärztlich abgeklärt werden."
        else -> null
    }
}
