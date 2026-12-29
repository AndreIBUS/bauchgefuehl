package de.bauchgefuehl.app.data

/** Auslöser, Lebensmittel und medizinisches Regelwissen. Richtwerte, keine Diagnose. */
object K {
    val TAGS = linkedMapOf(
        "fruktan" to "Zwiebel/Knoblauch", "weizen" to "Weizen/Roggen", "laktose" to "Laktose", "fruktose" to "Fruktose",
        "polyole" to "Zuckeralkohole", "gos" to "Hülsenfrüchte", "fett" to "Sehr fettig", "scharf" to "Scharf/gewürzt",
        "kaffee" to "Kaffee", "alkohol" to "Alkohol", "kohlensaeure" to "Kohlensäure", "suessstoff" to "Süßstoff", "ballast" to "Viel Ballaststoffe",
        "kalt" to "Gekühlt", "eis" to "Mit Eiswürfeln",
    )
    /** Warum gegessen (freiwillig, bei Mahlzeiten). */
    val WHY = linkedMapOf("hunger" to "Hunger", "gewohnheit" to "Gewohnheit/feste Zeit", "lust" to "Lust/Appetit", "stress" to "Stress/Frust", "gesellschaft" to "Gesellschaft")
    val WHY_ROW = mapOf("hunger" to "Aus Hunger gegessen", "gewohnheit" to "Aus Gewohnheit gegessen", "lust" to "Aus Lust/Appetit gegessen",
        "stress" to "Aus Stress/Frust gegessen", "gesellschaft" to "In Gesellschaft gegessen")
    /** Nur bei Getränken angeboten. */
    val DRINK_TAGS = setOf("kalt", "eis")

    data class Food(val name: String, val kcal100: Double, val portion: Double, val fat100: Double, val tags: List<String>,
                    val carb100: Double? = null, val sugar100: Double? = null, val protein100: Double? = null) {
        fun item(g: Double = portion) = Item(name, kcal100, g, fat100, carb100, sugar100, protein100)
    }
    private fun f(n: String, k: Int, p: Int, vararg t: String) = MACROS[n].let { m -> Food(n, k.toDouble(), p.toDouble(), FAT[n] ?: 0.0, t.toList(), m?.get(0), m?.get(1), m?.get(2)) }

    /** Kohlenhydrate, davon Zucker, Eiweiß in g pro 100 g (Richtwerte nach deutschen Nährwerttabellen). */
    private val MACROS: Map<String, List<Double>> = mapOf(
        "Haferflocken" to listOf(59.0, 1.0, 13.5), "Vollkornbrot" to listOf(39.0, 3.0, 7.5), "Weizenbrötchen" to listOf(50.0, 3.0, 9.0), "Dinkelbrot" to listOf(44.0, 3.0, 8.5),
        "Glutenfreies Brot" to listOf(45.0, 4.0, 3.0), "Toastbrot" to listOf(48.0, 5.0, 8.0), "Croissant" to listOf(45.0, 10.0, 8.0), "Müsli mit Trockenobst" to listOf(62.0, 22.0, 9.0),
        "Cornflakes" to listOf(84.0, 8.0, 7.5), "Reis gekocht" to listOf(28.0, 0.1, 2.7), "Nudeln gekocht" to listOf(30.0, 0.6, 5.5), "Kartoffeln gekocht" to listOf(15.0, 0.8, 2.0),
        "Pommes frites" to listOf(36.0, 0.3, 3.4), "Quinoa gekocht" to listOf(21.0, 0.9, 4.4), "Butter" to listOf(0.6, 0.6, 0.7), "Milch 1,5 %" to listOf(4.8, 4.8, 3.4),
        "Laktosefreie Milch" to listOf(4.8, 4.8, 3.4), "Hafermilch" to listOf(6.5, 4.0, 1.0), "Joghurt natur" to listOf(4.5, 4.5, 4.0), "Skyr" to listOf(4.0, 4.0, 11.0),
        "Quark mager" to listOf(4.0, 4.0, 12.0), "Gouda" to listOf(0.0, 0.0, 25.0), "Frischkäse" to listOf(3.5, 3.5, 6.0), "Mozzarella" to listOf(1.0, 1.0, 18.0),
        "Sahne" to listOf(3.2, 3.2, 2.4), "Ei" to listOf(0.7, 0.7, 12.5), "Hähnchenbrust" to listOf(0.0, 0.0, 23.0), "Rinderhack" to listOf(0.0, 0.0, 18.0),
        "Lachs" to listOf(0.0, 0.0, 20.0), "Thunfisch Dose" to listOf(0.0, 0.0, 26.0), "Tofu" to listOf(1.5, 0.5, 14.0), "Salami" to listOf(1.0, 1.0, 20.0),
        "Kochschinken" to listOf(1.0, 1.0, 19.0), "Bratwurst" to listOf(1.0, 0.5, 13.0), "Apfel" to listOf(12.0, 10.0, 0.3), "Birne" to listOf(12.0, 10.0, 0.4),
        "Banane (reif)" to listOf(21.0, 17.0, 1.1), "Orange" to listOf(9.0, 8.5, 1.0), "Erdbeeren" to listOf(5.5, 5.0, 0.8), "Heidelbeeren" to listOf(7.5, 7.4, 0.6),
        "Weintrauben" to listOf(16.0, 16.0, 0.7), "Mango" to listOf(13.0, 13.0, 0.6), "Wassermelone" to listOf(8.0, 8.0, 0.6), "Kiwi" to listOf(10.0, 9.0, 1.0),
        "Trockenpflaumen" to listOf(48.0, 38.0, 2.3), "Zwiebel" to listOf(5.0, 4.0, 1.2), "Knoblauch" to listOf(29.0, 1.0, 6.0), "Lauch" to listOf(3.5, 3.0, 2.2),
        "Brokkoli" to listOf(2.7, 1.7, 3.8), "Blumenkohl" to listOf(2.3, 2.0, 2.5), "Pilze" to listOf(0.6, 0.2, 3.0), "Karotte" to listOf(7.0, 6.0, 1.0),
        "Zucchini" to listOf(2.0, 2.0, 1.6), "Gurke" to listOf(1.8, 1.7, 0.6), "Tomate" to listOf(2.6, 2.6, 1.0), "Paprika" to listOf(5.0, 5.0, 1.0),
        "Spinat" to listOf(0.6, 0.4, 2.7), "Kopfsalat" to listOf(1.1, 1.0, 1.2), "Rosenkohl" to listOf(3.3, 2.2, 4.5), "Weißkohl" to listOf(4.2, 3.9, 1.4),
        "Kichererbsen" to listOf(22.0, 1.0, 8.0), "Linsen gekocht" to listOf(17.0, 1.0, 9.0), "Kidneybohnen" to listOf(17.0, 0.5, 8.4), "Hummus" to listOf(14.0, 0.5, 7.0),
        "Pizza Margherita" to listOf(30.0, 3.0, 10.0), "Döner" to listOf(20.0, 3.0, 12.0), "Burger" to listOf(26.0, 5.0, 13.0), "Spaghetti Bolognese" to listOf(18.0, 3.0, 7.0),
        "Currywurst" to listOf(10.0, 8.0, 9.0), "Sushi" to listOf(28.0, 6.0, 5.0), "Tomatensuppe" to listOf(7.0, 5.0, 1.2), "Linsensuppe" to listOf(11.0, 2.0, 5.0),
        "Chili con Carne" to listOf(9.0, 2.5, 8.0), "Asia-Nudeln (Wok)" to listOf(22.0, 4.0, 6.0), "Kartoffelsalat" to listOf(14.0, 2.0, 2.0), "Rührei" to listOf(1.5, 1.5, 11.0),
        "Erdnussbutter" to listOf(13.0, 7.0, 25.0), "Walnüsse" to listOf(11.0, 3.0, 15.0), "Cashews" to listOf(30.0, 6.0, 18.0), "Mandeln" to listOf(5.0, 4.0, 24.0),
        "Schokolade Vollmilch" to listOf(56.0, 54.0, 7.0), "Zartbitterschokolade" to listOf(33.0, 28.0, 8.0), "Gummibärchen" to listOf(77.0, 46.0, 6.9),
        "Kuchen" to listOf(48.0, 28.0, 5.0), "Eis" to listOf(24.0, 21.0, 3.5), "Honig" to listOf(80.0, 80.0, 0.4), "Kaugummi zuckerfrei" to listOf(65.0, 0.0, 0.0),
        "Chips" to listOf(50.0, 1.0, 6.0), "Kaffee" to listOf(0.3, 0.0, 0.2), "Espresso" to listOf(0.3, 0.0, 0.1), "Latte Macchiato" to listOf(4.0, 4.0, 2.6),
        "Milchkaffee" to listOf(3.6, 3.6, 2.5), "Kakao" to listOf(10.0, 9.0, 3.4), "Cappuccino" to listOf(4.0, 4.0, 2.5), "Schwarzer Tee" to listOf(0.3, 0.0, 0.0),
        "Pfefferminztee" to listOf(0.2, 0.0, 0.0), "Wasser" to listOf(0.0, 0.0, 0.0), "Mineralwasser sprudelnd" to listOf(0.0, 0.0, 0.0), "Cola" to listOf(10.6, 10.6, 0.0),
        "Cola zero" to listOf(0.0, 0.0, 0.0), "Apfelsaft" to listOf(11.0, 10.0, 0.1), "Orangensaft" to listOf(9.0, 8.5, 0.7), "Bier" to listOf(3.0, 0.0, 0.5),
        "Wein" to listOf(2.6, 0.8, 0.1), "Energydrink" to listOf(11.0, 11.0, 0.0),
    )

    private val FAT = mapOf(
        "Haferflocken" to 7.0,
        "Vollkornbrot" to 1.5,
        "Weizenbrötchen" to 1.5,
        "Dinkelbrot" to 2.0,
        "Glutenfreies Brot" to 5.0,
        "Toastbrot" to 4.0,
        "Croissant" to 21.0,
        "Müsli mit Trockenobst" to 6.0,
        "Cornflakes" to 1.0,
        "Reis gekocht" to 0.3,
        "Nudeln gekocht" to 1.0,
        "Kartoffeln gekocht" to 0.1,
        "Pommes frites" to 15.0,
        "Quinoa gekocht" to 2.0,
        "Butter" to 83.0,
        "Milch 1,5 %" to 1.5,
        "Laktosefreie Milch" to 1.5,
        "Hafermilch" to 1.5,
        "Joghurt natur" to 3.5,
        "Skyr" to 0.2,
        "Quark mager" to 0.3,
        "Gouda" to 29.0,
        "Frischkäse" to 22.0,
        "Mozzarella" to 17.0,
        "Sahne" to 30.0,
        "Ei" to 10.0,
        "Hähnchenbrust" to 1.5,
        "Rinderhack" to 18.0,
        "Lachs" to 13.0,
        "Thunfisch Dose" to 1.0,
        "Tofu" to 7.0,
        "Salami" to 32.0,
        "Kochschinken" to 3.0,
        "Bratwurst" to 26.0,
        "Apfel" to 0.2,
        "Birne" to 0.1,
        "Banane (reif)" to 0.3,
        "Orange" to 0.2,
        "Erdbeeren" to 0.4,
        "Heidelbeeren" to 0.6,
        "Weintrauben" to 0.2,
        "Mango" to 0.4,
        "Wassermelone" to 0.2,
        "Kiwi" to 0.6,
        "Trockenpflaumen" to 0.4,
        "Zwiebel" to 0.1,
        "Knoblauch" to 0.5,
        "Lauch" to 0.3,
        "Brokkoli" to 0.4,
        "Blumenkohl" to 0.3,
        "Pilze" to 0.3,
        "Karotte" to 0.2,
        "Zucchini" to 0.3,
        "Gurke" to 0.1,
        "Tomate" to 0.2,
        "Paprika" to 0.3,
        "Spinat" to 0.4,
        "Kopfsalat" to 0.2,
        "Rosenkohl" to 0.3,
        "Weißkohl" to 0.2,
        "Kichererbsen" to 2.6,
        "Linsen gekocht" to 0.4,
        "Kidneybohnen" to 0.5,
        "Hummus" to 17.0,
        "Pizza Margherita" to 10.0,
        "Döner" to 11.0,
        "Burger" to 12.0,
        "Spaghetti Bolognese" to 5.0,
        "Currywurst" to 18.0,
        "Sushi" to 2.0,
        "Tomatensuppe" to 1.5,
        "Linsensuppe" to 2.0,
        "Chili con Carne" to 5.0,
        "Asia-Nudeln (Wok)" to 6.0,
        "Kartoffelsalat" to 9.0,
        "Rührei" to 13.0,
        "Erdnussbutter" to 50.0,
        "Walnüsse" to 65.0,
        "Cashews" to 44.0,
        "Mandeln" to 52.0,
        "Schokolade Vollmilch" to 31.0,
        "Zartbitterschokolade" to 40.0,
        "Gummibärchen" to 0.1,
        "Kuchen" to 18.0,
        "Eis" to 11.0,
        "Honig" to 0.0,
        "Kaugummi zuckerfrei" to 0.0,
        "Chips" to 34.0,
        "Kaffee" to 0.0, "Espresso" to 0.2, "Latte Macchiato" to 2.0, "Milchkaffee" to 1.8, "Kakao" to 1.5, "Hafermilch" to 1.5,
        "Cappuccino" to 2.0,
        "Schwarzer Tee" to 0.0,
        "Pfefferminztee" to 0.0,
        "Wasser" to 0.0,
        "Mineralwasser sprudelnd" to 0.0,
        "Cola" to 0.0,
        "Cola zero" to 0.0,
        "Apfelsaft" to 0.1,
        "Orangensaft" to 0.2,
        "Bier" to 0.0,
        "Wein" to 0.0,
        "Energydrink" to 0.0,
    )

    val FOODS: List<Food> by lazy { (BASE + Produce.FOODS).distinctBy { it.name.lowercase() } }

    private val BASE = listOf(
        f("Haferflocken", 370, 50), f("Vollkornbrot", 220, 50, "weizen", "ballast"), f("Weizenbrötchen", 265, 60, "weizen"), f("Dinkelbrot", 240, 50, "weizen"),
        f("Glutenfreies Brot", 240, 50), f("Toastbrot", 265, 30, "weizen"), f("Croissant", 400, 60, "weizen", "fett"), f("Müsli mit Trockenobst", 360, 60, "fruktose", "ballast"),
        f("Cornflakes", 380, 40), f("Reis gekocht", 130, 180), f("Nudeln gekocht", 150, 200, "weizen"), f("Kartoffeln gekocht", 75, 200), f("Pommes frites", 290, 150, "fett"),
        f("Quinoa gekocht", 120, 150), f("Butter", 740, 10), f("Milch 1,5 %", 47, 200, "laktose"), f("Laktosefreie Milch", 47, 200), f("Hafermilch", 45, 200),
        f("Joghurt natur", 65, 150, "laktose"), f("Skyr", 63, 150, "laktose"), f("Quark mager", 70, 125, "laktose"), f("Gouda", 360, 30), f("Frischkäse", 240, 30, "laktose"),
        f("Mozzarella", 250, 60, "laktose"), f("Sahne", 300, 30, "laktose", "fett"), f("Ei", 150, 60), f("Hähnchenbrust", 110, 150), f("Rinderhack", 250, 125, "fett"),
        f("Lachs", 200, 125), f("Thunfisch Dose", 115, 80), f("Tofu", 120, 100), f("Salami", 380, 30, "fett", "scharf"), f("Kochschinken", 110, 30), f("Bratwurst", 300, 120, "fett", "fruktan"),
        f("Apfel", 52, 150, "fruktose", "polyole"), f("Birne", 57, 150, "fruktose", "polyole"), f("Banane (reif)", 90, 120), f("Orange", 47, 150), f("Erdbeeren", 32, 150),
        f("Heidelbeeren", 57, 100), f("Weintrauben", 70, 100), f("Mango", 60, 150, "fruktose"), f("Wassermelone", 30, 200, "fruktose", "polyole"), f("Kiwi", 60, 80),
        f("Trockenpflaumen", 240, 40, "polyole", "ballast"), f("Zwiebel", 40, 50, "fruktan"), f("Knoblauch", 150, 5, "fruktan"), f("Lauch", 30, 80, "fruktan"),
        f("Brokkoli", 35, 150, "ballast"), f("Blumenkohl", 25, 150, "polyole"), f("Pilze", 22, 100, "polyole"), f("Karotte", 40, 100), f("Zucchini", 20, 150),
        f("Gurke", 15, 100), f("Tomate", 18, 100), f("Paprika", 30, 100), f("Spinat", 23, 100), f("Kopfsalat", 15, 80), f("Rosenkohl", 43, 150, "ballast"),
        f("Weißkohl", 25, 150, "ballast"), f("Kichererbsen", 165, 120, "gos"), f("Linsen gekocht", 115, 150, "gos"), f("Kidneybohnen", 125, 120, "gos"), f("Hummus", 250, 50, "gos", "fruktan"),
        f("Pizza Margherita", 250, 350, "weizen", "laktose", "fett"), f("Döner", 215, 350, "weizen", "fruktan", "fett", "scharf"), f("Burger", 260, 250, "weizen", "fruktan", "fett"),
        f("Spaghetti Bolognese", 150, 400, "weizen", "fruktan"), f("Currywurst", 230, 250, "fett", "scharf", "fruktan"), f("Sushi", 150, 250), f("Tomatensuppe", 50, 300, "fruktan"),
        f("Linsensuppe", 90, 350, "gos", "fruktan"), f("Chili con Carne", 120, 350, "gos", "scharf", "fruktan"), f("Asia-Nudeln (Wok)", 160, 350, "weizen", "fruktan", "scharf"),
        f("Kartoffelsalat", 150, 200, "fruktan", "fett"), f("Rührei", 170, 150), f("Erdnussbutter", 600, 20, "fett"), f("Walnüsse", 650, 30, "fett"), f("Cashews", 580, 30, "gos", "fett"),
        f("Mandeln", 580, 30, "fett"), f("Schokolade Vollmilch", 540, 25, "laktose", "fett"), f("Zartbitterschokolade", 550, 20), f("Gummibärchen", 340, 30),
        f("Kuchen", 380, 100, "weizen", "laktose", "fett"), f("Eis", 200, 100, "laktose", "fett"), f("Honig", 300, 15, "fruktose"), f("Kaugummi zuckerfrei", 200, 2, "polyole", "suessstoff"),
        f("Chips", 530, 50, "fett"), f("Kaffee", 2, 200, "kaffee"), f("Espresso", 2, 30, "kaffee"), f("Latte Macchiato", 45, 300, "kaffee", "laktose"), f("Milchkaffee", 40, 250, "kaffee", "laktose"),
        f("Kakao", 70, 250, "laktose"), f("Cappuccino", 40, 200, "kaffee", "laktose"), f("Schwarzer Tee", 1, 250), f("Pfefferminztee", 1, 250),
        f("Wasser", 0, 300), f("Mineralwasser sprudelnd", 0, 300, "kohlensaeure"), f("Cola", 42, 330, "kohlensaeure", "kaffee"), f("Cola zero", 0, 330, "kohlensaeure", "suessstoff", "kaffee"),
        f("Apfelsaft", 46, 250, "fruktose", "polyole"), f("Orangensaft", 45, 250), f("Bier", 43, 500, "alkohol", "kohlensaeure", "weizen"), f("Wein", 80, 200, "alkohol"), f("Energydrink", 45, 250, "kaffee", "kohlensaeure"),
    )

    private val KW = mapOf(
        "fruktan" to Regex("zwiebel|knoblauch|lauch|porree|schalotte|inulin|chicor|oligofruktose|fructo-?oligo", RegexOption.IGNORE_CASE),
        "weizen" to Regex("weizen|roggen|gerste|dinkel|grünkern", RegexOption.IGNORE_CASE),
        "laktose" to Regex("laktose|lactose|milchzucker|vollmilch|magermilch|milchpulver|molke|sahne|joghurt|quark", RegexOption.IGNORE_CASE),
        "fruktose" to Regex("fruktose|fructose|agave|honig(?!melone)|fruchtsüße|glukose-fruktose|glucose-fructose|(?<!granat)apfel|birne", RegexOption.IGNORE_CASE),
        "polyole" to Regex("sorbit|mannit|xylit|maltit|isomalt|erythrit|lactit|\\be\\s?-?(420|421|953|965|966|967|968)\\b", RegexOption.IGNORE_CASE),
        "gos" to Regex("erbse|bohne|linse|kichererbse|soja(?!lecithin)", RegexOption.IGNORE_CASE),
        "scharf" to Regex("chili|cayenne|jalape|scharf|peperoni|pfefferoni|harissa|sambal|sriracha|tabasco|wasabi|habanero|chipotle|gochujang|kimchi|piri.?piri|curry|pfeffersauce", RegexOption.IGNORE_CASE),
        "kaffee" to Regex("koffein|coffein|kaffee", RegexOption.IGNORE_CASE),
        "alkohol" to Regex("(?<!ohne )alkohol(?!frei)|(?<!sch)wein(?!essig|traube|blätter|stein|säure|beere)|\\brum\\b|likör", RegexOption.IGNORE_CASE),
        "suessstoff" to Regex("sucralose|aspartam|acesulfam|saccharin|cyclamat|stevia|steviol|neotam|advantam|thaumatin|neohesperidin|süßungsmittel|süssungsmittel|sweetener|\\be\\s?-?(950|951|952|954|955|957|959|960|961|962|969)\\b", RegexOption.IGNORE_CASE),
    )
    /** Süßstoffe und Zuckeralkohole (Polyole) mit E-Nummer, wie sie in Zutatenlisten stehen. */
    val SWEETENERS: List<Pair<String, Regex>> = listOf(
        "Acesulfam K" to "acesulfam|\\be\\s?-?950\\b", "Aspartam" to "aspartam(?!-acesulfam)|\\be\\s?-?951\\b", "Cyclamat" to "cyclamat|\\be\\s?-?952\\b",
        "Saccharin" to "saccharin|\\be\\s?-?954\\b", "Sucralose" to "sucralos|\\be\\s?-?955\\b", "Thaumatin" to "thaumatin|\\be\\s?-?957\\b",
        "Neohesperidin" to "neohesperidin|\\be\\s?-?959\\b", "Stevia" to "stevia|steviol|\\be\\s?-?960\\b", "Neotam" to "neotam|\\be\\s?-?961\\b",
        "Aspartam-Acesulfam" to "aspartam-acesulfam|\\be\\s?-?962\\b", "Advantam" to "advantam|\\be\\s?-?969\\b",
        "Sorbit" to "sorbit|\\be\\s?-?420\\b", "Mannit" to "mannit|\\be\\s?-?421\\b", "Isomalt" to "isomalt|\\be\\s?-?953\\b", "Maltit" to "maltit|\\be\\s?-?965\\b",
        "Lactit" to "lactit|\\be\\s?-?966\\b", "Xylit" to "xylit|\\be\\s?-?967\\b", "Erythrit" to "erythrit|\\be\\s?-?968\\b",
    ).map { (n, r) -> n to Regex(r, RegexOption.IGNORE_CASE) }
    val POLYOLS = setOf("Sorbit", "Mannit", "Isomalt", "Maltit", "Lactit", "Xylit", "Erythrit")
    fun sweetenersIn(t: String?): List<String> = if (t.isNullOrBlank()) emptyList() else SWEETENERS.filter { it.second.containsMatchIn(t) }.map { it.first }

    /** Welches Wort welchen Auslöser gesetzt hat (für das Eingabe-Protokoll). */
    fun tagReasons(t: String?): Map<String, String> = if (t.isNullOrBlank()) emptyMap() else
        KW.mapNotNull { (k, r) -> r.find(t)?.let { m -> k to t.substring(maxOf(0, m.range.first - 12), minOf(t.length, m.range.last + 13)).replace('\n', ' ') } }.toMap()

    fun tagsFromText(t: String?): List<String> = if (t.isNullOrBlank()) emptyList() else KW.filter { it.value.containsMatchIn(t) }.keys.toList()

    val BRISTOL = listOf(
        Triple(1, "Harte, einzelne Klümpchen", "verstopft"), Triple(2, "Wurstförmig, klumpig", "verstopft"), Triple(3, "Wurst mit Rissen", "normal"),
        Triple(4, "Glatte, weiche Wurst", "ideal"), Triple(5, "Weiche Stücke, glatte Ränder", "weich"), Triple(6, "Breiig, ausgefranst", "durchfallartig"),
        Triple(7, "Flüssig, ohne feste Teile", "Durchfall"),
    )
    val SFLAGS = linkedMapOf("ohne" to "Ohne Erfolg", "blut" to "Blut", "schleim" to "Schleim", "unvollst" to "Unvollständig entleert", "fettig" to "Fettig/schwimmt", "krampf" to "Krämpfe",
        "winde" to "Davor vermehrt Winde", "windegeruch" to "Winde riechen streng",
        "pressen" to "Starkes Pressen", "unverdaut" to "Unverdautes sichtbar", "nichtgeschafft" to "Nicht rechtzeitig geschafft")
    /** Merkmale, die nur unter „Optionale Angaben“ stehen. */
    val SFLAGS_MORE = setOf("pressen", "unverdaut", "nichtgeschafft")
    val COLOR = linkedMapOf("braun" to "braun", "hell" to "hell/lehmfarben", "gelb" to "gelblich", "gruen" to "grünlich", "schwarz" to "schwarz/teerartig", "rot" to "rötlich")
    val AMOUNT = linkedMapOf(1 to "wenig", 2 to "normal", 3 to "viel")
    fun colorWarning(c: String) = when (c) {
        "schwarz" -> "Schwarzer, teerartiger Stuhl kann auf eine Blutung im oberen Verdauungstrakt hinweisen – zeitnah ärztlich abklären. Eisen- oder Kohletabletten, Wismut, Heidelbeeren und Rote Bete können ihn auch dunkel färben."
        "rot" -> "Rötlicher Stuhl kann von Blut kommen – ärztlich abklären, besonders wenn es wieder auftritt. Rote Bete oder Farbstoffe färben ebenfalls rot."
        "hell" -> "Heller, lehmfarbener Stuhl kann auf ein Problem mit Galle oder Leber hinweisen – ärztlich abklären, vor allem mit dunklem Urin oder gelblicher Haut."
        else -> ""
    }
    /** Schmerzort, wie man an sich herunterschaut: Reihen Oberbauch, Nabel, Unterbauch; Spalten links, Mitte, rechts (aus eigener Sicht). */
    val SPOTS = linkedMapOf("ol" to "Oberbauch links", "om" to "Oberbauch Mitte", "or" to "Oberbauch rechts",
        "ml" to "links neben dem Nabel", "mm" to "um den Nabel", "mr" to "rechts neben dem Nabel",
        "ul" to "Unterbauch links", "um" to "Unterbauch Mitte", "ur" to "Unterbauch rechts")
    /** Geruch des Stuhlgangs (Abstufung). */
    val ODOR = linkedMapOf(1 to "wie üblich", 2 to "deutlich unangenehm", 3 to "sehr stark/faulig")
    val OFLAGS = linkedMapOf("periode" to "Periode", "sport" to "Sport", "reise" to "Reise", "frei" to "Freier Tag", "krank" to "Infekt", "fieber" to "Fieber")
    /** Körperliche Beschwerden beim Befinden (Kreislauf, vegetative Zeichen). */
    val BODY = linkedMapOf("kreislauf" to "Kreislauf", "schwindel" to "Schwindel", "schwitzen" to "Schwitzen", "kaltschweiss" to "Kalter Schweiß",
        "uebelkeit" to "Übelkeit", "herzrasen" to "Herzrasen", "zittern" to "Zittern", "kopfschmerz" to "Kopfschmerzen", "erschoepft" to "Erschöpft/müde",
        "sodbrennen" to "Sodbrennen", "frieren" to "Frieren/Schüttelfrost", "haut" to "Haut: Ausschlag/Juckreiz",
        "winde" to "Vermehrt Winde", "windegeruch" to "Winde riechen streng")
    /** Was ansteht – für Erwartungsangst ("Kann ich unterwegs?"). */
    val OUTINGS = linkedMapOf("termin" to "Termin/Verabredung", "arbeit" to "Arbeit/Pendeln", "unterwegs" to "Ausflug/Einkauf", "reise" to "Reise", "fahrt" to "Lange Autofahrt", "veranst" to "Veranstaltung")
    val MEALS = listOf("Frühstück", "Mittagessen", "Abendessen", "Snack", "Getränk")

    val DX = linkedMapOf("rds" to "Reizdarm diagnostiziert", "laktose" to "Laktoseintoleranz", "fruktose" to "Fruktosemalabsorption", "sibo" to "SIBO",
        "zoeliakie" to "Zöliakie", "ced" to "Morbus Crohn / Colitis", "divertikel" to "Divertikel", "galle" to "Gallenblase entfernt", "schilddruese" to "Schilddrüse",
        "diabetes" to "Diabetes", "endo" to "Endometriose", "psych" to "Angst / Depression", "migraene" to "Migräne", "fibro" to "Fibromyalgie",
        "epi" to "Bauchspeicheldrüsen-Unterfunktion", "blinddarm" to "Blinddarm entfernt", "kaiserschnitt" to "Kaiserschnitt", "bauchop" to "Andere Bauch-OP")
    val DONE = linkedMapOf("zoel" to "Zöliakie-Test", "spiegel" to "Darmspiegelung", "blut" to "Blutbild", "calpro" to "Calprotectin im Stuhl", "h2" to "H2-Atemtest", "ultra" to "Ultraschall", "erreger" to "Stuhl auf Erreger/Parasiten")
    val FAM = linkedMapOf("krebs" to "Darmkrebs", "pankreaskrebs" to "Bauchspeicheldrüsenkrebs", "magenkrebs" to "Magenkrebs", "ced" to "Crohn / Colitis",
        "zoel" to "Zöliakie", "pankreatitis" to "Bauchspeicheldrüsenentzündung", "dm1" to "Diabetes Typ 1", "dm2" to "Diabetes Typ 2", "rds" to "Reizdarm")
    val SYM = linkedMapOf("gewicht" to "Ungewollter Gewichtsverlust", "nacht" to "Nächtliche Beschwerden", "fieber" to "Fieber", "anaemie" to "Blutarmut",
        "schlucken" to "Schluckbeschwerden", "erbrechen" to "Wiederholtes Erbrechen")
    val SUBTYPES = linkedMapOf("" to "unbekannt", "D" to "RDS-D (Durchfall)", "C" to "RDS-O (Verstopfung)", "M" to "RDS-M (gemischt)", "U" to "RDS-U")

    val COMMON_MEDS = listOf("Butylscopolamin (Buscopan)", "Mebeverin (Duspatal)", "Pfefferminzöl-Kapseln", "Loperamid", "Flohsamenschalen", "Macrogol",
        "Simeticon (Lefax)", "Iberogast", "Probiotikum", "Amitriptylin", "Pantoprazol", "Ibuprofen", "Metformin", "Magnesium", "Eisen", "L-Thyroxin", "Antibiotikum", "Laktase-Tabletten")

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private val MEDFX = listOf(
        r("metformin") to "Metformin verursacht häufig Durchfall und Blähungen.",
        r("magnesium") to "Magnesium wirkt abführend, besonders in höherer Dosis.",
        r("antibiot|amoxi|cipro|doxy|clinda|cefur|azithro") to "Antibiotika können die Darmflora stören und Durchfall auslösen.",
        r("ibuprofen|diclofenac|naproxen|aspirin|\\bass\\b") to "Schmerzmittel wie Ibuprofen (NSAR) können Magen und Darm reizen.",
        r("eisen|ferro") to "Eisenpräparate können Verstopfung, Bauchschmerzen und dunklen Stuhl verursachen.",
        r("tramadol|tilidin|morphin|oxycodon|codein|hydromorphon|fentanyl") to "Opioide verursachen sehr häufig Verstopfung.",
        r("pantoprazol|omeprazol|esomeprazol|lansoprazol|rabeprazol") to "Magenschutz (PPI) kann bei Dauergebrauch Durchfall und Blähungen begünstigen.",
        r("sertralin|citalopram|escitalopram|fluoxetin|paroxetin|venlafaxin") to "Antidepressiva dieser Gruppe beeinflussen oft die Verdauung, meist in Richtung Durchfall.",
        r("amitriptylin") to "Amitriptylin wird bei Reizdarm in niedriger Dosis eingesetzt und kann verstopfen.",
        r("loperamid|imodium") to "Loperamid bremst Durchfall. Bei Dauereinnahme mit Ärztin oder Arzt abstimmen.",
        r("flohsamen|psyllium") to "Flohsamenschalen werden in der Reizdarm-Leitlinie empfohlen. Viel trinken.",
        r("butylscopolamin|buscopan|mebeverin|duspatal|pfefferminz") to "Krampflösend, wird bei Reizdarm-Schmerzen eingesetzt.",
        r("thyrox|levothyrox|euthyrox") to "Eine Über- oder Unterfunktion der Schilddrüse verändert die Verdauung. Werte prüfen lassen.",
        r("macrogol|movicol|bisacodyl|dulcolax|natriumpicosulfat|laxoberal") to "Abführmittel: Wirkung beim Bewerten der Stuhlform mitdenken.",
        r("lactulose") to "Lactulose ist ein Zucker, der Blähungen verstärken kann.",
        r("semaglutid|ozempic|wegovy|liraglutid|tirzepatid|mounjaro") to "GLP-1-Mittel verursachen häufig Übelkeit, Durchfall oder Verstopfung.",
        r("kortison|prednisolon|cortison") to "Kortison kann Magen und Darm reizen.",
        r("sorbit|xylit") to "Zuckeralkohole in Arzneien (Säfte, Lutschtabletten) können Durchfall auslösen.",
    )
    fun medEffect(name: String): String? = MEDFX.firstOrNull { it.first.containsMatchIn(name) }?.second
}
