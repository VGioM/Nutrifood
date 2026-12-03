package app.nutrifood.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** Une ligne d'ingrédients : un ingrédient (avec ses noms « propres » si connus) ou un sous-titre (« Pour la pâte »). */
data class IngLine(val text: String, val keys: List<String> = emptyList(), val header: Boolean = false)

/** Une étape, ou un sous-titre d'étapes (« La veille »). */
data class Step(val text: String, val header: Boolean = false)

data class Recipe(
    val id: String,
    val title: String,
    val kinds: List<String> = emptyList(),      // Plat, Dessert, Entrée…
    val tags: List<String> = emptyList(),       // Végétarien, Végétalien, Sans gluten
    val origins: List<String> = emptyList(),    // française, antillaise…
    val lines: List<IngLine>,
    val steps: List<Step>,
    val servings: Int? = null,
    val description: String? = null,
    val image: String? = null,                  // nom de fichier Wikimedia Commons ou adresse complète
    val tips: List<String> = emptyList(),
    val source: String? = null,                 // page d'origine (Wikilivres, site, livre…)
    val own: Boolean = false,                   // recette ajoutée par l'utilisateur
    val minutes: Int? = null,
    /** Traduction du nom (recettes d'autres langues : le nom d'origine reste le titre, plus fiable). */
    val altTitle: String? = null,
) {
    val ingredients: List<IngLine> get() = lines.filter { !it.header }

    /** Adresse de la photo (Wikimedia Commons en taille raisonnable), ou null. */
    val imageUrl: String?
        get() = image?.let {
            if (it.startsWith("http")) it
            else "https://commons.wikimedia.org/wiki/Special:FilePath/" + java.net.URLEncoder.encode(it.replace(' ', '_'), "UTF-8").replace("+", "%20") + "?width=800"
        }

    /** Adresse de la source quand c'est une page Wikilivres. */
    val sourceUrl: String?
        get() = when {
            source == null -> null
            source.startsWith("http") -> source
            own -> null
            else -> "https://fr.wikibooks.org/wiki/Livre_de_cuisine/" + java.net.URLEncoder.encode(source.replace(' ', '_'), "UTF-8").replace("+", "%20")
        }
}

/** Format des recettes (inclus dans l'appli et ajoutées) : le même JSON compact. */
object RecipeJson {
    fun decodeAll(s: String): List<Recipe> {
        val arr = JSONArray(s)
        return (0 until arr.length()).mapNotNull { runCatching { decode(arr.getJSONObject(it)) }.getOrNull() }
    }

    fun decode(o: JSONObject): Recipe {
        fun strings(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val lines = o.optJSONArray("i")?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { l ->
                if (l.has("h")) IngLine(l.getString("h"), header = true)
                else IngLine(l.getString("x"), l.optJSONArray("k")?.let { k -> (0 until k.length()).map { k.getString(it) } }.orEmpty())
            }
        }.orEmpty()
        val steps = o.optJSONArray("s")?.let { a ->
            (0 until a.length()).map { i -> a.opt(i) }.map { s -> if (s is JSONObject) Step(s.getString("h"), header = true) else Step(s.toString()) }
        }.orEmpty()
        val title = o.getString("t")
        return Recipe(
            id = o.optString("id").ifBlank { Text.slug(title) }, title = title,
            kinds = strings("k"), tags = strings("tg"), origins = strings("o"), lines = lines, steps = steps,
            servings = o.optInt("n").takeIf { it > 0 }, description = o.optString("d").ifBlank { null },
            image = o.optString("img").ifBlank { null }, tips = strings("tip"),
            source = o.optString("src").ifBlank { null } ?: if (o.optBoolean("own")) null else title,
            own = o.optBoolean("own"), minutes = o.optInt("min").takeIf { it > 0 },
            altTitle = o.optString("at").ifBlank { null },
        )
    }

    fun encode(r: Recipe): JSONObject = JSONObject().apply {
        put("id", r.id); put("t", r.title)
        if (r.kinds.isNotEmpty()) put("k", JSONArray(r.kinds))
        if (r.tags.isNotEmpty()) put("tg", JSONArray(r.tags))
        if (r.origins.isNotEmpty()) put("o", JSONArray(r.origins))
        put("i", JSONArray().apply {
            r.lines.forEach { l -> put(if (l.header) JSONObject().put("h", l.text) else JSONObject().put("x", l.text).put("k", JSONArray(l.keys))) }
        })
        put("s", JSONArray().apply { r.steps.forEach { s -> if (s.header) put(JSONObject().put("h", s.text)) else put(s.text) } })
        r.servings?.let { put("n", it) }
        r.description?.let { put("d", it) }
        r.image?.let { put("img", it) }
        if (r.tips.isNotEmpty()) put("tip", JSONArray(r.tips))
        r.source?.let { put("src", it) }
        if (r.own) put("own", true)
        r.minutes?.let { put("min", it) }
        r.altTitle?.let { put("at", it) }
    }

    fun encodeAll(list: List<Recipe>): String = JSONArray().apply { list.forEach { put(encode(it)) } }.toString()
}

/** Texte comparable : sans accents ni majuscules, mots au singulier, sans petits mots. */
object Text {
    private val small = setOf("de", "d", "du", "des", "la", "le", "l", "les", "a", "au", "aux", "en", "et", "un", "une", "ou", "pour", "avec", "sans")

    fun norm(s: String): String {
        val t = s.lowercase(Locale.FRENCH).replace("œ", "oe").replace("æ", "ae").replace('’', '\'')
        val d = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return d.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    /** Singulier simple : « bananes » → « banane », « gâteaux » → « gateau » (« riz », « noix », « jus » restent). */
    fun singular(w: String): String = when {
        w.length <= 3 -> w
        w in setOf("riz", "noix", "jus", "pois", "anis", "ananas", "cassis", "radis", "mais", "frais", "gras", "petits", "brebis", "tamaris", "paris", "chips") -> if (w == "petits") "petit" else w
        w.endsWith("eaux") || w.endsWith("eux") -> w.dropLast(1)
        w.endsWith("aux") -> w.dropLast(3) + "al"
        w.endsWith("s") || w.endsWith("x") -> w.dropLast(1)
        else -> w
    }

    /** Mots significatifs, au singulier. */
    fun words(s: String): List<String> = norm(s).split(' ').filter { it.isNotBlank() && it !in small }.map { singular(it) }

    fun slug(s: String): String = norm(s).replace(' ', '-').ifBlank { "recette" }

    fun matchesAt(words: List<String>, phrase: List<String>, i: Int): Boolean =
        phrase.isNotEmpty() && i >= 0 && i + phrase.size <= words.size && phrase.indices.all { words[i + it] == phrase[it] }

    /** [phrase] (déjà en mots) apparaît d'un bloc dans [words]. */
    fun containsPhrase(words: List<String>, phrase: List<String>): Boolean {
        if (phrase.isEmpty() || phrase.size > words.size) return false
        for (i in 0..words.size - phrase.size) if ((phrase.indices).all { words[i + it] == phrase[it] }) return true
        return false
    }
}

/** Recherche de recettes : par nom, ou par ingrédients que l'on a. */
object RecipeSearch {
    /** Autres façons de nommer un ingrédient. */
    private val synonyms: Map<String, List<String>> = mapOf(
        "chantilly" to listOf("creme fouettee", "creme chantilly"),
        "creme fouettee" to listOf("chantilly"),
        "pomme terre" to listOf("patate"),
        "patate" to listOf("pomme terre"),
        "oeuf" to listOf("jaune oeuf", "blanc oeuf"),
        "viande hachee" to listOf("boeuf hache", "steak hache"),
        "boeuf hache" to listOf("viande hachee", "steak hache"),
        "lardon" to listOf("poitrine fumee"),
        "maizena" to listOf("fecule mai"),
        "fecule mai" to listOf("maizena"),
        "courgette" to listOf("zucchini"),
    )

    /** Composés à ne pas confondre : « pomme » ne doit pas trouver « pomme de terre ». */
    private val notThis: Map<String, List<List<String>>> = mapOf(
        "pomme" to listOf(listOf("pomme", "terre")),
        "noix" to listOf(listOf("noix", "coco"), listOf("noix", "muscade"), listOf("noix", "cajou"), listOf("noix", "pecan")),
        "beurre" to listOf(listOf("beurre", "cacahuete"), listOf("beurre", "arachide")),
        "oignon" to listOf(listOf("oignon", "vert")),
        "lait" to listOf(listOf("lait", "coco")),
    )

    /** Un ingrédient cherché, préparé une fois : ses variantes (synonymes) et les composés à écarter. */
    class Query(val text: String) {
        private val words = Text.words(text)
        private val key = words.joinToString(" ")
        private val bad = notThis[key].orEmpty()
        private val variants = if (words.isEmpty()) emptyList() else listOf(words) + synonyms[key].orEmpty().map { Text.words(it) }

        /** La ligne contient l'ingrédient (ou un synonyme) ; « pomme » ne trouve pas « pomme de terre ». */
        fun foundIn(lineWords: List<String>): Boolean = variants.any { v ->
            (0..lineWords.size - v.size).any { i -> Text.matchesAt(lineWords, v, i) && bad.none { Text.matchesAt(lineWords, it, i) } }
        }
    }

    fun lineHas(lineWords: List<String>, query: String): Boolean = Query(query).foundIn(lineWords)

    data class Hit(val recipe: Recipe, val matched: List<String>, val missing: List<String>) {
        val complete: Boolean get() = missing.isEmpty()
    }

    /** Mots de chaque ligne d'ingrédients d'une recette (calculés une fois). */
    class Indexed(val recipe: Recipe) {
        // Calculés seulement pour la recherche par ingrédients (pas pour afficher la liste)
        val lineWords: List<List<String>> by lazy { recipe.ingredients.map { l -> Text.words(l.text + " " + l.keys.joinToString(" ")) } }
        val titleWords: List<String> by lazy { Text.words(recipe.title) }
        val titleNorm: String = Text.norm(recipe.title)
        val altNorm: String = recipe.altTitle?.let { Text.norm(it) }.orEmpty()
    }

    /**
     * Recettes avec les ingrédients choisis : d'abord celles qui les ont tous, puis celles qui en ont
     * une partie (le plus d'ingrédients en commun d'abord). À égalité, les recettes les plus simples.
     */
    fun byIngredients(index: List<Indexed>, wanted: List<String>): List<Hit> {
        val q = wanted.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { Text.norm(it) }
        if (q.isEmpty()) return emptyList()
        val prepared = q.map { Query(it) }
        return index.mapNotNull { ix ->
            val matched = q.filterIndexed { i, _ -> val p = prepared[i]; ix.lineWords.any { p.foundIn(it) } || p.foundIn(ix.titleWords) }
            if (matched.isEmpty()) null else Hit(ix.recipe, matched, q - matched.toSet())
        }.sortedWith(compareBy<Hit>({ it.missing.size }, { it.recipe.ingredients.size }, { it.recipe.title }))
    }

    /** Recettes dont le nom contient tous les mots tapés (début de mot) ; le nom qui commence par le texte d'abord. */
    fun byName(index: List<Indexed>, query: String): List<Recipe> {
        val q = Text.norm(query)
        if (q.isBlank()) return index.map { it.recipe }
        val parts = q.split(' ').filter { it.isNotBlank() }
        fun hit(norm: String): Boolean { val ws = norm.split(' '); return parts.all { p -> ws.any { it.startsWith(p) } || ws.any { it.startsWith(Text.singular(p)) } } }
        // Nom d'origine ou sa traduction
        return index.filter { ix -> hit(ix.titleNorm) || (ix.altNorm.isNotEmpty() && hit(ix.altNorm)) }
            .sortedWith(compareBy({ !it.titleNorm.startsWith(q) && !it.altNorm.startsWith(q) }, { !hit(it.titleNorm) }, { it.recipe.title.length })).map { it.recipe }
    }

    /** Ingrédients connus (pour proposer pendant la saisie), du plus courant au plus rare. */
    fun vocabulary(recipes: List<Recipe>): List<String> =
        recipes.flatMap { r -> r.ingredients.flatMap { it.keys } }
            .map { it.trim().lowercase(Locale.FRENCH) }.filter { it.length in 2..40 }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
}

/** Quantités et durées dans le texte des recettes. */
object Quantities {
    private val vulgar = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3)
    private val num = """(\d+(?:[.,]\d+)?(?:\s*/\s*\d+)?|[½¼¾⅓⅔])"""
    private val lead = Regex("""^(\s*)$num(?:(\s*(?:à|-)\s*)$num)?""")

    fun parse(s: String): Double? {
        val t = s.trim()
        if (t.length == 1 && t[0] in vulgar) return vulgar[t[0]]
        if ('/' in t) {
            val (a, b) = t.split('/').map { it.trim().replace(',', '.').toDoubleOrNull() ?: return null }
            return if (b == 0.0) null else a / b
        }
        return t.replace(',', '.').toDoubleOrNull()
    }

    /** Nombre lisible : « 1,5 », « 250 », « 1/2 », « 1/4 ». */
    fun format(v: Double): String {
        if (v <= 0) return "0"
        val whole = kotlin.math.floor(v).toInt(); val frac = v - whole
        val fracText = when {
            frac < 0.07 -> ""
            kotlin.math.abs(frac - 0.25) < 0.07 -> "1/4"
            kotlin.math.abs(frac - 0.5) < 0.07 -> "1/2"
            kotlin.math.abs(frac - 0.75) < 0.07 -> "3/4"
            kotlin.math.abs(frac - 1.0 / 3) < 0.05 -> "1/3"
            kotlin.math.abs(frac - 2.0 / 3) < 0.05 -> "2/3"
            frac > 0.93 -> return (whole + 1).toString()
            else -> null
        }
        if (fracText == null) return if (v >= 10) Math.round(v).toString() else String.format(Locale.FRENCH, "%.1f", v).removeSuffix(",0")
        if (v >= 10) return Math.round(v).toString()
        return when {
            whole == 0 && fracText.isNotEmpty() -> fracText
            fracText.isEmpty() -> whole.toString()
            else -> "$whole $fracText"
        }
    }

    /** Ligne d'ingrédients pour [factor] fois plus de personnes (la quantité du début seulement). */
    fun scale(line: String, factor: Double): String {
        if (factor == 1.0) return line
        val m = lead.find(line) ?: return line
        val a = parse(m.groupValues[2]) ?: return line
        val after = line.substring(m.range.last + 1)
        // « 180 °C », « 2 cm » : ce n'est pas une quantité
        if (Regex("""^\s*(°|degr|cm\b|mm\b|min|h\b|heure)""").containsMatchIn(after)) return line
        val b = m.groupValues[4].takeIf { it.isNotBlank() }?.let { parse(it) }
        val head = m.groupValues[1] + format(a * factor) + (if (b != null) m.groupValues[3] + format(b * factor) else "")
        return head + after
    }

    /** Durées citées dans une étape (en secondes), pour proposer des minuteurs : « 10 minutes », « 1 h 30 », « 2 à 3 min ». */
    fun durations(step: String): List<Int> {
        val out = ArrayList<Int>()
        val rx = Regex("""(\d+(?:[.,]\d+)?)\s*(?:(?:à|-)\s*(\d+(?:[.,]\d+)?)\s*)?(heures?|h|minutes?|min|mn|secondes?|s)\b(?:\s*(\d{1,2})\b(?!\s*(?:°|g\b|cm)))?""", RegexOption.IGNORE_CASE)
        for (m in rx.findAll(step)) {
            val v = (m.groupValues[2].ifBlank { m.groupValues[1] }).replace(',', '.').toDoubleOrNull() ?: continue
            val unit = m.groupValues[3].lowercase()
            val sec = when {
                unit.startsWith("h") -> v * 3600 + (m.groupValues[4].toIntOrNull() ?: 0) * 60
                unit.startsWith("s") -> v
                else -> v * 60
            }.toInt()
            if (sec in 10..(48 * 3600)) out += sec
        }
        return out.distinct()
    }

    fun formatDuration(sec: Int): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return when {
            h > 0 && m > 0 -> "$h h ${"%02d".format(m)}"
            h > 0 -> "$h h"
            m > 0 && s > 0 -> "$m min $s s"
            m > 0 -> "$m min"
            else -> "$s s"
        }
    }
}
