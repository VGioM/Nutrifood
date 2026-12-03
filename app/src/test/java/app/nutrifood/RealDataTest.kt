package app.nutrifood

import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualIndex
import app.nutrifood.data.Diet
import app.nutrifood.data.Dietary
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipeNutrition
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/** Sur les vraies données de l'appli : toutes les recettes se calculent vite, et les résultats sont plausibles. */
class RealDataTest {
    private fun asset(name: String) = GZIPInputStream(File("src/main/assets/$name").inputStream()).bufferedReader().readText()

    @Test fun allRecipesFactsAreFastAndSane() {
        val recipes = RecipeJson.decodeAll(asset("recipes.dat"))
        val foods = Ciqual.parse(asset("ciqual.dat"))
        val t0 = System.nanoTime()
        val index = CiqualIndex(foods)
        var reliable = 0; var veg = 0
        val kcals = ArrayList<Double>()
        recipes.forEach { r ->
            val e = RecipeNutrition.estimate(r, index)
            val lines = r.ingredients.map { it.text + " " + it.keys.joinToString(" ") }
            Dietary.allergensIn(lines)
            if (Dietary.fitsDiet(lines, r.tags, Diet.VEGETARIAN)) veg++
            Dietary.fitsDiet(lines, r.tags, Diet.VEGAN)
            if (e.known >= 2 && e.known * 2 >= e.total) { reliable++; e.perServing.kcal?.let { kcals += it } }
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        kcals.sort()
        println("${recipes.size} recettes en $ms ms ; fiables : $reliable ; végétariennes : $veg ; kcal/portion médiane ${kcals[kcals.size / 2].toInt()}")
        assertTrue("trop lent : $ms ms", ms < 20_000)
        assertTrue(reliable > recipes.size / 3)
        // Une portion « médiane » entre 150 et 900 kcal : sinon l'estimation est fausse quelque part
        assertTrue(kcals[kcals.size / 2] in 150.0..900.0)
    }

    @Test fun loadingTimes() {
        val t0 = System.nanoTime()
        val text = asset("recipes.dat")
        val t1 = System.nanoTime()
        val recipes = RecipeJson.decodeAll(text)
        val t2 = System.nanoTime()
        val sorted = recipes.sortedBy { app.nutrifood.data.Text.norm(it.title) }
        val t3 = System.nanoTime()
        val index = sorted.map { app.nutrifood.data.RecipeSearch.Indexed(it) }
        val t4 = System.nanoTime()
        app.nutrifood.data.RecipeSearch.byName(index, "")
        val t5 = System.nanoTime()
        fun ms(a: Long, b: Long) = (b - a) / 1_000_000
        println("décompression ${ms(t0, t1)} ms, JSON ${ms(t1, t2)} ms, tri ${ms(t2, t3)} ms, index ${ms(t3, t4)} ms, liste ${ms(t4, t5)} ms")
    }
}
