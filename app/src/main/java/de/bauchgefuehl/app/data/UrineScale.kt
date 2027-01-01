package de.bauchgefuehl.app.data

/** Urinfarbskala (angelehnt an die übliche 8-stufige Farbtafel): 1–3 gut getrunken, 4–5 etwas mehr trinken, 6–8 deutlich zu wenig. */
object UrineScale {
    val COLORS = listOf(0xFFF8F6D8, 0xFFF6F0A8, 0xFFF2E67A, 0xFFEDD24E, 0xFFE3BA2F, 0xFFD39E22, 0xFFB9801A, 0xFF8E5A14)
    fun label(c: Int) = when (c) { in 1..3 -> "hell – gut getrunken"; in 4..5 -> "gelb – etwas mehr trinken"; else -> "dunkel – deutlich mehr trinken" }
    const val AMOUNTS = "wenig,normal,viel"
    /** Zusätzliche Angaben. Die mit „m“ nur bei Männern (oder ohne Angabe im Profil). */
    val FLAGS = linkedMapOf(
        "trueb" to "trüb", "blut" to "rötlich/Blut", "verlust_husten" to "Urin verloren bei Husten/Niesen/Heben",
        "verlust_drang" to "Urin verloren, Toilette nicht erreicht", "blasenschmerz" to "Schmerz bei voller Blase",
        "schwach" to "Strahl schwach", "rest" to "nicht ganz leer", "nachtropf" to "Nachtröpfeln",
    )
    val MEN_ONLY = setOf("schwach", "nachtropf")
    fun flagsFor(sex: String) = FLAGS.filterKeys { sex != "w" || it !in MEN_ONLY }
    /** Hinweis nach dem Speichern, wenn etwas ärztlich abgeklärt werden sollte. */
    fun warning(u: de.bauchgefuehl.app.data.Urine): String? = when {
        "blut" in u.flags -> "Rötlicher Urin oder Blut bitte bald ärztlich abklären lassen (rote Bete, Rhabarber oder Medikamente können ihn auch färben)."
        u.burn -> "Brennen oder Schmerzen beim Wasserlassen bitte ärztlich abklären lassen (z. B. Blasenentzündung), vor allem mit Fieber oder Blut im Urin."
        (u.color ?: 0) >= 8 -> "Sehr dunkler, bräunlicher Urin trotz ausreichendem Trinken sollte ärztlich abgeklärt werden."
        else -> null
    }
}
