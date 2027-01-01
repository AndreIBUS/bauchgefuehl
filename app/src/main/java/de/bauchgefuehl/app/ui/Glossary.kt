package de.bauchgefuehl.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Kurze Erklärungen zu Begriffen in der Auswertung (Antippen öffnet ein Info-Fenster). */
object Glossary {
    data class Entry(val title: String, val what: String, val where: String, val tip: String? = null)

    private val FRUKTAN = Entry("Fruktane",
        "Ketten aus Fruchtzucker, die der Mensch nicht verdauen kann. Sie gelangen unverdaut in den Dickdarm und werden dort von Bakterien vergoren – das macht Gase und kann Blähungen, Schmerz oder Durchfall auslösen. Häufigster FODMAP-Auslöser.",
        "Weizen, Roggen, Gerste (Brot, Nudeln, Pizza), Zwiebel, Knoblauch, Lauch, Artischocke, Inulin in Fertigprodukten.",
        "Dinkel-Sauerteigbrot, Hafer, Reis und Kartoffeln sind meist verträglicher. Fruktane lösen sich in Wasser, nicht in Öl: Knoblauchöl ist FODMAP-arm.")
    private val GOS = Entry("GOS (Galakto-Oligosaccharide)",
        "Mehrfachzucker, für deren Abbau dem Menschen das Enzym fehlt. Sie werden im Dickdarm vergoren und machen vor allem Blähungen.",
        "Hülsenfrüchte (Bohnen, Linsen, Kichererbsen, Erbsen), Sojamilch aus ganzen Bohnen, Cashew, Pistazien.",
        "Aus der Dose und gut abgespült enthalten Hülsenfrüchte deutlich weniger GOS.")
    private val LAKTOSE = Entry("Laktose (Milchzucker)",
        "Zweifachzucker aus Milch. Wer wenig vom Enzym Laktase hat, verdaut sie nur teilweise – der Rest vergärt im Dickdarm und macht Blähungen oder Durchfall.",
        "Milch, Joghurt, Quark, Frischkäse, Sahne, Eis, Milchschokolade.",
        "Hartkäse (Gouda, Emmentaler, Parmesan) und Butter sind fast laktosefrei. Laktosefreie Produkte und Laktase-Tabletten helfen.")
    private val FRUKTOSE = Entry("Fruktose (Fruchtzucker)",
        "Einfachzucker. Problematisch ist Fruktose im Überschuss, also wenn ein Lebensmittel mehr Fruktose als Traubenzucker enthält: Dann nimmt der Dünndarm sie schlecht auf, und sie zieht Wasser in den Darm oder vergärt.",
        "Apfel, Birne, Mango, Wassermelone, Honig, Agavendicksaft, Fruchtsäfte, Trockenobst.",
        "Banane (nicht überreif), Beeren, Zitrusfrüchte und Kiwi sind meist verträglicher. Kleine Portionen über den Tag verteilen.")
    private val POLYOLE = Entry("Polyole (Zuckeralkohole)",
        "Zuckerähnliche Stoffe, die der Dünndarm nur langsam und unvollständig aufnimmt. Sie ziehen Wasser in den Darm (abführend) und werden im Dickdarm vergoren. Wichtig sind Sorbit und Mannit.",
        "Sorbit: Steinobst (Pflaume, Kirsche, Pfirsich), Avocado, Brombeeren. Mannit: Pilze, Blumenkohl, Sellerie, Süßkartoffel. Als Süßstoff in „zuckerfreien“ Kaugummis, Bonbons und Diätprodukten (E 420 Sorbit, E 421 Mannit, E 953 Isomalt, E 965 Maltit, E 966 Lactit, E 967 Xylit).",
        "Achte bei zuckerfreien Produkten auf die Zutatenliste – die App erkennt diese Stoffe dort.")

    private val MAP: Map<String, Entry> = mapOf(
        "Fruktane" to FRUKTAN, "Zwiebel/Knoblauch" to FRUKTAN.copy(title = "Zwiebel/Knoblauch (Fruktane)"),
        "Weizen/Roggen" to FRUKTAN.copy(title = "Weizen/Roggen (Fruktane)", what = FRUKTAN.what + " Bei Weizen kann auch Gluten eine Rolle spielen – Zöliakie sollte ärztlich ausgeschlossen sein."),
        "GOS" to GOS, "Hülsenfrüchte" to GOS.copy(title = "Hülsenfrüchte (GOS)"),
        "Laktose" to LAKTOSE, "Fruktose" to FRUKTOSE,
        "Wenn etwas ansteht" to Entry("Wenn etwas ansteht", "Befinden-Einträge, bei denen du unter „Steht etwas an?“ einen Termin, Arbeit/Pendeln, einen Ausflug, eine Reise, eine lange Autofahrt oder eine Veranstaltung angetippt hast.", "Gezählt werden auffällige Stuhlgänge in den 24 Stunden danach.", "Ist der Balken hoch, macht schon die Vorfreude oder Sorge den Bauch unruhig. Die Übung „Akut: 5-4-3-2-1“ kann helfen."),
        "Große Toilettensorge" to Entry("Große Toilettensorge", "Befinden-Einträge mit einer Sorge von 5–10, ob und wo du zur Toilette kannst.", "Gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Anspannung laut Uhr hoch" to Entry("Anspannung laut Uhr", "Geschätzt wie der „Stresswert“ vieler Uhren: Die HRV liegt deutlich unter und/oder der Ruhepuls über deinem Normalwert der 30 Tage davor. Braucht HRV oder Ruhepuls an mindestens 7 Tagen – aus Health Connect oder von Hand im Befinden eingetragen. Eine Schätzung: Auch Infekt, Alkohol, wenig Schlaf oder Hitze treiben den Wert hoch. Verglichen wird, ob der Bauch an solchen Tagen unruhiger ist.", "Tage mit hoher Anspannung laut Uhr; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Mit Achtsamkeit (andere App)" to Entry("Achtsamkeit aus anderen Apps", "Meditation oder Atemübungen ab 5 Minuten, die andere Apps (z. B. die Uhr) in Health Connect speichern. Die Übungen hier in der App zählen separat unter „Nach einer Übung“.", "Tage mit mindestens 5 Minuten Achtsamkeit; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Aus Hunger gegessen" to Entry("Aus Hunger gegessen", "Gegessen, weil der Körper Hunger meldete. Das ist der Vergleichswert für die anderen Anlässe.", "Mahlzeiten, bei denen du unter „Warum gegessen?“ diesen Anlass gewählt hast; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Aus Gewohnheit gegessen" to Entry("Aus Gewohnheit gegessen", "Gegessen, weil es Zeit war oder man es immer so macht – ohne echten Hunger. Dann isst man oft mehr oder nebenbei.", "Mahlzeiten, bei denen du unter „Warum gegessen?“ diesen Anlass gewählt hast; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Aus Lust/Appetit gegessen" to Entry("Aus Lust/Appetit gegessen", "Gegessen, weil etwas lecker aussah oder roch, ohne Hunger.", "Mahlzeiten, bei denen du unter „Warum gegessen?“ diesen Anlass gewählt hast; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Aus Stress/Frust gegessen" to Entry("Aus Stress/Frust gegessen", "Gegessen aus Anspannung, Ärger oder Langeweile. Hier kommen zwei Auslöser zusammen: der Stress selbst und oft hastiges oder fettiges Essen.", "Mahlzeiten, bei denen du unter „Warum gegessen?“ diesen Anlass gewählt hast; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach.", "Kurz innehalten hilft – z. B. die Übung Bauchatmung vor dem Essen."),
        "In Gesellschaft gegessen" to Entry("In Gesellschaft gegessen", "Gegessen mit anderen, z. B. Familie, Feier, Restaurant. Oft größere Portionen, Unbekanntes und weniger Ruhe.", "Mahlzeiten, bei denen du unter „Warum gegessen?“ diesen Anlass gewählt hast; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Dunkler Urin" to Entry("Dunkler Urin", "Urinfarbe 6 bis 8 von 8. Meist ein Zeichen, dass zu wenig getrunken wurde. Wenig Flüssigkeit kann den Stuhl härter machen.", "Tage, an denen du beim Wasserlassen eine dunkle Farbe gewählt hast; gezählt werden auffällige Stuhlgänge bis 36 Std. ab Tagesbeginn.", "Über den Tag verteilt trinken; der erste Urin am Morgen ist oft dunkler und zählt wenig."),
        "Starker Harndrang" to Entry("Starker Harndrang", "Harndrang ab 7 von 10. Bei Reizdarm ist die Blase oft mit empfindlich, weil Darm und Blase dieselben Nerven im Becken teilen. Stress verstärkt beides.", "Tage mit mindestens einem Wasserlassen mit Drang ab 7; gezählt werden auffällige Stuhlgänge am selben Tag.", "Tritt das öfter auf, beim Arzt ansprechen – auch Beckenboden- oder Blasentraining kann helfen."),
        "Hastig gegessen" to Entry("Hastig gegessen", "Schnell gegessen und wenig gekaut. Dabei schluckt man mehr Luft, und der Darm bekommt größere Brocken – beides kann Blähungen und Druck machen.", "Mahlzeiten mit dem Haken „Hastig gegessen“; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach.", "Langsam essen, gut kauen, Besteck zwischendurch ablegen."),
        "Niedrige HRV" to Entry("Niedrige HRV (Herzfrequenzvariabilität)", "Die Uhr misst, wie stark der Abstand zwischen den Herzschlägen schwankt. Ein niedriger Wert (deutlich unter deinem üblichen) ist ein Zeichen für Stress oder wenig Erholung.", "Tage mit niedriger HRV aus Health Connect; gezählt werden auffällige Stuhlgänge in den 24 Stunden danach."),
        "Sauerstoff unter 92 %" to Entry("Sauerstoff unter 92 %", "Tage, an denen die Uhr zeitweise eine Sauerstoffsättigung unter 92 % gemessen hat, z. B. nachts.", "Aus Health Connect. Wiederholt niedrige Werte ärztlich ansprechen."),
        "Polyole" to POLYOLE, "Zuckeralkohole" to POLYOLE,
        "Sehr fettig" to Entry("Sehr fettig",
            "Fett regt die Darmbewegung an (gastrokolischer Reflex) und wird bei Bauchspeicheldrüsen-Unterfunktion ohne genug Enzyme schlecht verdaut – das macht fettige, helle, schwimmende Stühle und Durchfall.",
            "Frittiertes, Pommes, Sahnesoßen, fettes Fleisch, Wurst, Käse, Gebäck, Fast Food.",
            "Bei Enzymersatz (z. B. Pangrol) die Kapseln passend zur Fettmenge nehmen – die Auswertung zeigt den Dosis-Abgleich."),
        "Scharf/gewürzt" to Entry("Scharf oder stark gewürzt", "Capsaicin aus Chili reizt Schmerzfühler in der Darmwand und kann den Darm beschleunigen. Bei Reizdarm sind diese Fühler oft empfindlicher. Auch sehr kräftig gewürztes Essen (viel Pfeffer, Curry, Knoblauch-Würzmischungen) kann den Bauch unruhig machen.", "Chili, Peperoni, scharfe Currys, Tabasco, Sriracha, Harissa, Sambal – oder von Hand bei der Mahlzeit unter „Enthaltene Auslöser“ antippen.", "Mild würzen oder Schärfe getrennt dazugeben; Kräuter wie Petersilie, Basilikum oder Schnittlauch sind meist gut verträglich."),
        "Kaffee" to Entry("Kaffee", "Kaffee regt die Darmbewegung schon wenige Minuten nach dem Trinken an – auch entkoffeiniert, wenn auch schwächer. Bei Durchfall-Neigung ein häufiger Auslöser.", "Kaffee, Espresso, Cappuccino; Koffein auch in Cola, Energydrinks, schwarzem und grünem Tee."),
        "Alkohol" to Entry("Alkohol", "Reizt die Darmschleimhaut, beschleunigt den Darm und stört die Aufnahme von Wasser. Bier enthält zudem Kohlensäure und Getreide, Rum und süße Weine Fruktose.", "Bier, Wein, Sekt, Spirituosen, Cocktails."),
        "Kohlensäure" to Entry("Kohlensäure", "Das gelöste Gas landet im Magen und Darm und kann Blähungen und Druck verstärken.", "Sprudelwasser, Limo, Cola, Bier, Sekt."),
        "Süßstoff" to Entry("Süßstoff", "Zuckerersatz. Zuckeralkohole (Sorbit, Xylit …) wirken abführend und vergären, siehe Polyole. Andere Süßstoffe (Sucralose, Aspartam, Stevia) sind FODMAP-frei, stehen aber im Verdacht, bei manchen die Darmflora zu verändern.", "Zuckerfreie Kaugummis und Bonbons, Light-Getränke, Diät- und Proteinprodukte."),
        "Viel Ballaststoffe" to Entry("Viel Ballaststoffe", "Ballaststoffe sind grundsätzlich gut für den Darm. Unlösliche (Kleie, Schalen) und große Mengen auf einmal können bei Reizdarm aber Blähungen und Schmerz machen. Lösliche (Flohsamenschalen, Hafer) sind meist besser verträglich.", "Vollkorn, Kleie, Müsli, Hülsenfrüchte, Rohkost, Nüsse.", "Langsam steigern und viel dazu trinken."),
        "Gekühlt" to Entry("Gekühlt", "Sehr kalte Speisen und Getränke können bei manchen Krämpfe oder einen schnellen Stuhldrang auslösen. Die Daten dazu sind dünn – die Auswertung zeigt, ob es bei dir so ist.", "Kalte Getränke direkt aus dem Kühlschrank, Speiseeis, kalte Salate."),
        "Mit Eiswürfeln" to Entry("Mit Eiswürfeln", "Wie „Gekühlt“, nur noch kälter: Eisgekühlte Getränke können den Darm reizen.", "Eistee, Cola mit Eis, Eiskaffee, Cocktails."),
    )

    fun of(term: String) = MAP[term]
}

@Composable
fun GlossaryDialog(e: Glossary.Entry, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
        title = { Text(e.title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(e.what)
            Text("Steckt z. B. in", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(e.where)
            e.tip?.let { Text("Tipp", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)); Text(it) }
        } })
}
