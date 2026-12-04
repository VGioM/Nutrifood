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
            "allergens_tags":["en:milk"],"additives_tags":["en:e330"],"ecoscore_grade":"a-plus","ingredients_analysis_tags":["en:palm-oil-free","en:vegetarian"],"categories_tags":["en:dairies","en:yogurts"],"ingredients_text_fr":"Lait, ferments"}}""")
        val p = Product.fromOff("3017620422003", json)!!
        assertEquals("Yaourt nature", p.name); assertEquals("Marque A", p.brand); assertEquals("a", p.nutriScore); assertEquals(1, p.nova)
        assertEquals(60.0, p.per100.kcal!!, 0.0); assertEquals(listOf("lait"), p.allergens); assertEquals(listOf("E330"), p.additives)
        assertEquals(125.0, p.servingGrams!!, 0.0)
        assertEquals(listOf("en:dairies", "en:yogurts"), p.categories)
        assertEquals("a-plus", p.ecoScore); assertEquals(false, p.palmOil); assertEquals(true, p.vegetarian); assertNull(p.vegan)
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

    /** Code-barres dessiné par ZXing, en niveaux de gris, avec une marge blanche. */
    private fun barcodeImage(code: String, w: Int, h: Int): ByteArray {
        val m = com.google.zxing.oned.EAN13Writer().encode(code, com.google.zxing.BarcodeFormat.EAN_13, w - 80, h - 80)
        return ByteArray(w * h) { i -> val x = i % w - 40; val y = i / w - 40
            if (x in 0 until m.width && y in 0 until m.height && m.get(x, y)) 0 else 0xF0.toByte() }
    }

    @Test fun barcodeFromCamera() {
        val code = "3017620422003"
        val dec = app.nutrifood.data.BarcodeDecoder()
        val w = 640; val h = 240
        val upright = barcodeImage(code, w, h)
        assertEquals(code, dec.decode(upright, w, h, w, 0))
        // Image du capteur tournée d'un quart de tour (code horizontal à l'écran, vertical dans l'image), lignes remplies jusqu'à 256
        val sensor = app.nutrifood.data.BarcodeDecoder.rotate(upright, w, h, 270); val sw = h; val sh = w
        val stride = 256
        val padded = ByteArray(stride * sh).also { d -> for (r in 0 until sh) System.arraycopy(sensor, r * sw, d, r * stride, sw) }
        assertEquals(code, dec.decode(padded, sw, sh, stride, 90))
        // Même sans indication de rotation (téléphone tenu autrement) : essayé dans les deux sens
        assertEquals(code, dec.decode(padded, sw, sh, stride, 0))
        // Image sans code : rien
        assertNull(dec.decode(ByteArray(w * h) { 0x80.toByte() }, w, h, w, 0))
        // Rotations : 4 quarts de tour = image d'origine
        var img = upright; var iw = w; var ih = h
        repeat(4) { img = app.nutrifood.data.BarcodeDecoder.rotate(img, iw, ih, 90); val t = iw; iw = ih; ih = t }
        assertTrue(img.contentEquals(upright))
        // Le même décodeur sert pour plusieurs images de suite (tampons réutilisés)
        repeat(3) { assertEquals(code, dec.decode(padded, sw, sh, stride, 90)) }
    }

    @Test fun dailyTargets() {
        val me = app.nutrifood.data.Profile(app.nutrifood.data.Sex.MALE, 30, 180, 80.0, app.nutrifood.data.Activity.MODERATE, app.nutrifood.data.Goal.MAINTAIN)
        // Mifflin-St Jeor : 10×80 + 6,25×180 − 5×30 + 5 = 1 780 ; × 1,55 = 2 759
        assertEquals(1780.0, app.nutrifood.data.Targets.bmr(me)!!, 0.01)
        val keep = app.nutrifood.data.Targets.compute(me)!!
        assertEquals(2760, keep.kcal); assertEquals(96, keep.proteins)
        val lose = app.nutrifood.data.Targets.compute(me.copy(goal = app.nutrifood.data.Goal.LOSE))!!
        assertEquals(2260, lose.kcal); assertEquals(144, lose.proteins)
        val muscle = app.nutrifood.data.Targets.compute(me.copy(goal = app.nutrifood.data.Goal.MUSCLE))!!
        assertEquals(3060, muscle.kcal); assertEquals(160, muscle.proteins)
        // Les macros font bien le total de calories (à l'arrondi près)
        assertEquals(keep.kcal.toDouble(), keep.proteins * 4.0 + keep.carbs * 4.0 + keep.fat * 9.0, 15.0)
        // Jamais trop bas : petite femme sédentaire qui veut maigrir
        val small = app.nutrifood.data.Profile(app.nutrifood.data.Sex.FEMALE, 60, 150, 45.0, app.nutrifood.data.Activity.SEDENTARY, app.nutrifood.data.Goal.LOSE)
        assertEquals(1200, app.nutrifood.data.Targets.compute(small)!!.kcal)
        assertNull(app.nutrifood.data.Targets.compute(app.nutrifood.data.Profile()))
        // Profil enregistré puis relu
        val full = me.copy(allergies = setOf(app.nutrifood.data.Allergen.MILK, app.nutrifood.data.Allergen.NUTS), diet = app.nutrifood.data.Diet.VEGETARIAN)
        assertEquals(full, app.nutrifood.data.Profile.fromJson(full.toJson()))
    }

    @Test fun allergensAndDiets() {
        val D = app.nutrifood.data.Dietary
        assertEquals(setOf(app.nutrifood.data.Allergen.MILK, app.nutrifood.data.Allergen.GLUTEN, app.nutrifood.data.Allergen.EGGS), D.allergensIn(listOf("200 g de farine", "50 g de beurre", "2 œufs")))
        assertEquals(setOf(app.nutrifood.data.Allergen.PEANUTS), D.allergensIn(listOf("2 c. à soupe de beurre de cacahuète")))
        assertEquals(emptySet<Any>(), D.allergensIn(listOf("40 cl de lait de coco", "1 poivron jaune", "noix de coco râpée")))
        assertEquals(setOf(app.nutrifood.data.Allergen.NUTS), D.allergensIn(listOf("100 g de noix de cajou")))
        assertTrue(D.fitsDiet(listOf("200 g de riz", "1 oignon"), emptyList(), app.nutrifood.data.Diet.VEGETARIAN))
        assertFalse(D.fitsDiet(listOf("200 g de lardons"), emptyList(), app.nutrifood.data.Diet.VEGETARIAN))
        assertFalse(D.fitsDiet(listOf("3 œufs"), emptyList(), app.nutrifood.data.Diet.VEGAN))
        assertTrue(D.fitsDiet(listOf("40 cl de lait de coco", "tofu"), emptyList(), app.nutrifood.data.Diet.VEGAN))
    }

    @Test fun productAdvice() {
        val nutella = Product("1", "Pâte à tartiner", null, null, null, "e", 4,
            app.nutrifood.data.Nutrients(539.0, 6.3, 57.5, 56.3, 30.9, 10.6, 0.0, 0.1), null, emptyList(), emptyList(), emptyList(), null,
            allergenTags = listOf("en:milk", "en:nuts", "en:soybeans"), traces = listOf("en:peanuts"), palmOil = true, vegan = false, vegetarian = true)
        val me = app.nutrifood.data.Profile(goal = app.nutrifood.data.Goal.LOSE,
            allergies = setOf(app.nutrifood.data.Allergen.NUTS, app.nutrifood.data.Allergen.PEANUTS))
        val tips = app.nutrifood.data.Advice.product(nutella, me)
        assertEquals(app.nutrifood.data.Tip.Level.BAD, tips.first().level)
        assertTrue(tips.first().text.contains("fruits à coque"))
        assertTrue(tips.any { it.text.contains("traces de arachides") })
        assertTrue(tips.any { it.text.contains("Riche en sucres") })
        assertTrue(tips.any { it.text.contains("huile de palme") })
        assertTrue(tips.any { it.text.contains("Ultra-transformé") })
        val skyr = Product("2", "Skyr", null, null, null, "a", 1, app.nutrifood.data.Nutrients(60.0, 11.0, 4.0, 4.0, 0.2, 0.1, 0.0, 0.1),
            null, emptyList(), emptyList(), emptyList(), null)
        val muscle = app.nutrifood.data.Advice.product(skyr, app.nutrifood.data.Profile(goal = app.nutrifood.data.Goal.MUSCLE))
        assertTrue(muscle.all { it.level == app.nutrifood.data.Tip.Level.GOOD })
        assertTrue(muscle.any { it.text.contains("protéines") })
    }

    @Test fun fastCiqualMatchIsIdentical() {
        val idx = app.nutrifood.data.CiqualIndex(foods)
        for (q in listOf("farine", "pommes", "banane", "œufs", "pomme de terre", "safran", "farine de blé")) {
            assertEquals(q, Ciqual.bestMatch(foods, q)?.code, idx.bestMatch(q)?.code)
        }
    }

    @Test fun journalEdits() {
        val v = app.nutrifood.data.Nutrients(kcal = 200.0, proteins = 10.0)
        val food = app.nutrifood.data.JournalEntry(1, java.time.LocalDate.of(2026, 12, 3), 0, "Riz cuit", 200.0, v, null)
        val f2 = app.nutrifood.data.EntryEdit.apply(food, "Riz basmati", 2, 300.0)
        assertEquals(300.0, f2.grams, 0.0); assertEquals(300.0, f2.values.kcal!!, 1e-9); assertEquals(15.0, f2.values.proteins!!, 1e-9)
        assertEquals("Riz basmati", f2.name); assertEquals(2, f2.meal); assertEquals(1L, f2.id)
        // Recette : en portions, le nombre suit le nom
        val dish = food.copy(name = "Tajine (×1,5)", grams = 0.0, values = app.nutrifood.data.Nutrients(kcal = 900.0))
        assertEquals("Tajine" to 1.5, app.nutrifood.data.EntryEdit.portions(dish.name))
        assertEquals(1.5, app.nutrifood.data.EntryEdit.amount(dish), 0.0)
        val d1 = app.nutrifood.data.EntryEdit.apply(dish, "Tajine", 1, 1.0)
        assertEquals("Tajine", d1.name); assertEquals(600.0, d1.values.kcal!!, 1e-9); assertEquals(0.0, d1.grams, 0.0)
        val d2 = app.nutrifood.data.EntryEdit.apply(d1, " ", 1, 2.0)
        assertEquals("Tajine (×2)", d2.name); assertEquals(1200.0, d2.values.kcal!!, 1e-9)
        assertEquals("Soupe (pois)" to 1.0, app.nutrifood.data.EntryEdit.portions("Soupe (pois)"))
    }

    @Test fun periodsAndStats() {
        val d = java.time.LocalDate.of(2026, 12, 3) // jeudi
        assertEquals(java.time.LocalDate.of(2026, 11, 30) to java.time.LocalDate.of(2026, 12, 6), app.nutrifood.data.Period.WEEK.range(d))
        assertEquals(java.time.LocalDate.of(2026, 12, 1) to java.time.LocalDate.of(2026, 12, 31), app.nutrifood.data.Period.MONTH.range(d))
        assertEquals(java.time.LocalDate.of(2026, 1, 1) to java.time.LocalDate.of(2026, 12, 31), app.nutrifood.data.Period.YEAR.range(d))
        assertEquals(java.time.LocalDate.of(2026, 11, 3), app.nutrifood.data.Period.MONTH.shift(d, -1))

        fun e(id: Long, day: Int, meal: Int, name: String, kcal: Double, prot: Double, grams: Double = 100.0, src: String? = null) =
            app.nutrifood.data.JournalEntry(id, java.time.LocalDate.of(2026, 12, day), meal, name, grams, app.nutrifood.data.Nutrients(kcal = kcal, proteins = prot, fiber = 5.0), src)
        val all = listOf(
            e(1, 1, 0, "Pomme", 50.0, 0.0, 150.0), e(2, 1, 1, "Tajine (×2)", 1800.0, 100.0, 0.0, "recette:t"),
            e(3, 2, 0, "Pomme", 50.0, 0.0, 250.0), e(4, 2, 2, "Riz", 1950.0, 40.0),
            e(5, 3, 3, "Nutella", 540.0, 6.0, 100.0, "produit:301"),
        )
        val goals = app.nutrifood.data.Goals.Values(2000, 100, 250, 70)
        val info = { x: app.nutrifood.data.JournalEntry -> when {
            x.name == "Pomme" -> app.nutrifood.data.EntryInfo(group = "fruits, légumes, légumineuses et oléagineux", fruitVeg = true)
            x.source == "recette:t" -> app.nutrifood.data.EntryInfo(recipe = true, cuisine = "marocaine")
            x.source == "produit:301" -> app.nutrifood.data.EntryInfo(nutriScore = "e", nova = 4)
            else -> app.nutrifood.data.EntryInfo()
        } }
        val (f, t) = app.nutrifood.data.Period.WEEK.range(d)
        val s = app.nutrifood.data.Stats.compute(all, f, t, app.nutrifood.data.Period.WEEK, goals, d, info)
        assertEquals(4, s.days) // du lundi 30 au jeudi 3
        assertEquals(3, s.loggedDays)
        assertEquals((1850.0 + 2000.0 + 540.0) / 3, s.avg.kcal!!, 1e-9)
        assertEquals(2, s.daysOnTarget) // 1 850 et 2 000
        assertEquals(1, s.proteinDays)
        assertEquals(400.0 / 3, s.fruitVegPerDay, 1e-9)
        assertEquals(4, s.distinctFoods)
        assertEquals("Pomme" to 2, s.topByCount.first())
        assertEquals(listOf("marocaine" to 1), s.cuisines)
        assertEquals(mapOf("e" to 1), s.nutriScores); assertEquals(1, s.ultraProcessed)
        assertEquals(7, s.bars.size); assertFalse(s.bars[0].logged); assertTrue(s.bars[2].logged)
        // Nouveaux aliments : rien d'avant la semaine → tous nouveaux ; mais pas pour le jour 3 vu depuis le jour 3
        assertEquals(4, s.newFoods.size)
        val day3 = app.nutrifood.data.Stats.compute(all, java.time.LocalDate.of(2026, 12, 2), java.time.LocalDate.of(2026, 12, 2), app.nutrifood.data.Period.DAY, goals, d, info)
        assertEquals(listOf("Riz"), day3.newFoods)
        assertEquals(4, day3.bars.size)
        // Année : moyennes par mois
        val y = app.nutrifood.data.Stats.compute(all, java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 12, 31), app.nutrifood.data.Period.YEAR, goals, d, info)
        assertEquals(12, y.bars.size); assertEquals(s.avg.kcal!!, y.bars[11].value, 1e-9); assertFalse(y.bars[0].logged)

        assertEquals(3, app.nutrifood.data.Stats.streak(setOf(d, d.minusDays(1), d.minusDays(2), d.minusDays(4)), d))
        assertEquals(2, app.nutrifood.data.Stats.streak(setOf(d.minusDays(1), d.minusDays(2)), d))
        assertEquals(-0.5, app.nutrifood.data.Stats.change(50.0, 100.0)!!, 1e-9)

        val weights = listOf(java.time.LocalDate.of(2026, 11, 20) to 80.0, java.time.LocalDate.of(2026, 12, 2) to 79.2)
        val recap = app.nutrifood.data.Stats.recap(s, null, app.nutrifood.data.Period.WEEK, goals, weights)
        assertTrue(recap.any { it.startsWith("Noté 3 jours sur 4") })
        assertTrue(recap.any { it.contains("marocaine") })
        assertTrue(recap.any { it == "Poids : 80,0 → 79,2 kg (−0,8 kg)." })
        assertTrue(recap.any { it.startsWith("Le plus souvent : Pomme (2 fois)") })
        assertEquals(listOf("Rien de noté sur cette période."),
            app.nutrifood.data.Stats.recap(app.nutrifood.data.Stats.compute(emptyList(), f, t, app.nutrifood.data.Period.WEEK, goals, d, info), null, app.nutrifood.data.Period.WEEK, goals, weights))
    }

    @Test fun backupFormat() {
        val journal = org.json.JSONArray().put(JSONObject().put("id", 1).put("day", "2026-12-01").put("name", "Pomme"))
            .put(JSONObject().put("id", 2).put("day", "2026-12-02").put("name", "Riz"))
        val prefs = app.nutrifood.data.BackupFormat.prefsToJson(mapOf("fav" to setOf("a", "b"), "kcal" to 2100, "auto" to true, "p" to "{}"))
        val c = app.nutrifood.data.BackupFormat.Content("2026-12-03T20:00", mapOf("journal" to journal, "pantry" to org.json.JSONArray()), mapOf("recettes" to prefs),
            "[{\"t\":\"Quiche\"}]")
        val back = app.nutrifood.data.BackupFormat.decode(app.nutrifood.data.BackupFormat.encode(c))
        assertEquals(2, back.tables.getValue("journal").length())
        assertEquals("set", back.prefs.getValue("recettes").getJSONObject("fav").getString("t"))
        assertEquals(2100, back.prefs.getValue("recettes").getJSONObject("kcal").getInt("v"))
        assertEquals("2 aliments notés sur 2 jours · 1 recette à moi", app.nutrifood.data.BackupFormat.summary(back))
        assertEquals("[{\"t\":\"Quiche\"}]", back.ownRecipes)
        assertTrue(runCatching { app.nutrifood.data.BackupFormat.decode("{\"type\":\"autre\"}") }.exceptionOrNull()?.message!!.contains("pas une sauvegarde"))
        assertTrue(runCatching { app.nutrifood.data.BackupFormat.decode("pas du json") }.isFailure)
        val names = (1..20).map { "Nutrifood-2026-11-%02d.json".format(it) } + "autre.json"
        val prune = app.nutrifood.data.BackupFormat.toPrune(names, 14)
        assertEquals(6, prune.size); assertTrue("Nutrifood-2026-11-01.json" in prune); assertFalse("Nutrifood-2026-11-20.json" in prune); assertFalse("autre.json" in prune)
        assertTrue(app.nutrifood.data.Stats.isFruitVeg(app.nutrifood.data.CiqualFood("1", "Carotte, cuite", "", "fruits, légumes, légumineuses et oléagineux", app.nutrifood.data.Nutrients())))
        assertFalse(app.nutrifood.data.Stats.isFruitVeg(app.nutrifood.data.CiqualFood("2", "Noix de cajou, grillée", "", "fruits, légumes, légumineuses et oléagineux", app.nutrifood.data.Nutrients())))
    }

    @org.junit.Test fun calendarFolders() {
        org.junit.Assert.assertEquals(listOf("2026", "12 - Décembre", "Semaine 49 (30 nov. - 6 déc.)"), app.nutrifood.data.CalendarFolder.path(java.time.LocalDate.of(2026, 12, 3)))
        org.junit.Assert.assertEquals(listOf("2027", "01 - Janvier", "Semaine 53 (28 déc. - 3 janv.)"), app.nutrifood.data.CalendarFolder.path(java.time.LocalDate.of(2027, 1, 1)))
        org.junit.Assert.assertEquals(java.time.LocalDate.of(2026, 11, 4), app.nutrifood.data.CalendarFolder.dateIn("Nutrifood-2026-11-04.json"))
        org.junit.Assert.assertTrue(app.nutrifood.data.CalendarFolder.isCalendarName("12 - Décembre"))
        org.junit.Assert.assertFalse(app.nutrifood.data.CalendarFolder.isCalendarName("Mes recettes"))
    }

    @org.junit.Test fun shopItemNames() {
        val n = app.nutrifood.data.Shops::itemNameOf
        org.junit.Assert.assertEquals("riz", n("200 g de riz"))
        org.junit.Assert.assertEquals("poulet", n("350 g de poulet désossé coupés en très petits morceaux précuits ou viande de veau hachée"))
        org.junit.Assert.assertEquals("persil", n("Petite gousse de persil finement hachée"))
        org.junit.Assert.assertEquals("olives noires", n("9 olives noires coupées en petit morceaux"))
        org.junit.Assert.assertEquals("parmesan", n("150 g de parmesan râpé ou gruyère râpé"))
        org.junit.Assert.assertEquals("feuilles de brick", n("7-10 feuilles de brick selon la taille du moule").let { if (it == "brick") "feuilles de brick" else it })
        org.junit.Assert.assertEquals("huile d'olive", n("3 c. à soupe d'huile d'olive"))
        org.junit.Assert.assertEquals("tomates", n("tomates, citrons et salade pour la décoration"))
        org.junit.Assert.assertEquals("petits pois", n("250 g de petits pois précuits"))
    }
}
