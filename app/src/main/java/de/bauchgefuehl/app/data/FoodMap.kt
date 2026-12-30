package de.bauchgefuehl.app.data

/**
 * Übersetzt die englischen Gerichtsnamen der Offline-Fotoerkennung (2023 Gerichte)
 * in deutsche Lebensmittel mit Richtwerten. Regeln von speziell nach allgemein.
 */
object FoodMap {
    private fun d(n: String, k: Int, p: Int, fat: Double, carb: Double, sugar: Double, prot: Double, vararg t: String) =
        K.Food(n, k.toDouble(), p.toDouble(), fat, t.toList(), carb, sugar, prot)
    private fun base(n: String) = K.FOODS.first { it.name == n }

    /** Gerichte, die es in der Lebensmittelliste noch nicht gibt (pro 100 g, Portion in g). */
    val DISHES = listOf(
        d("Hotdog", 250, 150, 14.0, 21.0, 4.0, 10.0, "weizen", "fett"),
        d("Schnitzel paniert", 230, 180, 12.0, 12.0, 1.0, 19.0, "weizen", "fett"),
        d("Lasagne", 150, 400, 7.0, 13.0, 3.0, 8.0, "weizen", "laktose", "fruktan"),
        d("Nudeln mit Tomatensoße", 130, 350, 3.0, 21.0, 4.0, 4.5, "weizen", "fruktan"),
        d("Spaghetti aglio e olio", 200, 300, 8.0, 26.0, 1.0, 6.0, "weizen", "fruktan"),
        d("Spaghetti Carbonara", 190, 350, 9.0, 20.0, 1.0, 8.0, "weizen", "laktose", "fett"),
        d("Käsenudeln", 165, 300, 7.0, 18.0, 3.0, 7.0, "weizen", "laktose"),
        d("Ravioli", 180, 250, 6.0, 25.0, 2.0, 7.0, "weizen", "laktose"),
        d("Käsespätzle", 200, 350, 9.0, 21.0, 1.0, 9.0, "weizen", "laktose", "fruktan", "fett"),
        d("Maultaschen", 180, 250, 7.0, 22.0, 2.0, 8.0, "weizen", "fruktan"),
        d("Knödel", 140, 200, 2.0, 27.0, 1.0, 4.0, "weizen"),
        d("Gnocchi", 150, 250, 2.0, 30.0, 1.0, 4.0, "weizen"),
        d("Germknödel", 270, 200, 8.0, 43.0, 15.0, 6.0, "weizen", "laktose"),
        d("Gulasch", 120, 300, 6.0, 4.0, 2.0, 13.0, "fruktan", "scharf"),
        d("Sauerbraten", 160, 250, 6.0, 6.0, 4.0, 21.0, "fruktan"),
        d("Leberkäse", 290, 150, 25.0, 1.0, 0.5, 14.0, "fett"),
        d("Frikadellen", 250, 150, 17.0, 8.0, 1.0, 16.0, "weizen", "fruktan", "fett"),
        d("Kartoffelpüree", 95, 250, 4.0, 13.0, 1.5, 2.0, "laktose"),
        d("Ofenkartoffel", 95, 300, 0.1, 21.0, 1.0, 2.5),
        d("Bratkartoffeln", 150, 250, 7.0, 19.0, 1.0, 2.5, "fett"),
        d("Gemischter Salat", 60, 250, 4.0, 4.0, 3.0, 1.5),
        d("Griechischer Salat", 110, 300, 9.0, 4.0, 3.0, 4.0, "fruktan"),
        d("Nudelsalat", 180, 200, 10.0, 18.0, 3.0, 5.0, "weizen", "fett"),
        d("Obstsalat", 55, 200, 0.3, 12.0, 11.0, 0.7, "fruktose"),
        d("Gemüsesuppe", 45, 350, 1.5, 6.0, 3.0, 1.5, "fruktan"),
        d("Erbsensuppe", 80, 350, 2.0, 10.0, 2.0, 5.0, "gos", "fruktan"),
        d("Zwiebelsuppe", 70, 350, 3.0, 8.0, 4.0, 3.0, "fruktan", "weizen", "laktose"),
        d("Miso-Suppe", 30, 250, 1.0, 3.0, 1.0, 2.5, "gos"),
        d("Nudelsuppe", 60, 500, 2.0, 7.0, 1.0, 4.0, "weizen", "fruktan"),
        d("Eintopf", 90, 400, 3.0, 8.0, 2.0, 7.0, "fruktan"),
        d("Curry mit Reis", 140, 400, 5.0, 17.0, 3.0, 7.0, "scharf", "fruktan"),
        d("Butter Chicken", 150, 350, 8.0, 7.0, 3.0, 13.0, "laktose", "fruktan", "fett"),
        d("Gebratener Reis", 165, 300, 6.0, 22.0, 1.0, 5.0, "fruktan"),
        d("Paella", 150, 350, 5.0, 18.0, 1.0, 8.0, "fruktan"),
        d("Risotto", 140, 300, 5.0, 19.0, 1.0, 4.0, "laktose", "fruktan"),
        d("Milchreis", 120, 250, 3.0, 20.0, 9.0, 3.5, "laktose"),
        d("Veggie-Burger", 220, 230, 9.0, 25.0, 5.0, 9.0, "weizen", "gos", "fruktan"),
        d("Gyros", 220, 300, 13.0, 9.0, 2.0, 17.0, "fett", "fruktan"),
        d("Falafel", 330, 150, 18.0, 31.0, 2.0, 13.0, "gos", "fruktan", "fett"),
        d("Burrito", 200, 300, 8.0, 23.0, 2.0, 9.0, "weizen", "gos", "scharf", "fruktan"),
        d("Tacos", 220, 200, 11.0, 20.0, 2.0, 10.0, "scharf", "fruktan", "fett"),
        d("Nachos mit Käse", 340, 150, 19.0, 34.0, 2.0, 8.0, "fett", "laktose", "scharf"),
        d("Quesadilla", 280, 200, 14.0, 26.0, 2.0, 12.0, "weizen", "laktose", "fett"),
        d("Sandwich", 230, 200, 9.0, 26.0, 4.0, 11.0, "weizen"),
        d("Käsetoast", 300, 150, 15.0, 28.0, 3.0, 13.0, "weizen", "laktose", "fett"),
        d("Arme Ritter (French Toast)", 230, 150, 10.0, 26.0, 8.0, 8.0, "weizen", "laktose"),
        d("Bagel", 260, 90, 1.5, 50.0, 5.0, 10.0, "weizen"),
        d("Brezel", 270, 80, 2.0, 55.0, 1.0, 8.0, "weizen"),
        d("Omelett", 155, 150, 11.0, 1.0, 1.0, 11.0),
        d("Eier Benedict", 230, 250, 17.0, 10.0, 1.0, 11.0, "weizen", "fett"),
        d("Pfannkuchen", 220, 150, 8.0, 29.0, 7.0, 7.0, "weizen", "laktose"),
        d("Waffeln", 300, 100, 14.0, 37.0, 12.0, 7.0, "weizen", "laktose", "fett"),
        d("Haferbrei", 90, 300, 2.0, 13.0, 4.0, 3.5, "laktose"),
        d("Frozen Joghurt", 160, 150, 4.0, 27.0, 23.0, 4.0, "laktose"),
        d("Käsekuchen", 300, 120, 18.0, 26.0, 20.0, 7.0, "weizen", "laktose", "fett"),
        d("Apfelkuchen", 250, 130, 11.0, 35.0, 18.0, 3.0, "weizen", "fruktose", "fett"),
        d("Apfelstrudel", 230, 150, 9.0, 34.0, 16.0, 3.0, "weizen", "fruktose"),
        d("Obstkuchen", 240, 130, 10.0, 34.0, 18.0, 3.0, "weizen", "fett"),
        d("Schokoladenkuchen", 410, 100, 22.0, 48.0, 35.0, 5.0, "weizen", "laktose", "fett"),
        d("Muffin", 380, 90, 18.0, 50.0, 28.0, 5.0, "weizen", "laktose", "fett"),
        d("Donut", 420, 70, 23.0, 47.0, 20.0, 5.0, "weizen", "fett"),
        d("Kekse", 480, 30, 23.0, 62.0, 32.0, 6.0, "weizen", "fett"),
        d("Pudding", 110, 150, 3.0, 18.0, 14.0, 3.0, "laktose"),
        d("Quiche", 260, 180, 18.0, 15.0, 2.0, 9.0, "weizen", "laktose", "fett", "fruktan"),
        d("Fleischpastete", 280, 200, 17.0, 22.0, 2.0, 10.0, "weizen", "fett"),
        d("Raclette", 240, 300, 14.0, 15.0, 1.0, 13.0, "fett"),
        d("Steak", 200, 200, 11.0, 0.0, 0.0, 25.0),
        d("Tatar", 140, 150, 6.0, 1.0, 0.5, 20.0, "fruktan"),
        d("Brathähnchen", 190, 250, 11.0, 0.0, 0.0, 23.0),
        d("Frittiertes Hähnchen", 270, 150, 16.0, 13.0, 0.5, 19.0, "weizen", "fett"),
        d("Fisch gebraten", 230, 200, 12.0, 14.0, 0.5, 16.0, "weizen", "fett"),
        d("Garnelen", 120, 150, 4.0, 1.0, 0.0, 20.0),
        d("Teigtaschen (Dumplings)", 220, 200, 8.0, 28.0, 2.0, 9.0, "weizen", "fruktan"),
        d("Frühlingsrollen", 250, 150, 13.0, 27.0, 3.0, 6.0, "weizen", "fett", "fruktan"),
        d("Speck gebraten", 500, 30, 42.0, 1.0, 0.0, 30.0, "fett"),
        d("Auflauf (Moussaka, Gratin)", 140, 350, 8.0, 9.0, 3.0, 8.0, "laktose", "fruktan"),
        d("Meeresfrüchte", 90, 200, 1.5, 2.0, 0.0, 17.0),
    )
    private val ALL = (DISHES + K.FOODS).associateBy { it.name }
    fun food(name: String) = ALL[name] ?: error("Unbekannt: $name")

    private val RULES: List<Pair<Regex, String>> = listOf(
        // sehr spezifisch
        "currywurst" to "Currywurst", "hot ?dog|corn dog|chili dog|cheese dog|bagel dog|frankfurter" to "Hotdog",
        "schnitzel|cordon bleu|tonkatsu|milanesa" to "Schnitzel paniert", "lasagn" to "Lasagne",
        "bolognese" to "Spaghetti Bolognese", "carbonara" to "Spaghetti Carbonara", "aglio e olio" to "Spaghetti aglio e olio",
        "macaroni and cheese|mac and cheese|käsespätzle|kasnocken" to "Käsenudeln", "spätzle" to "Käsespätzle",
        "maultasche" to "Maultaschen", "germknödel" to "Germknödel", "gnocchi" to "Gnocchi", "knödel|kloß|klöße" to "Knödel",
        "ravioli|tortellini|agnolotti|cannelloni|manicotti" to "Ravioli", "moussaka|pastitsio|gratin|casserole|auflauf" to "Auflauf (Moussaka, Gratin)", "goulash|gulasch|paprikash" to "Gulasch", "sauerbraten" to "Sauerbraten",
        "leberkäse|meatloaf" to "Leberkäse", "meatball|frikadell|bulette|köfte|kofta" to "Frikadellen",
        "mashed potato|colcannon" to "Kartoffelpüree", "baked potato|potato skins|jacket potato" to "Ofenkartoffel",
        "home fries|potato wedges|potatoes o'brien|hash brown|rösti|bratkartoffel|salt potatoes" to "Bratkartoffeln",
        "fries|chips and fish|fish and chips" to "Pommes frites", "potato salad|kartoffelsalat" to "Kartoffelsalat",
        "potato chips|crisps" to "Chips", "greek salad|horiatiki" to "Griechischer Salat", "pasta salad|macaroni salad" to "Nudelsalat",
        "fruit salad|ambrosia" to "Obstsalat", "pea soup|split pea" to "Erbsensuppe", "onion soup" to "Zwiebelsuppe",
        "miso soup" to "Miso-Suppe", "tomato soup" to "Tomatensuppe", "lentil soup|\\bdal\\b|dhal|daal" to "Linsensuppe",
        "noodle soup|ramen|pho\\b|udon|laksa|wonton noodles|crossing-the-bridge" to "Nudelsuppe",
        "butter chicken|tikka masala|chicken makhani|korma" to "Butter Chicken",
        "chili con carne|cincinnati chili" to "Chili con Carne", "rice pudding|milchreis|arroz con leche|kheer" to "Milchreis",
        "paella" to "Paella", "risotto" to "Risotto", "biryani|fried rice|pilaf|pilau|nasi goreng|jollof" to "Gebratener Reis",
        "white rice|steamed rice|boiled rice" to "Reis gekocht", "sushi|maki|nigiri|onigiri" to "Sushi",
        "veggie burger|black bean burger" to "Veggie-Burger", "burger|hamburger" to "Burger",
        "pizza|calzone|flammkuchen|tarte flambée" to "Pizza Margherita",
        "döner|doner|shawarma" to "Döner", "gyros|souvlaki|kebab" to "Gyros", "falafel" to "Falafel", "hummus" to "Hummus",
        "burrito|chimichanga|enchilada" to "Burrito", "taco" to "Tacos", "nachos" to "Nachos mit Käse", "quesadilla" to "Quesadilla",
        "french toast|pain perdu|arme ritter" to "Arme Ritter (French Toast)",
        "grilled cheese|cheese sandwich|croque.m|cheese toast|toastie" to "Käsetoast", "sandwich|sub\\b|panini|club" to "Sandwich",
        "bagel" to "Bagel", "pretzel|brezel" to "Brezel", "croissant" to "Croissant",
        "eggs benedict|eggs sardou|eggs neptune" to "Eier Benedict", "omelet|frittata|tortilla española|spanish omelette|omurice" to "Omelett",
        "scrambled egg|rührei" to "Rührei", "pancake|crêpe|crepe|blini|kaiserschmarrn|pfannkuchen" to "Pfannkuchen",
        "waffle" to "Waffeln", "muesli|müsli|granola" to "Müsli mit Trockenobst", "porridge|oatmeal|congee|jook" to "Haferbrei",
        "frozen yogurt" to "Frozen Joghurt", "yogurt|yoghurt|skyr" to "Joghurt natur",
        "ice cream|gelato|sundae|banana split|sorbet|semifreddo" to "Eis",
        "cheesecake|käsekuchen" to "Käsekuchen", "apple strudel|strudel" to "Apfelstrudel",
        "apple pie|apple cake|apple crisp|apple crumble|tarte tatin|apple dumpling|apfelkuchen" to "Apfelkuchen",
        "brownie|choco pie|chocolate cake|sachertorte|devil's food|mud pie|black forest|schwarzwälder|german chocolate" to "Schokoladenkuchen",
        "muffin|cupcake" to "Muffin", "doughnut|donut|krapfen|berliner|beignet|churro" to "Donut",
        "cookie|biscuit|shortbread|macaron|lebkuchen" to "Kekse",
        "(chocolate|vanilla|banana|tapioca|mango|pistachio|butterscotch) pudding|panna cotta|crème brûlée|creme brulee|flan\\b" to "Pudding",
        "quiche" to "Quiche", "pot pie|meat pie|pork pie|scotch pie|rabbit pie|shepherd's pie|cottage pie|pasty|empanada" to "Fleischpastete",
        "raclette|fondue" to "Raclette", "tartare|tatar" to "Tatar",
        "fried chicken|chicken nugget|chicken finger|chicken tender|popcorn chicken|karaage|hot chicken|chicken fried" to "Frittiertes Hähnchen",
        "crab cake|fish cake|clam cake|fried fish|fish finger|fish stick|fish fry|battered fish" to "Fisch gebraten",
        "salmon|lachs" to "Lachs", "shrimp|prawn|scampi" to "Garnelen",
        "dumpling|pierogi|wonton|gyoza|momo|jiaozi|pelmeni|mandu|bao" to "Teigtaschen (Dumplings)",
        "spring roll|egg roll|samosa" to "Frühlingsrollen", "bacon" to "Speck gebraten",
        "bratwurst|sausage|wurst|kielbasa|chorizo" to "Bratwurst",
        "pad thai|chow mein|lo mein|yakisoba|noodles|mie goreng|stir.fr" to "Asia-Nudeln (Wok)",
        "spaghetti|pasta|penne|fettuccine|linguine|tagliatelle|rigatoni|macaroni|carbonara" to "Nudeln mit Tomatensoße",
        "tofu" to "Tofu", "deviled egg|tea egg|soy egg|boiled egg|century egg" to "Ei",
        "chicken wing|buffalo wing|hot wings" to "Frittiertes Hähnchen", "bacalhau|bacalao|stockfisch" to "Fisch gebraten",
        "crab|lobster|squid|calamar|oyster|mussel|clam|octopus|seafood|scallop|langoust" to "Meeresfrüchte",
        "jamón|jamon|prosciutto|\\bham\\b|schinken" to "Kochschinken", "pepperoni|salami" to "Salami",
        "paneer|tom yum|tom kha|kaeng|gaeng" to "Curry mit Reis", "aloo" to "Bratkartoffeln", "huevos" to "Omelett",
        "nasi|arroz|khao|congri" to "Gebratener Reis", "baked beans|refried beans|beans\\b|feijão|frijoles" to "Kidneybohnen",
        // Gruppen
        "caldo|soto\\b|sopa|zuppa|potage|velouté|consommé" to "Gemüsesuppe", "cocido|feijoada|guiso|estofado|chakapuli" to "Eintopf",
        "soup|broth|chowder|bisque|gazpacho|borscht|minestrone" to "Gemüsesuppe",
        "stew|eintopf|ragout|ragù|casserole|tagine|cassoulet|hotpot|hot pot" to "Eintopf",
        "curry|masala|vindaloo|massaman|phanaeng|rendang" to "Curry mit Reis",
        "salad(e|s)?\\b|salat|slaw" to "Gemischter Salat",
        "cheesecake" to "Käsekuchen", "pie|tart|cobbler|crumble|crisp\\b" to "Obstkuchen",
        "cake|torte|gâteau|gateau|kuchen|roll cake|swiss roll|stollen" to "Kuchen",
        "steak|beef|roast|schweinebraten|brisket|ribs\\b" to "Steak",
        "chicken|hähnchen|hendl|poulet|duck" to "Brathähnchen",
        "fish|cod\\b|trout|herring|mackerel|tuna" to "Fisch gebraten",
        "omelette|egg" to "Omelett", "rice" to "Gebratener Reis",
        "toast" to "Toastbrot", "rye bread|pumpernickel|wholegrain|whole wheat" to "Vollkornbrot",
        "torta|bolo\\b|tarta|pastel\\b|kek\\b" to "Kuchen", "pastry|puff\\b|danish" to "Croissant",
        "\\bpollo\\b|ayam|\\bgai\\b|frango" to "Brathähnchen", "pork|veal|schwein|kalb|carne|lamb|mutton|meat" to "Steak",
        "bread|\\bbun\\b|roll\\b|roti|paratha|naan|\\bpita\\b|flatbread|focaccia|baguette|ciabatta|brötchen|semmel" to "Weizenbrötchen",
    ).map { (r, n) -> Regex(r, RegexOption.IGNORE_CASE) to n }

    /** Deutsches Lebensmittel zum englischen Gerichtsnamen oder null, wenn unbekannt. */
    fun map(label: String): K.Food? = RULES.firstOrNull { it.first.containsMatchIn(label) }?.second?.let { food(it) }

    data class Suggestion(val name: String, val conf: Float, val labels: List<String>, val food: K.Food?)

    /**
     * Aus den Treffern (Name, Sicherheit 0–1) werden bis zu [max] Vorschläge: gleiche deutsche Gerichte
     * zusammengefasst, Unbekanntes mit englischem Namen.
     */
    /** Verwandte Gerichte, die auf einem Teller dasselbe meinen (z. B. verschiedene Kartoffel-Treffer). */
    private val FAMILY = listOf(Regex("(?i)kartoffel|pommes"), Regex("(?i)nudel|spaghetti|pasta"), Regex("(?i)salat(?!.*(kartoffel|nudel))"))

    /**
     * Mehrere Bildausschnitte eines Tellers: Jeder Ausschnitt liefert eigene Treffer. Ein Gericht zählt umso mehr,
     * je sicherer es in einem Ausschnitt ist und in je mehr Ausschnitten es vorkommt. So werden auch Beilagen erkannt
     * (Fisch und Bratkartoffeln statt nur „Schnitzel“ fürs ganze Bild). Verwandte Treffer werden zusammengefasst.
     */
    fun suggestCrops(crops: List<List<Pair<String, Float>>>, max: Int = 5): List<Suggestion> {
        if (crops.isEmpty()) return emptyList()
        val per = crops.map { c -> val m = mutableMapOf<String, Float>()
            c.filter { it.first.isNotBlank() && it.first != "__background__" && it.second > 0f }.forEach { (l, p) -> val k = map(l)?.name ?: l; m[k] = minOf(1f, (m[k] ?: 0f) + p) }; m }
        val labels = mutableMapOf<String, MutableList<String>>()
        crops.flatten().sortedByDescending { it.second }.forEach { (l, _) -> if (l.isNotBlank() && l != "__background__") labels.getOrPut(map(l)?.name ?: l) { mutableListOf() }.let { if (l !in it) it += l } }
        val score = per.flatMap { it.keys }.toSet().associateWith { k -> per.maxOf { it[k] ?: 0f } * 0.5f + per.sumOf { (it[k] ?: 0f).toDouble() }.toFloat() / per.size * 1.5f }.toMutableMap()
        // Verwandte zusammenfassen: der stärkste behält den Platz und bekommt die Punkte der anderen
        FAMILY.forEach { rx -> val fam = score.keys.filter { rx.containsMatchIn(it) }.sortedByDescending { score[it] }
            if (fam.size > 1) { val top = fam.first(); fam.drop(1).forEach { k -> score[top] = score[top]!! + score[k]!!; labels[top]?.addAll(labels[k].orEmpty()); score.remove(k) } } }
        return score.entries.sortedByDescending { it.value }.take(max).map { (k, v) -> Suggestion(k, v.coerceAtMost(1f), labels[k].orEmpty(), map(labels[k]?.firstOrNull() ?: k) ?: ALL[k]) }
    }

    fun suggest(guesses: List<Pair<String, Float>>, max: Int = 5): List<Suggestion> {
        val groups = linkedMapOf<String, MutableList<Pair<String, Float>>>()
        val foods = mutableMapOf<String, K.Food?>()
        guesses.filter { it.first.isNotBlank() && it.first != "__background__" && it.second > 0f }.sortedByDescending { it.second }.forEach { g ->
            val f = map(g.first)
            val key = f?.name ?: g.first
            foods[key] = f
            groups.getOrPut(key) { mutableListOf() } += g
        }
        return groups.map { (k, l) -> Suggestion(k, l.sumOf { it.second.toDouble() }.toFloat().coerceAtMost(1f), l.map { it.first }, foods[k]) }
            .sortedWith(compareByDescending<Suggestion> { it.conf }).take(max)
    }
}
