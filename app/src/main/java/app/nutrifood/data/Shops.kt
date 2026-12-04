package app.nutrifood.data

import android.content.Context
import android.net.Uri
import app.nutrifood.net.Http
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Où faire ses courses : les magasins proches (OpenStreetMap) et, pour chaque article de la liste,
 * les enseignes où il est habituellement vendu (produits signalés sur Open Food Facts). Ce n'est
 * pas le stock en temps réel : c'est « on le trouve d'habitude chez… ».
 */
object Chains {
    /** Une enseigne : nom affiché, et adresse de recherche de son site (ouverte dans le navigateur). */
    data class Chain(val id: String, val label: String, val search: String?)

    val all = listOf(
        Chain("carrefour", "Carrefour", "https://www.carrefour.fr/s?q=%s"),
        Chain("leclerc", "E.Leclerc", "https://www.e.leclerc/recherche?q=%s"),
        Chain("intermarche", "Intermarché", "https://www.intermarche.com/recherche/%s"),
        Chain("auchan", "Auchan", "https://www.auchan.fr/recherche?text=%s"),
        Chain("u", "Magasins U", "https://www.coursesu.com/recherche?q=%s"),
        Chain("lidl", "Lidl", "https://www.lidl.fr/q/search?q=%s"),
        Chain("aldi", "Aldi", "https://www.aldi.fr/recherche.html?query=%s"),
        Chain("monoprix", "Monoprix", "https://courses.monoprix.fr/search?q=%s"),
        Chain("casino", "Casino", null),
        Chain("franprix", "Franprix", null),
        Chain("netto", "Netto", null),
        Chain("picard", "Picard", "https://www.picard.fr/recherche?q=%s"),
        Chain("biocoop", "Biocoop", "https://www.biocoop.fr/catalogsearch/result/?q=%s"),
        Chain("cora", "Cora", null),
        Chain("grandfrais", "Grand Frais", null),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Enseigne d'un nom de magasin (« INTERMARCHE FRANCE », « Carrefour Market », « Hyper U »…), ou null. */
    fun of(name: String?): String? {
        val n = " ${plain(name ?: return null)} "
        return when {
            "carrefour" in n -> "carrefour"
            "leclerc" in n -> "leclerc"
            "intermarche" in n -> "intermarche"
            "auchan" in n -> "auchan"
            Regex(" (super|hyper|magasins|systeme) u | u express | courses ?u ").containsMatchIn(n) -> "u"
            " lidl " in n -> "lidl"
            " aldi " in n -> "aldi"
            "monoprix" in n -> "monoprix"
            "casino" in n -> "casino"
            "franprix" in n -> "franprix"
            " netto " in n -> "netto"
            "picard" in n -> "picard"
            "biocoop" in n -> "biocoop"
            " cora " in n -> "cora"
            "grand frais" in n -> "grandfrais"
            else -> null
        }
    }

    /** Recherche d'un article sur le site de l'enseigne (sinon une recherche web), à ouvrir dans le navigateur. */
    fun searchUrl(chainId: String, item: String): String {
        val c = byId(chainId)
        return c?.search?.format(Uri.encode(item)) ?: ("https://duckduckgo.com/?q=" + Uri.encode("${c?.label ?: chainId} $item"))
    }
}

/** Un magasin près de chez soi. */
data class Shop(val chain: String, val name: String, val km: Double)

class Shops(private val context: Context) {
    private val prefs = context.getSharedPreferences("magasins", Context.MODE_PRIVATE)
    private val cacheFile = File(context.filesDir, "disponibilite.json")
    private val mutex = Mutex()
    // Open Food Facts : 10 recherches par minute au plus
    private var lastSearch = 0L

    /** Position retenue (arrondie à ~1 km : pas besoin de plus pour trouver les magasins) et son nom affiché. */
    var place: Triple<Double, Double, String>?
        get() = if (!prefs.contains("lat")) null else Triple(prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble(), prefs.getString("nom", "") ?: "")
        set(v) {
            if (v == null) prefs.edit().clear().apply()
            else prefs.edit().putFloat("lat", round2(v.first).toFloat()).putFloat("lon", round2(v.second).toFloat()).putString("nom", v.third).remove("liste").apply()
        }

    private fun round2(x: Double) = Math.round(x * 100) / 100.0

    /** Ville ou code postal → position (Nominatim, OpenStreetMap). */
    suspend fun geocode(query: String): Triple<Double, Double, String>? {
        val json = JSONArray(Http.get("https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=fr&q=" + Uri.encode(query)))
        val o = json.optJSONObject(0) ?: return null
        return Triple(o.getString("lat").toDouble(), o.getString("lon").toDouble(), o.optString("display_name").split(',').take(2).joinToString(",").trim())
    }

    /** Supermarchés à moins de [radiusKm] (gardés jusqu'à ce que la position change). */
    suspend fun nearby(radiusKm: Int = 5): List<Shop> {
        val (lat, lon, _) = place ?: return emptyList()
        prefs.getString("liste", null)?.let { cached -> runCatching { return parseShops(JSONArray(cached)) } }
        // Supermarchés, et supérettes d'une enseigne ; réponse en CSV (dix fois plus légère que JSON)
        val around = "around:${radiusKm * 1000},$lat,$lon"
        val q = "[out:csv(::lat,::lon,brand,name;false;\"|\")][timeout:40];" +
            "(nwr[\"shop\"=\"supermarket\"]($around);nwr[\"shop\"=\"convenience\"][\"brand\"]($around););out center;"
        val text = overpass(q)
        val out = JSONArray()
        text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val f = line.split('|')
            if (f.size < 4) return@forEach
            val la = f[0].toDoubleOrNull() ?: return@forEach
            val lo = f[1].toDoubleOrNull() ?: return@forEach
            val chain = Chains.of(f[2].ifBlank { null }) ?: Chains.of(f[3]) ?: return@forEach
            out.put(JSONObject().put("c", chain).put("n", f[3].ifBlank { Chains.byId(chain)?.label ?: chain }).put("km", distanceKm(lat, lon, la, lo)))
        }
        prefs.edit().putString("liste", out.toString()).apply()
        return parseShops(out)
    }

    /** Les serveurs publics d'OpenStreetMap sont parfois saturés : on en essaie plusieurs. */
    private suspend fun overpass(query: String): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val client = Http.client.newBuilder().readTimeout(50, java.util.concurrent.TimeUnit.SECONDS).build()
        var last: Exception? = null
        for (server in listOf("https://overpass-api.de/api/interpreter", "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass.private.coffee/api/interpreter")) {
            try {
                val req = okhttp3.Request.Builder().url(server + "?data=" + Uri.encode(query)).header("User-Agent", Http.userAgent).build()
                client.newCall(req).execute().use { r ->
                    val body = r.body.string()
                    // Un serveur en panne répond parfois 200 avec une page d'erreur : on vérifie la forme
                    if (r.isSuccessful && !body.trimStart().startsWith("<")) return@withContext body
                    last = java.io.IOException("HTTP ${r.code}")
                }
            } catch (e: Exception) { last = e }
        }
        throw last ?: java.io.IOException("OpenStreetMap injoignable")
    }

    private fun parseShops(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }
        .map { Shop(it.getString("c"), it.getString("n"), it.getDouble("km")) }.sortedBy { it.km }

    // ------------------------------------------------------------ disponibilité habituelle

    /** Ce qu'on sait d'un article : enseignes où il a été vu (nombre de produits), et quand on l'a cherché. */
    data class Seen(val chains: Map<String, Int>, val products: Int, val at: Long)

    private fun loadCache(): MutableMap<String, Seen> = runCatching {
        val o = JSONObject(cacheFile.readText())
        val out = HashMap<String, Seen>()
        o.keys().forEach { k ->
            val v = o.getJSONObject(k)
            val c = v.getJSONObject("c")
            out[k] = Seen(c.keys().asSequence().associateWith { c.getInt(it) }, v.getInt("p"), v.getLong("t"))
        }
        out
    }.getOrDefault(HashMap())

    private fun saveCache(m: Map<String, Seen>) {
        val o = JSONObject()
        m.forEach { (k, s) -> o.put(k, JSONObject().put("c", JSONObject(s.chains as Map<*, *>)).put("p", s.products).put("t", s.at)) }
        val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
        tmp.writeText(o.toString()); tmp.renameTo(cacheFile)
    }

    fun itemName(line: String) = itemNameOf(line)

    /** Ce qu'on sait déjà (sans réseau). */
    fun known(items: List<String>): Map<String, Seen?> { val c = loadCache(); return items.associateWith { c[itemName(it).lowercase()] } }

    /** Cherche les articles encore inconnus (ou vieux d'un mois) ; [progress] après chacun. */
    suspend fun fetch(items: List<String>, progress: (Int, Int) -> Unit = { _, _ -> }) = mutex.withLock {
        val cache = loadCache()
        val month = 30L * 24 * 3600_000
        val todo = items.map { itemName(it).lowercase() }.distinct().filter { k -> cache[k]?.let { System.currentTimeMillis() - it.at > month } ?: true }
        todo.forEachIndexed { i, name ->
            progress(i, todo.size)
            val wait = lastSearch + 6_500 - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            lastSearch = System.currentTimeMillis()
            runCatching { search(name) }.onSuccess { cache[name] = it; saveCache(cache) }
        }
        progress(todo.size, todo.size)
    }

    private suspend fun search(name: String): Seen {
        val url = "https://fr.openfoodfacts.org/cgi/search.pl?search_simple=1&json=1&page_size=50&fields=stores_tags&search_terms=" + Uri.encode(name) +
            "&tagtype_0=countries&tag_contains_0=contains&tag_0=france"
        val ps = JSONObject(Http.get(url)).optJSONArray("products") ?: JSONArray()
        val count = HashMap<String, Int>()
        for (i in 0 until ps.length()) {
            val tags = ps.getJSONObject(i).optJSONArray("stores_tags") ?: continue
            (0 until tags.length()).mapNotNull { Chains.of(tags.getString(it).replace('-', ' ')) }.toSet().forEach { count[it] = (count[it] ?: 0) + 1 }
        }
        return Seen(count, ps.length(), System.currentTimeMillis())
    }

    companion object {
        private val SIZE = Regex("""^(petite?s?|grosse?s?|beaux|belles?|bonne?s?|demi|une?)\s+(?!pois\b)""")
        private val MEASURE = Regex("""^(gousses?|feuilles?|brins?|branches?|bottes?|tranches?|morceaux?|filets?|pincées?|poignées?|zestes?|jus|sachets?|boîtes?|pots?|briques?|verres?|bouquets?)\s+(de |d')""")
        private val STOP = setOf("en", "pour", "selon", "au", "aux", "à", "a", "ou", "et", "finement", "bien", "très", "frais", "fraîche", "fraîches",
            "entier", "entière", "entiers", "moyen", "moyenne", "moyens", "environ", "désossé", "désossée", "désossés")
        private val PARTICIPLE = Regex("""^(coup|hach|râp|éminc|précuit|cuit|cru|pel|égoutt|écras|fondu|ramolli|mix|tranch|épluch|lav|sech|séch|émiett)\p{L}*$""")

        /** « 350 g de poulet désossé coupé en dés » → « poulet », « petite gousse de persil hachée » → « persil ». */
        fun itemNameOf(line: String): String {
            var t = RecipeNutrition.parseLine(line).second.lowercase()
            t = t.substringBefore(',').substringBefore('(').substringBefore(" ou ").substringBefore(" pour ").trim()
            repeat(2) { t = t.replace(SIZE, "").replace(MEASURE, "").replace(Regex("""^(de |d'|des |du )"""), "").trim() }
            val words = ArrayList<String>()
            for (w in t.split(Regex("\\s+"))) {
                if (w.isEmpty()) continue
                if (words.isNotEmpty() && (w in STOP || PARTICIPLE.matches(w))) break
                words += w
                if (words.size == 3) break
            }
            // « tomates de » : un mot de liaison en fin ne sert à rien
            while (words.size > 1 && words.last() in setOf("de", "d'", "des", "du", "la", "le", "les")) words.removeAt(words.lastIndex)
            return words.joinToString(" ").ifBlank { line.trim() }
        }

        fun distanceKm(a1: Double, o1: Double, a2: Double, o2: Double): Double {
            val r = 6371.0
            val da = Math.toRadians(a2 - a1); val dO = Math.toRadians(o2 - o1)
            val h = sin(da / 2).pow(2) + cos(Math.toRadians(a1)) * cos(Math.toRadians(a2)) * sin(dO / 2).pow(2)
            return 2 * r * asin(sqrt(h))
        }
    }
}
