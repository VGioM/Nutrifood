package app.nutrifood.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Période des statistiques. */
enum class Period(val label: String) {
    DAY("Jour"), WEEK("Semaine"), MONTH("Mois"), YEAR("Année");

    /** Premier et dernier jour de la période qui contient [d]. */
    fun range(d: LocalDate): Pair<LocalDate, LocalDate> = when (this) {
        DAY -> d to d
        WEEK -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
        MONTH -> d.withDayOfMonth(1).let { it to it.plusMonths(1).minusDays(1) }
        YEAR -> d.withDayOfYear(1).let { it to it.plusYears(1).minusDays(1) }
    }

    fun shift(d: LocalDate, n: Long): LocalDate = when (this) {
        DAY -> d.plusDays(n); WEEK -> d.plusWeeks(n); MONTH -> d.plusMonths(n); YEAR -> d.plusYears(n)
    }
}

/** Repères pour un adulte (ANSES, OMS) : par jour. */
object References {
    const val FIBER_MIN = 30.0      // g, au moins
    const val SUGARS_MAX = 50.0     // g, sucres totaux (≈ 10 % de 2 000 kcal pour les sucres ajoutés, repère large)
    const val SALT_MAX = 5.0        // g, OMS
    const val SATURATED_MAX = 20.0  // g (≈ 10 % des calories)
    const val FRUIT_VEG_MIN = 400.0 // g, « 5 par jour »
}

/** Ce qu'on peut savoir d'une ligne du journal en plus de ses valeurs. */
data class EntryInfo(
    /** Groupe Ciqual (« fruits, légumes… ») si l'aliment vient de la table. */
    val group: String? = null,
    /** Fruits ou légumes (hors fruits à coque et graines). */
    val fruitVeg: Boolean = false,
    /** Recette mangée : sa cuisine. */
    val cuisine: String? = null,
    val recipe: Boolean = false,
    /** Produit scanné : Nutri-Score, NOVA. */
    val nutriScore: String? = null,
    val nova: Int? = null,
)

/** Statistiques d'une période, et la comparaison avec la précédente. */
data class PeriodStats(
    val from: LocalDate, val to: LocalDate,
    /** Jours écoulés de la période (sans les jours à venir). */
    val days: Int,
    val loggedDays: Int,
    /** Moyennes par jour noté. */
    val avg: Nutrients,
    /** Calories par jour (semaine, mois) ou moyenne par jour de chaque mois (année) ; par repas pour un jour. */
    val bars: List<Bar>,
    val kcalByMeal: List<Double>,
    val daysOnTarget: Int,
    val proteinDays: Int,
    val fruitVegPerDay: Double,
    val distinctFoods: Int,
    val newFoods: List<String>,
    val recipes: Int,
    val cuisines: List<Pair<String, Int>>,
    val topByCount: List<Pair<String, Int>>,
    val topByKcal: List<Pair<String, Double>>,
    val groups: List<Pair<String, Double>>,
    val nutriScores: Map<String, Int>,
    val ultraProcessed: Int,
    val products: Int,
    val entries: Int,
) {
    data class Bar(val label: String, val value: Double, val date: LocalDate?, val logged: Boolean)
}

object Stats {
    private val fullMonth = java.time.format.DateTimeFormatter.ofPattern("MMM", java.util.Locale.FRENCH)

    /** Nom d'un aliment sans quantité de portions (« Tajine (×2) » → « Tajine »). */
    fun foodName(e: JournalEntry): String = EntryEdit.portions(e.name).first.trim()

    /**
     * Statistiques de [from]..[to] à partir de tout le journal [all] (pour savoir ce qui est nouveau).
     * [today] borne la période : les jours à venir ne comptent pas.
     */
    fun compute(all: List<JournalEntry>, from: LocalDate, to: LocalDate, period: Period, goals: Goals.Values, today: LocalDate,
                info: (JournalEntry) -> EntryInfo): PeriodStats {
        val end = minOf(to, today)
        val inRange = all.filter { it.day in from..to && it.day <= end }
        val byDay = inRange.groupBy { it.day }
        val dayTotals = byDay.mapValues { (_, l) -> l.fold(Nutrients()) { a, e -> a + e.values } }
        val logged = dayTotals.filterValues { (it.kcal ?: 0.0) > 0 }
        val n = logged.size
        val days = if (end < from) 0 else (ChronoUnit.DAYS.between(from, end) + 1).toInt()
        fun avgOf(sel: (Nutrients) -> Double?): Double? =
            if (n == 0 || logged.values.all { sel(it) == null }) null else logged.values.sumOf { sel(it) ?: 0.0 } / n
        val avg = Nutrients(avgOf { it.kcal }, avgOf { it.proteins }, avgOf { it.carbs }, avgOf { it.sugars }, avgOf { it.fat },
            avgOf { it.saturated }, avgOf { it.fiber }, avgOf { it.salt })

        val bars = when (period) {
            Period.DAY -> Meals.names.mapIndexed { i, name ->
                val v = inRange.filter { it.meal == i }.sumOf { it.values.kcal ?: 0.0 }
                PeriodStats.Bar(name, v, null, v > 0)
            }
            Period.WEEK, Period.MONTH -> generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { d ->
                val v = dayTotals[d]?.kcal ?: 0.0
                PeriodStats.Bar(if (period == Period.WEEK) d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH).trimEnd('.')
                    else d.dayOfMonth.toString(), v, d, v > 0)
            }.toList()
            Period.YEAR -> (0 until 12).map { m ->
                val first = from.plusMonths(m.toLong())
                val inMonth = logged.filterKeys { it.year == first.year && it.month == first.month }
                val v = if (inMonth.isEmpty()) 0.0 else inMonth.values.sumOf { it.kcal ?: 0.0 } / inMonth.size
                PeriodStats.Bar(fullMonth.format(first).trimEnd('.'), v, first, inMonth.isNotEmpty())
            }
        }
        val kcalByMeal = Meals.names.indices.map { i -> inRange.filter { it.meal == i }.sumOf { it.values.kcal ?: 0.0 } }

        val daysOnTarget = logged.values.count { val k = it.kcal ?: 0.0; k >= goals.kcal * 0.9 && k <= goals.kcal * 1.1 }
        val proteinDays = logged.values.count { (it.proteins ?: 0.0) >= goals.proteins * 0.95 }

        val infos = inRange.associateWith(info)
        val fruitVeg = inRange.filter { infos.getValue(it).fruitVeg }.sumOf { it.grams }
        val names = inRange.map { foodName(it) }
        val before = all.filter { it.day < from }.map { foodName(it).lowercase() }.toHashSet()
        val newFoods = names.distinctBy { it.lowercase() }.filter { it.lowercase() !in before }
        val recipes = inRange.filter { infos.getValue(it).recipe }
        val cuisines = recipes.mapNotNull { infos.getValue(it).cuisine }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
        val topByCount = names.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(8).map { it.key to it.value }
        val topByKcal = inRange.groupBy { foodName(it) }.mapValues { (_, l) -> l.sumOf { it.values.kcal ?: 0.0 } }.entries
            .sortedByDescending { it.value }.take(8).map { it.key to it.value }
        val totalKcal = inRange.sumOf { it.values.kcal ?: 0.0 }
        val groups = if (totalKcal <= 0) emptyList() else inRange.groupBy { e ->
            val i = infos.getValue(e)
            when {
                i.recipe -> "Recettes"
                i.nutriScore != null || e.source?.startsWith("produit:") == true -> "Produits scannés"
                i.group.isNullOrBlank() -> "Autres"
                else -> i.group.replaceFirstChar { it.uppercase() }
            }
        }.mapValues { (_, l) -> l.sumOf { it.values.kcal ?: 0.0 } / totalKcal }.entries.sortedByDescending { it.value }.map { it.key to it.value }
        val scanned = inRange.filter { it.source?.startsWith("produit:") == true }
        val nutriScores = scanned.mapNotNull { infos.getValue(it).nutriScore?.lowercase()?.takeIf { s -> s in listOf("a", "b", "c", "d", "e") } }
            .groupingBy { it }.eachCount()

        return PeriodStats(from, to, days, n, avg, bars, kcalByMeal, daysOnTarget, proteinDays,
            if (n == 0) 0.0 else fruitVeg / n, names.map { it.lowercase() }.distinct().size, newFoods, recipes.size, cuisines,
            topByCount, topByKcal, groups, nutriScores, scanned.count { infos.getValue(it).nova == 4 }, scanned.size, inRange.size)
    }

    /** Variation relative (−0,12 = −12 %), null si l'une des deux valeurs manque. */
    fun change(now: Double?, before: Double?): Double? = if (now == null || before == null || before == 0.0) null else now / before - 1

    /** Jours notés d'affilée jusqu'à aujourd'hui (ou hier, si aujourd'hui n'est pas encore noté). */
    fun streak(loggedDays: Set<LocalDate>, today: LocalDate): Int {
        var d = if (today in loggedDays) today else today.minusDays(1)
        var n = 0
        while (d in loggedDays) { n++; d = d.minusDays(1) }
        return n
    }

    private fun n0(v: Double) = "%,d".format(java.util.Locale.FRENCH, Math.round(v)).replace('\u202f', ' ').replace('\u00a0', ' ')
    private fun pct(v: Double) = "${Math.round(kotlin.math.abs(v) * 100)} %"
    private fun kg(v: Double) = "%.1f".format(java.util.Locale.FRENCH, v)

    /** Ce qui compare la période à la précédente (« la semaine dernière », « le mois dernier »…). */
    fun previousLabel(p: Period) = when (p) { Period.DAY -> "la veille"; Period.WEEK -> "la semaine d'avant"; Period.MONTH -> "le mois d'avant"; Period.YEAR -> "l'année d'avant" }

    /**
     * Récapitulatif en quelques phrases : régularité, calories, protéines, fruits et légumes, découvertes,
     * habitudes, poids. [weights] : pesées (toutes dates).
     */
    fun recap(s: PeriodStats, prev: PeriodStats?, period: Period, goals: Goals.Values, weights: List<Pair<LocalDate, Double>>): List<String> {
        if (s.loggedDays == 0) return listOf("Rien de noté sur cette période.")
        val out = ArrayList<String>()
        if (period != Period.DAY) out += "Noté ${s.loggedDays} jour${if (s.loggedDays > 1) "s" else ""} sur ${s.days} (${Math.round(100.0 * s.loggedDays / s.days.coerceAtLeast(1))} %)."
        s.avg.kcal?.let { k ->
            val per = if (period == Period.DAY) "" else " par jour en moyenne"
            val ch = change(k, prev?.avg?.kcal)
            out += "${n0(k)} kcal$per" + (ch?.takeIf { kotlin.math.abs(it) >= 0.03 }?.let { ", ${pct(it)} de ${if (it > 0) "plus" else "moins"} que ${previousLabel(period)}" } ?: "") +
                " (objectif ${n0(goals.kcal.toDouble())})."
        }
        if (period != Period.DAY && s.loggedDays > 0) out += "Dans l'objectif de calories (±10 %) : ${s.daysOnTarget} jour${if (s.daysOnTarget > 1) "s" else ""} ; protéines atteintes : ${s.proteinDays} jour${if (s.proteinDays > 1) "s" else ""}."
        s.avg.proteins?.let { out += "Protéines : ${n0(it)} g${if (period == Period.DAY) "" else " par jour"} pour un objectif de ${goals.proteins} g." }
        if (s.fruitVegPerDay > 0 || s.loggedDays >= 3) out += "Fruits et légumes notés : ${n0(s.fruitVegPerDay)} g${if (period == Period.DAY) "" else " par jour"} (repère : 400 g)."
        s.avg.fiber?.let { if (it < References.FIBER_MIN * 0.6) out += "Fibres : ${n0(it)} g, loin des 30 g conseillés." }
        s.avg.salt?.let { if (it > References.SALT_MAX) out += "Sel : ${kg(it)} g, au-dessus des 5 g conseillés." }
        if (period != Period.DAY) {
            out += "${s.distinctFoods} aliment${if (s.distinctFoods > 1) "s" else ""} différent${if (s.distinctFoods > 1) "s" else ""}" +
                if (s.newFoods.isNotEmpty()) ", dont ${s.newFoods.size} jamais noté${if (s.newFoods.size > 1) "s" else ""} avant." else "."
        }
        if (s.recipes > 0) out += "${s.recipes} recette${if (s.recipes > 1) "s" else ""} mangée${if (s.recipes > 1) "s" else ""}" +
            (if (s.cuisines.isNotEmpty()) ", cuisine${if (s.cuisines.size > 1) "s" else ""} ${s.cuisines.take(4).joinToString(", ") { it.first }}" else "") + "."
        s.topByCount.firstOrNull()?.takeIf { it.second > 1 }?.let { out += "Le plus souvent : ${it.first} (${it.second} fois)." }
        if (period != Period.DAY) {
            val m = s.kcalByMeal; val tot = m.sum()
            if (tot > 0) { val i = m.indices.maxBy { m[it] }; out += "Repas le plus copieux : ${Meals.names[i].lowercase()} (${Math.round(100 * m[i] / tot)} % des calories)." }
        }
        if (s.products > 0 && s.nutriScores.isNotEmpty()) {
            val good = (s.nutriScores["a"] ?: 0) + (s.nutriScores["b"] ?: 0)
            out += "Produits scannés mangés : ${s.products}, dont $good notés A ou B" + (if (s.ultraProcessed > 0) " et ${s.ultraProcessed} ultra-transformés." else ".")
        }
        val w = weights.filter { it.first in s.from..s.to }
        val start = weights.lastOrNull { it.first < s.from }?.second ?: w.firstOrNull()?.second
        val end = w.lastOrNull()?.second
        if (start != null && end != null && w.isNotEmpty() && (w.size > 1 || weights.any { it.first < s.from })) {
            val d = end - start
            out += "Poids : ${kg(start)} → ${kg(end)} kg (${if (d > 0) "+" else if (d < 0) "−" else ""}${kg(kotlin.math.abs(d))} kg)."
        }
        return out
    }

    private val notFruitVeg = Regex("""noix|amande|noisette|pistache|cajou|arachide|cacahu|graine|sésame|pignon|macadamia|pécan|huile|beurre de""", RegexOption.IGNORE_CASE)

    /** Fruits et légumes de la table Ciqual (et légumineuses), sans les fruits à coque ni les graines. */
    fun isFruitVeg(f: CiqualFood): Boolean = f.group.startsWith("fruits, légumes") && !notFruitVeg.containsMatchIn(f.name)
}
