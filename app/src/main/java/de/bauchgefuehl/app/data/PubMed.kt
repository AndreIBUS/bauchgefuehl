package de.bauchgefuehl.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fachliteratur aus PubMed (US-Nationalbibliothek für Medizin, NCBI E-Utilities): kostenlos, ohne Schlüssel.
 * Gesendet wird nur das Suchthema (z. B. „coffee“), nie Tagebuchdaten.
 */
object PubMed {
    data class Topic(val key: String, val label: String, val query: String)
    data class Paper(val id: String, val title: String, val journal: String, val year: String, val types: List<String>) {
        val url get() = "https://pubmed.ncbi.nlm.nih.gov/$id/"
        /** Art der Arbeit auf Deutsch, die aussagekräftigste zuerst. */
        val kind: String get() = when {
            types.any { it.contains("Guideline", true) || it.contains("Consensus", true) } -> "Leitlinie"
            types.any { it.contains("Meta-Analysis", true) } -> "Meta-Analyse"
            types.any { it.contains("Systematic Review", true) } -> "Systematische Übersicht"
            types.any { it.contains("Randomized Controlled Trial", true) } -> "Randomisierte Studie"
            types.any { it.equals("Review", true) } -> "Übersichtsarbeit"
            else -> "Studie"
        }
    }

    private const val BASE = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils/"
    private const val IBS = "(\"irritable bowel syndrome\"[MeSH Terms] OR \"irritable bowel\"[tiab])"
    private const val GOOD = "(review[pt] OR systematic review[pt] OR meta-analysis[pt] OR randomized controlled trial[pt] OR practice guideline[pt] OR guideline[pt])"
    private const val ADULT = "NOT (\"child\"[MeSH Terms] NOT \"adult\"[MeSH Terms])"

    /** Suchbegriffe zu den Auslösern der App. */
    val TAG_TOPICS = mapOf(
        "fruktan" to "fructans OR FODMAP", "weizen" to "wheat OR gluten OR fructans", "laktose" to "lactose",
        "fruktose" to "fructose", "polyole" to "polyols OR sorbitol OR mannitol", "gos" to "galacto-oligosaccharides OR legumes",
        "fett" to "dietary fat OR high-fat meal", "scharf" to "capsaicin OR spicy food", "kaffee" to "coffee OR caffeine",
        "alkohol" to "alcohol", "kohlensaeure" to "carbonated beverages", "suessstoff" to "sweeteners", "ballast" to "dietary fiber",
    )

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    /** Deutsche Handels- und Wirkstoffnamen → englischer Suchbegriff. */
    private val MED_TOPICS = listOf(
        r("butylscopolamin|buscopan|hyoscin") to "butylscopolamine OR hyoscine OR antispasmodics",
        r("mebeverin|duspatal") to "mebeverine OR antispasmodics", r("pfefferminz") to "peppermint oil",
        r("loperamid|imodium") to "loperamide", r("flohsamen|psyllium|mucofalk") to "psyllium OR ispaghula",
        r("macrogol|movicol|laxbene") to "polyethylene glycol", r("iberogast") to "STW 5 OR Iberogast",
        r("amitriptylin") to "amitriptyline OR tricyclic antidepressants", r("probiot|omni.?biotic|symbioflor|mutaflor") to "probiotics",
        r("pangrol|kreon|creon|pankreatin|pancreatin") to "pancreatic enzyme OR pancrelipase OR exocrine pancreatic insufficiency",
        r("metformin") to "metformin", r("pantoprazol|omeprazol|esomeprazol|lansoprazol|rabeprazol") to "proton pump inhibitors",
        r("simeticon|lefax|sab simplex") to "simethicone", r("laktase|lactase") to "lactase",
        r("sertralin|citalopram|escitalopram|fluoxetin|paroxetin") to "selective serotonin reuptake inhibitors",
        r("rifaximin|xifaxan") to "rifaximin", r("linaclotid|constella") to "linaclotide",
        r("thyrox|levothyrox|euthyrox") to "hypothyroidism OR thyroid", r("magnesium") to "magnesium",
        r("ibuprofen|diclofenac|naproxen") to "nonsteroidal anti-inflammatory", r("antibiot|amoxi|cipro|doxy") to "antibiotics",
    )
    fun medQuery(name: String): String? = MED_TOPICS.firstOrNull { it.first.containsMatchIn(name) }?.second

    /** Jeder Begriff muss in Titel oder Kurzfassung vorkommen, sonst kommen allgemeine Reizdarm-Übersichten. */
    fun tiab(q: String) = q.split(" OR ").joinToString(" OR ") { "\"${it.trim()}\"[tiab]" }

    fun query(topic: Topic, strict: Boolean = true) =
        "(${tiab(topic.query)}) AND $IBS AND (\"2010\"[dp] : \"3000\"[dp]) $ADULT" + if (strict) " AND $GOOD" else ""

    private val cache = mutableMapOf<String, Pair<Long, List<Paper>>>()

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "Bauchgefuehl-App (Android)")
        try {
            if (c.responseCode != 200) error("PubMed antwortet nicht (${c.responseCode})")
            c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Bis zu [n] Arbeiten zum Thema, bevorzugt Leitlinien, Übersichten und randomisierte Studien. 24 h zwischengespeichert. */
    suspend fun search(topic: Topic, n: Int = 4): List<Paper> {
        cache[topic.key]?.let { (t, l) -> if (System.currentTimeMillis() - t < 24 * 3_600_000L) return l }
        var ids = ids(query(topic, true), n)
        if (ids.isEmpty()) ids = ids(query(topic, false), n)
        val out = if (ids.isEmpty()) emptyList() else summaries(ids)
        cache[topic.key] = System.currentTimeMillis() to out
        return out
    }

    private suspend fun ids(term: String, n: Int): List<String> {
        val j = JSONObject(get("${BASE}esearch.fcgi?db=pubmed&retmode=json&sort=relevance&tool=bauchgefuehl&retmax=$n&term=${enc(term)}"))
        val a = j.getJSONObject("esearchresult").optJSONArray("idlist") ?: return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }

    fun parseSummaries(json: String): List<Paper> {
        val r = JSONObject(json).getJSONObject("result")
        val uids = r.getJSONArray("uids")
        return (0 until uids.length()).map { uids.getString(it) }.mapNotNull { id ->
            val o = r.optJSONObject(id) ?: return@mapNotNull null
            val types = o.optJSONArray("pubtype")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            Paper(id, o.optString("title").trim().removeSuffix("."), o.optString("source"), o.optString("pubdate").take(4), types)
        }
    }

    private suspend fun summaries(ids: List<String>) = parseSummaries(get("${BASE}esummary.fcgi?db=pubmed&retmode=json&tool=bauchgefuehl&id=${ids.joinToString(",")}"))

    /** Kurzfassungen (Abstracts) je PMID aus der XML-Antwort. */
    fun parseAbstracts(xml: String): Map<String, String> =
        Regex("<PubmedArticle>(.*?)</PubmedArticle>", RegexOption.DOT_MATCHES_ALL).findAll(xml).mapNotNull { m ->
            val art = m.groupValues[1]
            val id = Regex("<PMID[^>]*>(\\d+)</PMID>").find(art)?.groupValues?.get(1) ?: return@mapNotNull null
            val parts = Regex("<AbstractText([^>]*)>(.*?)</AbstractText>", RegexOption.DOT_MATCHES_ALL).findAll(art).map { p ->
                val label = Regex("Label=\"([^\"]+)\"").find(p.groupValues[1])?.groupValues?.get(1)
                (label?.let { "$it: " } ?: "") + clean(p.groupValues[2])
            }.toList()
            if (parts.isEmpty()) null else id to parts.joinToString(" ")
        }.toMap()

    private fun clean(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .replace("&quot;", "\"").replace("&#x2009;", " ").replace(Regex("&#x?[0-9a-fA-F]+;"), "").replace(Regex("\\s+"), " ").trim()

    suspend fun abstracts(ids: List<String>): Map<String, String> =
        if (ids.isEmpty()) emptyMap() else parseAbstracts(get("${BASE}efetch.fcgi?db=pubmed&retmode=xml&tool=bauchgefuehl&id=${ids.joinToString(",")}"))

    /**
     * Fachliteratur als Text für die Einschätzung durch Claude: je Thema die besten [perTopic] Arbeiten mit gekürzter Kurzfassung.
     * Leer, wenn PubMed nicht erreichbar ist.
     */
    suspend fun literatureFor(topics: List<Topic>, perTopic: Int = 2, maxChars: Int = 1100): String = runCatching {
        val picked = topics.take(5).map { t -> t to search(t).take(perTopic) }.filter { it.second.isNotEmpty() }
        val abs = abstracts(picked.flatMap { it.second.map { p -> p.id } }.distinct())
        picked.joinToString("\n\n") { (t, ps) ->
            "Thema: ${t.label}\n" + ps.joinToString("\n") { p ->
                "- PMID ${p.id} (${p.kind}, ${p.journal} ${p.year}): ${p.title}." + (abs[p.id]?.let { a -> " Kurzfassung: " + if (a.length > maxChars) a.take(maxChars).substringBeforeLast(' ') + " …" else a } ?: "")
            }
        }
    }.getOrDefault("")
}
