package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.Menses
import de.bauchgefuehl.app.data.Mood
import de.bauchgefuehl.app.data.Profile
import de.bauchgefuehl.app.data.Urine
import de.bauchgefuehl.app.data.Entry
import java.time.LocalDate
import java.time.ZoneId

/**
 * Auffälligkeiten beim Wasserlassen: Muster, die ärztlich angesprochen werden sollten. Keine Diagnose –
 * die Texte sagen „kann passen zu“. Bewertet werden die letzten 30 Tage (wiederkehrende Infekte: 6 Monate).
 */
object UrineCheck {
    /** [level] 2 = bald abklären, 1 = ansprechen. */
    data class Finding(val key: String, val level: Int, val title: String, val text: String)

    private fun Long.day(): LocalDate = java.time.Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

    fun findings(entries: List<Entry>, p: Profile, today: LocalDate = LocalDate.now()): List<Finding> {
        val all = entries.filterIsInstance<Urine>()
        if (all.isEmpty()) return emptyList()
        val from = today.minusDays(29)
        val u = all.filter { it.ts.day() >= from }
        val out = mutableListOf<Finding>()
        val byDay = u.groupBy { it.ts.day() }
        fun days(f: (Urine) -> Boolean) = byDay.count { (_, l) -> l.any(f) }
        val fever = entries.filterIsInstance<Mood>().filter { (it.temp ?: 0.0) >= 38.0 }.map { it.ts.day() }.toSet()
        val age = p.born?.let { today.year - it }
        val man = p.sex == "m"; val woman = p.sex == "w"

        // Warnzeichen
        val blood = u.filter { "blut" in it.flags }
        if (blood.isNotEmpty()) out += Finding("blut", 2, "Rötlicher Urin / Blut",
            "An ${blood.map { it.ts.day() }.distinct().size} Tag(en) eingetragen. Blut im Urin sollte immer ärztlich abgeklärt werden – auch wenn es nur einmal war und nicht weh tut.")
        val burnDays = byDay.filterValues { l -> l.any { it.burn } }.keys
        val burnFever = burnDays.filter { d -> (-1L..2L).any { d.plusDays(it) in fever } }
        if (burnFever.isNotEmpty()) out += Finding("fieber", 2, "Brennen mit Fieber",
            "Brennen beim Wasserlassen und Fieber (ab 38 °C) kurz nacheinander kann auf eine Entzündung hindeuten, die bis zu den Nieren aufsteigt. Bitte am selben Tag ärztlich abklären, vor allem bei Flankenschmerzen.")
        if (u.count { (it.color ?: 0) >= 8 } >= 2) out += Finding("braun", 2, "Sehr dunkler, bräunlicher Urin",
            "Mehrmals Farbstufe 8. Wenn er trotz reichlich Trinken so bleibt, bitte ärztlich abklären lassen.")

        // Harnwegsinfekt (letzte 14 Tage)
        val recent = burnDays.filter { it >= today.minusDays(13) }
        if (recent.isNotEmpty() && burnFever.isEmpty()) {
            val extra = byDay.filterKeys { it in recent }.values.flatten().let { l -> l.any { "trueb" in it.flags || (it.urgency ?: 0) >= 7 } || l.size > 8 }
            out += Finding("hwi", if (extra || recent.size >= 2) 2 else 1, "Kann zu einem Harnwegsinfekt passen",
                "Brennen an ${recent.size} Tag(en)" + (if (extra) ", dazu häufiger oder starker Drang bzw. trüber Urin" else "") +
                ". Das passt oft zu einer Blasenentzündung. Viel trinken; bessert es sich nicht in 1–2 Tagen, bei Blut, Fieber oder Schwangerschaft bitte ärztlich abklären.")
        }
        // Wiederkehrende Infekte (6 Monate): Brennen-Episoden mit mindestens 14 Tagen Abstand
        val episodes = all.filter { it.burn && it.ts.day() >= today.minusMonths(6) }.map { it.ts.day() }.distinct().sorted()
            .fold(mutableListOf<LocalDate>()) { acc, d -> if (acc.isEmpty() || d.isAfter(acc.last().plusDays(13))) acc += d; acc }
        if (episodes.size >= 2) out += Finding("hwi_wieder", 1, "Wiederkehrende Beschwerden wie bei Blasenentzündung",
            "${episodes.size} Phasen mit Brennen in 6 Monaten." + (if (woman) " Bei Frauen sind wiederkehrende Harnwegsinfekte häufig (kurze Harnröhre, Wechseljahre, Geschlechtsverkehr). " else " ") +
            "Das lohnt eine ärztliche Abklärung – es gibt gute Möglichkeiten zur Vorbeugung.")

        // Reizblase: über längere Zeit häufig oder mit starkem Drang, ohne Brennen
        val urgent = byDay.count { (d, l) -> d !in burnDays && (l.size > 8 || l.any { (it.urgency ?: 0) >= 7 }) }
        if (byDay.size >= 7 && urgent >= 7) out += Finding("reizblase", 1, "Kann zu einer Reizblase passen",
            "An $urgent von ${byDay.size} Tagen mehr als 8-mal oder mit starkem Drang (ab 7/10), ohne Brennen. Bei Reizdarm ist eine empfindliche Blase nicht selten. Ärztlich ansprechen – Blasen- und Beckenbodentraining, weniger Kaffee und Alkohol können helfen.")

        // Inkontinenz
        val stress = days { "verlust_husten" in it.flags }; val urge = days { "verlust_drang" in it.flags }
        if (stress >= 2) out += Finding("belastung", 1, "Urinverlust bei Belastung",
            "An $stress Tagen Urin verloren beim Husten, Niesen oder Heben. Das deutet auf einen schwachen Beckenboden hin" + (if (woman) " – häufig nach Geburten oder in den Wechseljahren" else if (man) " – bei Männern z. B. nach einer Prostata-OP" else "") +
            ". Beckenbodentraining (Physiotherapie) hilft oft gut; ärztlich ansprechen.")
        if (urge >= 2) out += Finding("drang_verlust", 1, "Urinverlust bei starkem Drang",
            "An $urge Tagen die Toilette nicht rechtzeitig erreicht. Passt zu einer Dranginkontinenz (überaktive Blase). Ärztlich ansprechen – Blasentraining und Medikamente können helfen.")

        // Blasenschmerz ohne Brennen
        val painDays = byDay.filterValues { l -> l.any { "blasenschmerz" in it.flags } }.keys
        if (painDays.size >= 3) {
            val menses = entries.filterIsInstance<Menses>()
            val inPeriod = if (woman && menses.isNotEmpty()) painDays.count { d -> menses.any { m -> !d.isBefore(m.start.minusDays(2)) && !d.isAfter(m.last ?: m.start.plusDays(5)) } } else 0
            out += Finding("blasenschmerz", 1, "Wiederholt Schmerzen bei voller Blase",
                "An ${painDays.size} Tagen." + (if (painDays.size - painDays.count { it in burnDays } >= 3) " Ohne Brennen kann das zu einem Blasenschmerzsyndrom passen. " else " ") +
                (if (inPeriod * 2 >= painDays.size && inPeriod >= 2) "Die meisten Tage liegen um die Periode – das sollte gynäkologisch angesprochen werden (z. B. Endometriose). " else "") +
                "Bitte ärztlich abklären.")
        }

        // Prostata (Männer, ohne Angabe: ab 40)
        if (!woman && (age == null || age >= 40)) {
            val nights = byDay.count { (_, l) -> l.count { it.night } >= 2 }
            val flow = days { it.flags.any { f -> f in setOf("schwach", "rest", "nachtropf") } }
            if (nights >= 5 || flow >= 3) out += Finding("prostata", 1, "Kann zu einer vergrößerten Prostata passen",
                listOfNotNull(if (nights >= 5) "an $nights Tagen zweimal oder öfter nachts raus" else null, if (flow >= 3) "an $flow Tagen schwacher Strahl, Restgefühl oder Nachtröpfeln" else null).joinToString(", ").replaceFirstChar { it.uppercase() } +
                ". Das ist ab 45 sehr häufig und meist gutartig. Beim Hausarzt oder Urologen ansprechen – dort gehört ab 45 auch die Vorsorge dazu.")
        }
        // Nachts häufig (Frauen / alle, wenn nicht schon Prostata)
        if (out.none { it.key == "prostata" }) {
            val nights = byDay.count { (_, l) -> l.count { it.night } >= 2 }
            if (nights >= 5) out += Finding("nykturie", 1, "Nachts häufig raus",
                "An $nights Tagen zweimal oder öfter. Weniger trinken in den 2 Stunden vor dem Schlafen kann helfen" + (if (woman) "; in den Wechseljahren ist das häufiger" else "") + ". Bleibt es so, ärztlich ansprechen.")
        }
        // Zu wenig getrunken
        val colored = u.filter { it.color != null }
        if (colored.size >= 5 && colored.count { it.dark } * 10 >= colored.size * 3) out += Finding("trinken", 0, "Oft dunkler Urin",
            "Bei ${colored.count { it.dark }} von ${colored.size} Einträgen Farbstufe 6 oder dunkler – wahrscheinlich zu wenig getrunken. Über den Tag verteilt mehr trinken.")
        return out.sortedByDescending { it.level }
    }
}
