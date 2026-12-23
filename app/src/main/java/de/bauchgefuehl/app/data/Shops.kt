package de.bauchgefuehl.app.data

/**
 * Läden, deren Produkte in der Online-Suche bevorzugt werden. Erkannt am Feld „Geschäfte“
 * in Open Food Facts oder an den Eigenmarken (z. B. Milbona → Lidl), weil das Feld oft leer ist.
 */
object Shops {
    data class Shop(val key: String, val name: String, val brands: List<String>)

    val ALL = listOf(
        Shop("aldi", "Aldi", listOf("aldi", "milsani", "gutbio", "gut bio", "moser roth", "choceur", "golden bridge", "rio d'oro", "gut drei eichen",
            "meine metzgerei", "asia green garden", "cucina nobile", "wonnemeyer", "lyttos", "enjoy free", "sun snacks", "knusperone", "goldähren",
            "almare", "elinas", "westminster", "biscotto", "lacura")),
        Shop("lidl", "Lidl", listOf("lidl", "milbona", "pilos", "solevita", "freshona", "chef select", "crownfield", "fin carré", "snack day", "alesto",
            "combino", "dulano", "gelatelli", "vitasia", "kania", "baresa", "deluxe", "favorina", "trattoria alfredo", "sondey", "ocean sea",
            "bellarom", "lord nelson", "maribel", "mcennedy", "italiamo", "bon gelati", "vemondo", "next level meat", "my best veggie", "cien")),
        Shop("rewe", "REWE", listOf("rewe", "ja!", "rewe beste wahl", "rewe bio", "rewe feine welt", "rewe frei von", "wilhelm brandenburg")),
        Shop("edeka", "Edeka", listOf("edeka", "gut & günstig", "gut&günstig", "edeka bio", "edeka herzstücke", "edeka zuhause")),
        Shop("kaufland", "Kaufland", listOf("kaufland", "k-classic", "k classic", "k-bio", "k-favourites", "k-take it veggie", "k-purland", "k-free")),
        Shop("penny", "Penny", listOf("penny", "penny ready", "naturgut", "mühlenhof", "butcher's", "food for future")),
        Shop("netto", "Netto", listOf("netto", "biobio", "bio bio")),
        Shop("norma", "Norma", listOf("norma")),
        Shop("dm", "dm", listOf("dm", "dmbio", "dm bio", "dm-bio")),
        Shop("rossmann", "Rossmann", listOf("rossmann", "enerbio")),
        Shop("globus", "Globus", listOf("globus")),
    )

    fun name(key: String) = ALL.firstOrNull { it.key == key }?.name ?: key

    private fun parts(s: String) = s.lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Läden, zu denen ein Produkt laut Geschäften oder Marke passt. */
    fun of(stores: String, brands: String): Set<String> {
        val st = parts(stores); val br = parts(brands)
        return ALL.filter { s ->
            st.any { p -> p == s.key || p.startsWith(s.key + " ") || p.startsWith(s.name.lowercase()) } ||
                br.any { b -> s.brands.any { m -> b == m || (m.length >= 5 && b.startsWith(m)) } }
        }.map { it.key }.toSet()
    }
}
