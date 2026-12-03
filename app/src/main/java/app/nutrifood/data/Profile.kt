package app.nutrifood.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class Sex(val label: String) { FEMALE("Femme"), MALE("Homme") }

enum class Activity(val label: String, val detail: String, val factor: Double) {
    SEDENTARY("Sédentaire", "Assis la plupart du temps, peu de sport", 1.2),
    LIGHT("Peu actif", "Marche, sport 1 à 3 fois par semaine", 1.375),
    MODERATE("Actif", "Sport 3 à 5 fois par semaine", 1.55),
    ACTIVE("Très actif", "Sport presque tous les jours", 1.725),
    ATHLETE("Sportif intensif", "Entraînement intense ou métier physique", 1.9),
}

enum class Goal(val label: String) { LOSE("Perdre du poids"), MAINTAIN("Garder mon poids"), MUSCLE("Prendre du muscle") }

enum class Diet(val label: String) { ALL("Tout"), VEGETARIAN("Végétarien"), VEGAN("Végétalien") }

/** Les 14 allergènes à déclarer en Europe. */
enum class Allergen(val label: String, val off: List<String>, val words: List<String>) {
    GLUTEN("Gluten", listOf("gluten"), listOf("farine", "ble", "pain", "pate", "pates", "semoule", "couscous", "boulgour", "orge", "seigle", "epeautre", "chapelure",
        "biscuit", "brioche", "spaghetti", "nouille", "lasagne", "tortilla", "crepe", "gaufre", "pita", "baguette", "biere", "avoine")),
    MILK("Lait", listOf("milk"), listOf("lait", "beurre", "creme", "fromage", "yaourt", "yogourt", "mozzarella", "parmesan", "gruyere", "emmental", "comte", "feta",
        "mascarpone", "ricotta", "chantilly", "camembert", "chevre", "cheddar", "babeurre", "ghee", "lactose", "beurre")),
    EGGS("Œufs", listOf("eggs"), listOf("oeuf", "mayonnaise", "meringue")),
    NUTS("Fruits à coque", listOf("nuts"), listOf("noix", "amande", "noisette", "cajou", "pistache", "pecan", "macadamia", "praline", "nougat", "frangipane", "massepain")),
    PEANUTS("Arachides", listOf("peanuts"), listOf("arachide", "cacahuete", "beurre cacahuete")),
    SOY("Soja", listOf("soybeans"), listOf("soja", "tofu", "miso", "edamame", "tempeh", "tamari")),
    FISH("Poisson", listOf("fish"), listOf("poisson", "saumon", "thon", "cabillaud", "morue", "anchois", "sardine", "maquereau", "truite", "colin", "merlu", "hareng", "dorade", "nuoc mam")),
    CRUSTACEANS("Crustacés", listOf("crustaceans"), listOf("crevette", "crabe", "homard", "langouste", "langoustine", "ecrevisse", "gambas")),
    MOLLUSCS("Mollusques", listOf("molluscs"), listOf("moule", "huitre", "calmar", "calamar", "seiche", "poulpe", "palourde", "coquille", "escargot", "encornet")),
    SESAME("Sésame", listOf("sesame-seeds"), listOf("sesame", "tahini", "tahin")),
    MUSTARD("Moutarde", listOf("mustard"), listOf("moutarde")),
    CELERY("Céleri", listOf("celery"), listOf("celeri")),
    SULPHITES("Sulfites", listOf("sulphur-dioxide-and-sulphites"), listOf("vin", "vinaigre", "sulfite")),
    LUPIN("Lupin", listOf("lupin"), listOf("lupin")),
}

data class Profile(
    val sex: Sex? = null, val age: Int? = null, val heightCm: Int? = null, val weightKg: Double? = null,
    val activity: Activity = Activity.LIGHT, val goal: Goal = Goal.MAINTAIN, val diet: Diet = Diet.ALL,
    val allergies: Set<Allergen> = emptySet(),
    /** Objectifs recalculés à chaque changement du profil (désactivé dès qu'on les règle à la main). */
    val autoGoals: Boolean = true,
    /** Recettes contenant un de mes allergènes : cachées (sinon seulement signalées). */
    val hideAllergenRecipes: Boolean = true,
) {
    val complete: Boolean get() = sex != null && age != null && heightCm != null && weightKg != null

    fun toJson(): JSONObject = JSONObject().apply {
        sex?.let { put("sex", it.name) }; age?.let { put("age", it) }; heightCm?.let { put("h", it) }; weightKg?.let { put("w", it) }
        put("act", activity.name); put("goal", goal.name); put("diet", diet.name); put("all", JSONArray(allergies.map { it.name }))
        put("auto", autoGoals); put("hide", hideAllergenRecipes)
    }

    companion object {
        fun fromJson(o: JSONObject): Profile = Profile(
            sex = o.optString("sex").let { s -> Sex.entries.firstOrNull { it.name == s } },
            age = o.optInt("age").takeIf { it > 0 }, heightCm = o.optInt("h").takeIf { it > 0 },
            weightKg = o.optDouble("w").takeIf { !it.isNaN() && it > 0 },
            activity = o.optString("act").let { s -> Activity.entries.firstOrNull { it.name == s } } ?: Activity.LIGHT,
            goal = o.optString("goal").let { s -> Goal.entries.firstOrNull { it.name == s } } ?: Goal.MAINTAIN,
            diet = o.optString("diet").let { s -> Diet.entries.firstOrNull { it.name == s } } ?: Diet.ALL,
            allergies = o.optJSONArray("all")?.let { a -> (0 until a.length()).mapNotNull { i -> Allergen.entries.firstOrNull { it.name == a.optString(i) } }.toSet() }.orEmpty(),
            autoGoals = o.optBoolean("auto", true), hideAllergenRecipes = o.optBoolean("hide", true),
        )
    }
}

/** Calcul des objectifs du jour à partir du profil. */
object Targets {
    /** Métabolisme de base (formule de Mifflin-St Jeor, la plus utilisée par les diététiciens). */
    fun bmr(p: Profile): Double? {
        val w = p.weightKg ?: return null; val h = p.heightCm ?: return null; val a = p.age ?: return null; val s = p.sex ?: return null
        return 10 * w + 6.25 * h - 5 * a + if (s == Sex.MALE) 5 else -161
    }

    /** Dépense du jour (métabolisme × activité). */
    fun tdee(p: Profile): Double? = bmr(p)?.times(p.activity.factor)

    /**
     * Objectifs : perdre du poids = −500 kcal/jour (environ 0,5 kg par semaine), jamais sous 1 200 (femme) /
     * 1 500 kcal (homme) ; muscle = +300 kcal. Protéines par kg : 1,8 (perte, pour garder le muscle), 1,2
     * (maintien), 2,0 (muscle). Lipides : 30 % des calories. Glucides : le reste.
     */
    fun compute(p: Profile): Goals.Values? {
        val t = tdee(p) ?: return null
        val w = p.weightKg ?: return null
        val floor = if (p.sex == Sex.MALE) 1500.0 else 1200.0
        val kcal = when (p.goal) { Goal.LOSE -> maxOf(t - 500, floor); Goal.MAINTAIN -> t; Goal.MUSCLE -> t + 300 }
        val protein = w * when (p.goal) { Goal.LOSE -> 1.8; Goal.MAINTAIN -> 1.2; Goal.MUSCLE -> 2.0 }
        val fat = kcal * 0.30 / 9
        val carbs = ((kcal - protein * 4 - fat * 9) / 4).coerceAtLeast(50.0)
        return Goals.Values(round5(kcal), protein.roundToInt(), carbs.roundToInt(), fat.roundToInt())
    }

    private fun round5(v: Double) = ((v / 10).roundToInt() * 10)

    fun bmi(p: Profile): Double? { val w = p.weightKg ?: return null; val h = (p.heightCm ?: return null) / 100.0; return w / (h * h) }
}

/** Allergènes et régime : dans une recette, un produit, un aliment. */
object Dietary {
    private val meat = listOf("poulet", "boeuf", "porc", "agneau", "veau", "jambon", "lard", "lardon", "bacon", "saucisse", "saucisson", "viande", "canard",
        "dinde", "lapin", "chorizo", "merguez", "foie", "gelatine", "steak", "cote", "escalope", "magret", "pancetta", "prosciutto", "salami", "mouton",
        "chevreuil", "sanglier", "caille", "pintade", "oie", "rognon", "boudin", "andouille", "poitrine", "hachis", "gigot", "filet mignon", "bouillon poulet",
        "bouillon boeuf", "anchois") + Allergen.FISH.words + Allergen.CRUSTACEANS.words + Allergen.MOLLUSCS.words
    private val animal = listOf("miel") + Allergen.MILK.words + Allergen.EGGS.words

    private val phrases = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    private fun ph(word: String): List<String> = phrases.getOrPut(word) { Text.words(word) }
    private fun has(lineWords: List<String>, word: String): Boolean = Text.containsPhrase(lineWords, ph(word))

    /** Ce qui ressemble à un allergène sans en être (« lait de coco » n'est pas du lait). */
    private val notReally = mapOf(
        Allergen.MILK to listOf("beurre cacahuete", "beurre arachide", "lait coco", "creme coco", "lait amande", "lait soja", "lait avoine", "lait riz", "beurre karite"),
        Allergen.NUTS to listOf("noix coco", "noix muscade"),
        Allergen.GLUTEN to listOf("pate arachide", "pate amande", "pate curry", "pate tomate"),
    )

    /** Allergènes présents dans des lignes d'ingrédients. */
    fun allergensIn(lines: List<String>): Set<Allergen> = lines.flatMap { line ->
        val w = Text.words(line)
        Allergen.entries.filter { a ->
            a.words.any { word ->
                val p = ph(word)
                (0..w.size - p.size).any { i -> Text.matchesAt(w, p, i) && notReally[a].orEmpty().none { ex -> Text.matchesAt(w, ph(ex), i) } }
            }
        }
    }.toSet()

    fun fitsDiet(lines: List<String>, tags: List<String>, diet: Diet): Boolean = when (diet) {
        Diet.ALL -> true
        Diet.VEGETARIAN -> "Végétarien" in tags || lines.none { l -> val w = Text.words(l); meat.any { has(w, it) } }
        Diet.VEGAN -> "Végétalien" in tags || lines.none { l -> val w = Text.words(l); (meat + animal).any { has(w, it) } && !has(w, "lait coco") && !has(w, "lait soja") && !has(w, "lait amande") }
    }

    /** Allergènes d'un produit (déclarés ou en traces) qui me concernent. */
    fun productAlerts(p: Product, mine: Set<Allergen>): Pair<Set<Allergen>, Set<Allergen>> {
        fun match(list: List<String>) = mine.filter { a -> list.any { t -> a.off.any { o -> t.substringAfter(':') == o } } }.toSet()
        return match(p.allergenTags) to (match(p.traces) - match(p.allergenTags))
    }
}

/** Profil enregistré. */
class ProfileStore(context: Context) {
    private val sp = context.getSharedPreferences("profil", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(runCatching { Profile.fromJson(JSONObject(sp.getString("p", "{}")!!)) }.getOrDefault(Profile()))
    val profile: StateFlow<Profile> = _profile.asStateFlow()
    fun set(p: Profile) { sp.edit().putString("p", p.toJson().toString()).apply(); _profile.value = p }
    /** Relit le profil enregistré (après une restauration). */
    fun reload() { _profile.value = runCatching { Profile.fromJson(JSONObject(sp.getString("p", "{}")!!)) }.getOrDefault(Profile()) }
}
