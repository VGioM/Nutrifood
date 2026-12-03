package app.nutrifood

import app.nutrifood.data.Ciqual
import app.nutrifood.data.IngLine
import app.nutrifood.data.Levels
import app.nutrifood.data.Product
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipeNutrition
import app.nutrifood.data.RecipeSearch
import app.nutrifood.data.Step
import app.nutrifood.data.Text
import app.nutrifood.data.WebRecipe
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun r(title: String, vararg ing: String) = Recipe(Text.slug(title), title, lines = ing.map { IngLine(it) }, steps = listOf(Step("Mélanger.")))

    @Test fun textNormalization() {
        assertEquals("creme brulee oeuf", Text.norm("Crème brûlée, Œuf !"))
        assertEquals(listOf("banane", "chocolat"), Text.words("des Bananes au chocolat"))
        assertEquals(listOf("gateau", "riz", "noix"), Text.words("gâteaux de riz aux noix"))
    }

    @Test fun ingredientSearch() {
        val idx = listOf(
            r("Banana split", "2 bananes", "Crème chantilly", "Glace vanille"),
            r("Pain à la banane", "3 bananes bien mûres", "250 g de farine"),
            r("Fraises chantilly", "500 g de fraises", "20 cl de crème fouettée"),
            r("Purée", "1 kg de pommes de terre", "Beurre"),
            r("Tarte aux pommes", "4 pommes", "1 pâte brisée"),
        ).map { RecipeSearch.Indexed(it) }
        val hits = RecipeSearch.byIngredients(idx, listOf("banane", "chantilly"))
        // D'abord la recette avec les deux, puis celles avec l'un ou l'autre (synonyme « crème fouettée » compris)
        assertEquals("Banana split", hits[0].recipe.title)
        assertTrue(hits[0].complete)
        assertEquals(setOf("Pain à la banane", "Fraises chantilly"), hits.drop(1).map { it.recipe.title }.toSet())
        assertEquals(listOf("chantilly"), hits.first { it.recipe.title == "Pain à la banane" }.missing)
        // « pomme » ne trouve pas la purée de pommes de terre
        assertEquals(listOf("Tarte aux pommes"), RecipeSearch.byIngredients(idx, listOf("pomme")).map { it.recipe.title })
        assertEquals(listOf("Purée"), RecipeSearch.byIngredients(idx, listOf("pommes de terre")).map { it.recipe.title })
        assertEquals(listOf("Pain à la banane"), RecipeSearch.byName(idx, "pain ban").map { it.title })
    }

    @Test fun scalingQuantities() {
        assertEquals("400 g de farine", Quantities.scale("200 g de farine", 2.0))
        assertEquals("3 œufs", Quantities.scale("2 œufs", 1.5))
        assertEquals("1/2 citron", Quantities.scale("1 citron", 0.5))
        assertEquals("3 à 4 1/2 c. à soupe d'huile", Quantities.scale("2 à 3 c. à soupe d'huile", 1.5))
        assertEquals("1 1/2 verre de lait", Quantities.scale("½ verre de lait", 3.0))
        assertEquals("Sel, poivre", Quantities.scale("Sel, poivre", 2.0))
        assertEquals("180 °C", Quantities.scale("180 °C", 2.0))
    }

    @Test fun stepDurations() {
        assertEquals(listOf(600), Quantities.durations("Laisser frémir pendant 10 minutes."))
        assertEquals(listOf(5400), Quantities.durations("Cuire 1 h 30 au four à 180 °C."))
        assertEquals(listOf(180), Quantities.durations("Cuire 2 à 3 min de chaque côté"))
        assertEquals(emptyList<Int>(), Quantities.durations("Couper en dés de 2 cm."))
        assertEquals("1 h 05", Quantities.formatDuration(3900))
    }

    @Test fun recipeJsonRoundTrip() {
        val a = Recipe("x", "Gâteau", listOf("Dessert"), listOf("Végétarien"), listOf("française"),
            listOf(IngLine("Pâte", header = true), IngLine("200 g de farine", listOf("farine"))), listOf(Step("Jour 1", true), Step("Mélanger")),
            servings = 6, description = "Bon", image = "G.jpg", tips = listOf("Astuce"), source = "Gâteau", minutes = 45)
        assertEquals(a, RecipeJson.decodeAll(RecipeJson.encodeAll(listOf(a)))[0])
        assertTrue(a.imageUrl!!.startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/G.jpg"))
        assertEquals("https://fr.wikibooks.org/wiki/Livre_de_cuisine/G%C3%A2teau", a.sourceUrl)
    }

    private val foods = Ciqual.parse("""code	nom	name	groupe	kcal	proteines	glucides	sucres	lipides	ags	fibres	sel
13005	Banane, pulpe, crue	Banana	fruits	90.5	1.06	19.7	15.6	0	0	2.7	0
9410	Farine de blé tendre ou froment T55 (pour pains)	Wheat flour	céréales	343	10.9	70.6	1.2	1.2	0.2	4.2	0
22000	Œuf, cru	Egg, raw	œufs	140	12.7	0.7	0.7	9.8	2.6	0	0.35
13000	Gâteau à la banane	Banana cake	desserts	350	5	50	30	14	6	2	0.5
4100	Pomme de terre, cuite à l'eau	Potato	légumes	80	2	17	0.6	0.2	0	1.8	0
13620	Pomme, pulpe, crue	Apple	fruits	50	0.3	11	9	0.2	0	1.4	0""")

    @Test fun ciqualSearch() {
        assertEquals(6, foods.size)
        assertEquals("Banane, pulpe, crue", Ciqual.search(foods, "banane").first().name)
        assertEquals("Farine de blé tendre ou froment T55 (pour pains)", Ciqual.bestMatch(foods, "farine")?.name)
        assertEquals("Pomme, pulpe, crue", Ciqual.bestMatch(foods, "pommes")?.name)
        assertNull(Ciqual.bestMatch(foods, "safran"))
    }

    @Test fun nutritionEstimate() {
        assertEquals(200.0, RecipeNutrition.parseLine("200 g de farine").first!!, 0.01)
        assertEquals(110.0, RecipeNutrition.parseLine("2 œufs").first!!, 0.01)
        assertEquals(45.0, RecipeNutrition.parseLine("3 c. à soupe d'huile").first!!, 0.01)
        assertEquals(250.0, RecipeNutrition.parseLine("25 cl de lait").first!!, 0.01)
        assertNull(RecipeNutrition.parseLine("Sel, poivre").first)
        val rec = Recipe("g", "Gâteau", lines = listOf(IngLine("200 g de farine", listOf("farine")), IngLine("2 œufs", listOf("œuf")), IngLine("Sel")),
            steps = listOf(Step("Cuire")), servings = 2)
        val e = RecipeNutrition.estimate(rec, foods)
        assertEquals(2, e.known); assertEquals(3, e.total)
        // (200 × 343 + 110 × 140) / 100 / 2 personnes
        assertEquals((686.0 + 154.0) / 2, e.perServing.kcal!!, 0.5)
    }

    @Test fun openFoodFacts() {
        val json = JSONObject("""{"status":1,"product":{"product_name_fr":"Yaourt nature","brands":"Marque A, Autre","quantity":"4 x 125 g",
            "image_front_url":"https://img/1.jpg","nutriscore_grade":"A","nova_group":1,"serving_quantity":"125",
            "nutriments":{"energy-kcal_100g":60,"proteins_100g":4,"carbohydrates_100g":5,"sugars_100g":5,"fat_100g":3,"saturated-fat_100g":2,"salt_100g":0.1},
            "allergens_tags":["en:milk"],"additives_tags":["en:e330"],"categories_tags":["en:dairies","en:yogurts"],"ingredients_text_fr":"Lait, ferments"}}""")
        val p = Product.fromOff("3017620422003", json)!!
        assertEquals("Yaourt nature", p.name); assertEquals("Marque A", p.brand); assertEquals("a", p.nutriScore); assertEquals(1, p.nova)
        assertEquals(60.0, p.per100.kcal!!, 0.0); assertEquals(listOf("lait"), p.allergens); assertEquals(listOf("E330"), p.additives)
        assertEquals(125.0, p.servingGrams!!, 0.0)
        assertEquals(listOf("en:dairies", "en:yogurts"), p.categories)
        assertEquals(p, Product.fromJson(Product.toJson(p)))
        assertNull(Product.fromOff("1", JSONObject("""{"status":0}""")))
        assertTrue(Levels.validBarcode("3017620422003")); assertFalse(Levels.validBarcode("3017620422004"))
        assertEquals(Levels.Level.HIGH, Levels.sugars(30.0)); assertEquals(Levels.Level.LOW, Levels.salt(0.1))
    }

    @Test fun webRecipeImport() {
        val html = """<html><head><script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"WebPage"},
            {"@type":["Recipe"],"name":"Crêpes &amp; sucre","recipeYield":"4 personnes","totalTime":"PT1H10M","recipeCategory":"Dessert",
             "image":[{"url":"https://img/c.jpg"}],"recipeIngredient":["250 g de farine","4 œufs","50 cl de lait"],
             "recipeInstructions":[{"@type":"HowToSection","name":"Pâte","itemListElement":[{"@type":"HowToStep","text":"Mélanger farine et œufs."},
               {"@type":"HowToStep","text":"Ajouter le lait.<br/>"}]},{"@type":"HowToStep","text":"Cuire."}]}]}</script></head></html>"""
        val r = WebRecipe.fromHtml(html, "https://exemple.fr/crepes")
        assertNotNull(r); r!!
        assertEquals("Crêpes & sucre", r.title); assertEquals(4, r.servings); assertEquals(70, r.minutes); assertEquals(listOf("Dessert"), r.kinds)
        assertEquals(3, r.ingredients.size); assertEquals("https://img/c.jpg", r.image)
        assertEquals(listOf(Step("Pâte", true), Step("Mélanger farine et œufs."), Step("Ajouter le lait."), Step("Cuire.")), r.steps)
        assertNull(WebRecipe.fromHtml("<html>pas de recette</html>", "u"))
    }

    @Test fun halfFloats() {
        // Valeurs de référence (numpy float16)
        assertEquals(1.0f, app.nutrifood.ai.halfToFloat(0x3C00), 0f)
        assertEquals(-2.0f, app.nutrifood.ai.halfToFloat(0xC000), 0f)
        assertEquals(0.099975586f, app.nutrifood.ai.halfToFloat(0x2E66), 1e-7f)
        assertEquals(5.9604645e-8f, app.nutrifood.ai.halfToFloat(0x0001), 1e-12f)
        assertEquals(0f, app.nutrifood.ai.halfToFloat(0x0000), 0f)
    }
}
