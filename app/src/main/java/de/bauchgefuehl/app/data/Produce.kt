package de.bauchgefuehl.app.data

/**
 * Obst und Gemüse pur: Nährwerte pro 100 g essbarem Anteil (gerundete Richtwerte nach deutschen
 * Nährwerttabellen), übliche Stückgewichte und andere Namen, unter denen man sie sucht.
 * FODMAP-Stichwörter nur, wo die Lage gut belegt ist; Mengen-Schwellen stehen in [Fodmap].
 */
object Produce {
    data class P(val food: K.Food, val aliases: List<String>, val pieces: List<Portions.Portion>)

    private fun p(name: String, kcal: Int, fat: Double, carb: Double, sugar: Double, protein: Double, portion: Int,
                  tags: List<String> = emptyList(), aliases: List<String> = emptyList(), vararg pieces: Portions.Portion) =
        P(K.Food(name, kcal.toDouble(), portion.toDouble(), fat, tags, carb, sugar, protein), aliases, pieces.toList())
    private fun st(one: String, g: Int, many: String = one) = Portions.Portion(one, many, g.toDouble())
    private fun hv(g: Int) = st("Handvoll", g)
    private fun schale(g: Int) = st("Schale", g, "Schalen")

    val ALL: List<P> = listOf(
        // Bananen nach Reifegrad: je reifer, desto mehr Zucker (Stärke wird zu Zucker) und mehr Fruktane
        p("Banane (grün/unreif)", 90, 0.2, 22.0, 7.0, 1.1, 120, emptyList(), listOf("grüne Banane", "unreife Banane"), st("Banane", 120, "Bananen")),
        p("Banane (braun gepunktet)", 93, 0.2, 21.0, 19.0, 1.1, 120, emptyList(), listOf("überreife Banane", "braune Banane", "Banane gepunktet", "sehr reif"), st("Banane", 120, "Bananen")),
        // Exotisches und Obst, das in der Grundliste fehlte
        p("Litschi", 66, 0.4, 16.5, 15.0, 0.8, 100, listOf("polyole"), listOf("Litchi", "Lychee", "Lichi"), st("Litschi", 10, "Litschis"), hv(60)),
        p("Physalis", 53, 0.7, 11.0, 10.0, 1.9, 50, emptyList(), listOf("Kapstachelbeere", "Andenbeere", "Goldbeere", "Ananaskirsche"), st("Physalis", 5, "Physalis"), hv(50)),
        p("Ananas", 55, 0.2, 12.4, 12.0, 0.5, 140, emptyList(), listOf("Pineapple"), st("Scheibe", 80, "Scheiben"), schale(150)),
        p("Papaya", 40, 0.1, 9.0, 8.0, 0.5, 150, emptyList(), emptyList(), st("halbe Papaya", 150, "halbe Papayas"), schale(150)),
        p("Maracuja", 97, 0.4, 13.0, 11.0, 2.4, 40, emptyList(), listOf("Passionsfrucht", "Passionfruit"), st("Maracuja (Fruchtfleisch)", 20, "Maracujas (Fruchtfleisch)")),
        p("Granatapfel", 74, 1.2, 16.6, 13.7, 1.7, 50, emptyList(), listOf("Granatapfelkerne"), st("EL Kerne", 12, "EL Kerne"), st("halber Granatapfel (Kerne)", 100, "halbe Granatäpfel (Kerne)")),
        p("Feige (frisch)", 70, 0.3, 13.0, 13.0, 1.3, 50, listOf("fruktan"), listOf("Feigen"), st("Feige", 50, "Feigen")),
        p("Kaki", 70, 0.3, 16.0, 16.0, 0.6, 200, emptyList(), listOf("Sharonfrucht", "Persimone", "Khaki"), st("Kaki", 200, "Kakis")),
        p("Drachenfrucht", 57, 0.4, 13.0, 8.0, 1.2, 150, emptyList(), listOf("Pitaya", "Pitahaya"), st("halbe Drachenfrucht", 150, "halbe Drachenfrüchte")),
        p("Guave", 68, 1.0, 14.0, 9.0, 2.6, 100, emptyList(), listOf("Guava"), st("Guave", 100, "Guaven")),
        p("Sternfrucht", 31, 0.3, 4.0, 4.0, 1.0, 90, emptyList(), listOf("Karambole", "Karambola"), st("Sternfrucht", 90, "Sternfrüchte")),
        p("Kumquat", 71, 0.9, 16.0, 9.0, 1.9, 60, emptyList(), listOf("Zwergorange"), st("Kumquat", 20, "Kumquats")),
        p("Rambutan", 82, 0.2, 20.0, 18.0, 0.7, 80, emptyList(), emptyList(), st("Rambutan", 12, "Rambutans")),
        p("Mandarine", 46, 0.3, 10.0, 10.0, 0.7, 60, emptyList(), listOf("Clementine", "Klementine", "Satsuma"), st("Mandarine", 60, "Mandarinen")),
        p("Grapefruit", 38, 0.1, 7.5, 7.0, 0.6, 150, emptyList(), listOf("Pampelmuse", "Pomelo"), st("halbe Grapefruit", 150, "halbe Grapefruits")),
        p("Zitrone", 35, 0.6, 3.0, 2.5, 0.7, 10, emptyList(), listOf("Zitronensaft"), st("EL Saft", 10, "EL Saft"), st("Zitrone", 60, "Zitronen")),
        p("Limette", 30, 0.2, 2.0, 1.7, 0.7, 10, emptyList(), listOf("Limettensaft", "Limone"), st("EL Saft", 10, "EL Saft"), st("Limette", 45, "Limetten")),
        p("Pfirsich", 41, 0.1, 9.0, 8.5, 0.8, 130, listOf("polyole"), emptyList(), st("Pfirsich", 130, "Pfirsiche")),
        p("Nektarine", 44, 0.1, 10.0, 8.5, 1.0, 130, listOf("polyole"), emptyList(), st("Nektarine", 130, "Nektarinen")),
        p("Pflaumen", 47, 0.2, 10.0, 10.0, 0.6, 105, listOf("polyole"), listOf("Zwetschgen", "Zwetschen"), st("Pflaume", 35, "Pflaumen")),
        p("Mirabellen", 60, 0.2, 14.0, 14.0, 0.7, 75, listOf("polyole"), emptyList(), st("Mirabelle", 15, "Mirabellen")),
        p("Aprikose", 43, 0.1, 8.5, 8.5, 0.9, 80, listOf("polyole"), listOf("Marille"), st("Aprikose", 40, "Aprikosen")),
        p("Kirschen", 62, 0.3, 13.0, 13.0, 0.9, 80, listOf("fruktose", "polyole"), listOf("Süßkirschen", "Sauerkirschen"), st("Kirsche", 7, "Kirschen"), hv(80)),
        p("Himbeeren", 36, 0.3, 4.8, 4.5, 1.3, 80, emptyList(), emptyList(), hv(80), schale(125)),
        p("Brombeeren", 43, 1.0, 6.0, 5.0, 1.2, 80, listOf("polyole"), emptyList(), hv(80), schale(125)),
        p("Johannisbeeren", 33, 0.2, 5.0, 5.0, 1.1, 80, emptyList(), listOf("Ribisel", "Träubchen"), hv(80)),
        p("Stachelbeeren", 37, 0.2, 7.0, 7.0, 0.8, 80, emptyList(), emptyList(), hv(80)),
        p("Honigmelone", 54, 0.1, 12.0, 12.0, 0.9, 200, emptyList(), listOf("Galiamelone", "Zuckermelone"), st("Scheibe", 200, "Scheiben")),
        p("Cantaloupe-Melone", 34, 0.2, 8.0, 8.0, 0.8, 200, emptyList(), listOf("Netzmelone", "Charentais"), st("Scheibe", 200, "Scheiben")),
        p("Avocado", 165, 15.0, 2.0, 0.3, 2.0, 70, listOf("polyole"), emptyList(), st("halbe Avocado", 70, "halbe Avocados"), st("Avocado", 140, "Avocados")),
        p("Rhabarber", 21, 0.1, 1.4, 1.0, 0.6, 150, emptyList(), emptyList(), st("Stange", 80, "Stangen")),
        // Gemüse
        p("Cherrytomaten", 18, 0.2, 2.6, 2.6, 1.0, 100, emptyList(), listOf("Kirschtomaten", "Cocktailtomaten", "Datteltomaten", "Strauchtomaten"), st("Cherrytomate", 15, "Cherrytomaten"), hv(100)),
        p("Aubergine", 24, 0.2, 2.5, 2.4, 1.2, 150, emptyList(), listOf("Melanzani"), st("Aubergine", 250, "Auberginen")),
        p("Kürbis (Hokkaido)", 63, 0.6, 12.6, 5.0, 1.7, 200, emptyList(), listOf("Hokkaido", "Kürbis"), st("Beilage", 200, "Beilagen")),
        p("Spargel", 20, 0.1, 2.0, 1.9, 2.2, 200, listOf("fruktan", "fruktose"), listOf("Spargelstangen", "grüner Spargel"), st("Stange", 20, "Stangen")),
        p("Fenchel", 25, 0.3, 3.0, 3.0, 2.4, 150, emptyList(), emptyList(), st("Knolle", 250, "Knollen")),
        p("Staudensellerie", 15, 0.2, 2.0, 1.8, 0.7, 80, listOf("polyole"), listOf("Stangensellerie", "Selleriestange"), st("Stange", 40, "Stangen")),
        p("Radieschen", 15, 0.1, 2.0, 2.0, 1.0, 50, emptyList(), emptyList(), st("Radieschen", 10, "Radieschen")),
        p("Rote Bete (gekocht)", 43, 0.1, 8.5, 8.0, 1.6, 100, emptyList(), listOf("Rote Beete", "Rote Rübe", "Randen"), st("Knolle", 100, "Knollen")),
        p("Süßkartoffel", 86, 0.1, 20.0, 4.2, 1.6, 200, listOf("polyole"), listOf("Batate"), st("Süßkartoffel", 250, "Süßkartoffeln")),
        p("Mais (Zuckermais)", 90, 1.2, 16.0, 3.2, 3.3, 80, listOf("polyole"), listOf("Maiskolben", "Zuckermais"), st("EL", 20), st("Maiskolben", 150, "Maiskolben")),
        p("Erbsen (grün)", 80, 0.4, 12.0, 5.0, 6.0, 80, listOf("gos", "fruktan"), listOf("Zuckerschoten", "Erbsen"), st("EL", 20)),
        p("Grüne Bohnen", 30, 0.2, 5.0, 1.7, 2.0, 150, emptyList(), listOf("Brechbohnen", "Prinzessbohnen", "Buschbohnen"), st("Beilage", 150, "Beilagen")),
        p("Kohlrabi", 27, 0.1, 4.0, 3.8, 2.0, 150, emptyList(), emptyList(), st("Knolle", 300, "Knollen")),
        p("Mangold", 20, 0.2, 1.5, 1.1, 1.8, 150, emptyList(), emptyList(), st("Beilage", 150, "Beilagen")),
        p("Rucola", 25, 0.7, 2.0, 2.0, 2.6, 30, emptyList(), listOf("Rauke"), hv(20)),
        p("Feldsalat", 14, 0.4, 0.7, 0.5, 1.8, 50, emptyList(), listOf("Rapunzel", "Nüsslisalat"), hv(25)),
        p("Eisbergsalat", 14, 0.1, 2.0, 2.0, 0.9, 80, emptyList(), emptyList(), st("Schale", 80, "Schalen")),
        p("Chinakohl", 13, 0.2, 1.2, 1.2, 1.2, 150, emptyList(), emptyList(), st("Beilage", 150, "Beilagen")),
        p("Pak Choi", 13, 0.2, 2.0, 1.2, 1.5, 150, emptyList(), listOf("Pak Choy", "Bok Choy"), st("Staude", 100, "Stauden")),
        p("Grünkohl", 49, 0.9, 2.5, 2.0, 4.3, 200, listOf("ballast"), listOf("Braunkohl"), st("Beilage", 200, "Beilagen")),
        p("Pastinake", 75, 0.4, 12.0, 5.0, 1.3, 150, emptyList(), emptyList(), st("Pastinake", 150, "Pastinaken")),
        p("Frühlingszwiebel", 32, 0.2, 5.0, 2.3, 1.8, 15, listOf("fruktan"), listOf("Lauchzwiebel"), st("Frühlingszwiebel", 15, "Frühlingszwiebeln")),
        p("Sojasprossen", 30, 0.2, 4.0, 2.0, 3.0, 50, emptyList(), listOf("Mungbohnensprossen", "Bohnensprossen"), hv(50)),
        p("Oliven", 140, 14.0, 1.0, 0.0, 1.0, 20, emptyList(), emptyList(), st("Olive", 4, "Oliven")),
    )

    val FOODS: List<K.Food> get() = ALL.map { it.food }
    private val byName: Map<String, P> by lazy { ALL.associateBy { FoodSearch.fold(it.food.name) } }
    /** Andere Namen für Einträge der Grundliste. */
    private val BASE_ALIASES = mapOf("Banane (reif)" to "gelbe Banane gelb reif", "Karotte" to "Möhre Möhren Karotten", "Heidelbeeren" to "Blaubeeren",
        "Weintrauben" to "Trauben", "Kopfsalat" to "Blattsalat", "Pilze" to "Champignons", "Orange" to "Apfelsine")

    /** Andere Namen für die Suche, z. B. „Lychee“ für Litschi. */
    fun aliases(name: String): String = byName[FoodSearch.fold(name)]?.aliases?.joinToString(" ") ?: BASE_ALIASES[name].orEmpty()

    /** Übliche Stückmengen, wenn der Name genau ein Eintrag dieser Liste ist. */
    fun pieces(name: String): List<Portions.Portion>? = byName[FoodSearch.fold(name)]?.pieces?.takeIf { it.isNotEmpty() }

    /** Wörter für die Tippfehler-Korrektur. */
    val WORDS: List<String> by lazy { ALL.flatMap { listOf(it.food.name) + it.aliases } }
}
