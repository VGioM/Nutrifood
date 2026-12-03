package app.nutrifood.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nutrifood.NutrifoodApp
import app.nutrifood.ai.MealVision
import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Levels
import app.nutrifood.data.Nutrients
import app.nutrifood.data.OpenFoodFacts
import app.nutrifood.data.Planned
import app.nutrifood.data.Product
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeNutrition
import app.nutrifood.data.ShoppingItem
import app.nutrifood.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

/** Écrans au-dessus des onglets. */
sealed interface Screen {
    data class RecipeView(val id: String) : Screen
    data class Cook(val id: String, val servings: Int) : Screen
    data class ProductView(val barcode: String) : Screen
    data class AddFood(val day: LocalDate, val meal: Int) : Screen
    data class EditRecipe(val id: String?) : Screen
    data object Pantry : Screen
    data object Week : Screen
    data object MyRecipes : Screen
    data object Settings : Screen
}

enum class Tab(val label: String) { RECIPES("Recettes"), SCAN("Scanner"), JOURNAL("Journal"), SHOPPING("Courses"), MORE("Plus") }

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val app = application as NutrifoodApp
    val db get() = app.db
    val recipes get() = app.recipes
    val updater: Updater get() = app.updater

    var tab by mutableStateOf(Tab.RECIPES)
    val stack = mutableStateListOf<Screen>()
    val current: Screen? get() = stack.lastOrNull()

    fun push(s: Screen) { stack += s }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()
    fun say(m: String) { _messages.tryEmit(m) }

    /** Change à chaque modification de la base : les écrans relisent. */
    var revision by mutableStateOf(0)
        private set
    fun changed() { revision++ }

    init {
        viewModelScope.launch { recipes.load() }
        viewModelScope.launch(Dispatchers.Default) { runCatching { app.foods.all } } // préchargé pour la recherche
        if (app.prefs.getBoolean("autoUpdate", true)) viewModelScope.launch { updater.check() }
    }

    // ------------------------------------------------------------------ recettes

    fun recipe(id: String): Recipe? = recipes.get(id)

    /** Ajoute les ingrédients (à la bonne quantité) à la liste de courses. */
    fun addToShopping(r: Recipe, lines: List<String>, factor: Double) = viewModelScope.launch(Dispatchers.IO) {
        val n = db.addShopping(lines.map { Quantities.scale(it, factor) }, r.title)
        withContext(Dispatchers.Main) {
            changed()
            say(when (n) { 0 -> "Déjà dans la liste de courses"; 1 -> "1 ingrédient ajouté aux courses"; else -> "$n ingrédients ajoutés aux courses" })
        }
    }

    /** Valeurs d'une portion (estimation à partir des ingrédients). */
    suspend fun nutrition(r: Recipe): RecipeNutrition.Estimate = withContext(Dispatchers.Default) { RecipeNutrition.estimate(r, app.foods.all) }

    fun ateRecipe(r: Recipe, day: LocalDate, meal: Int, portions: Double) = viewModelScope.launch {
        val e = nutrition(r)
        withContext(Dispatchers.IO) {
            db.addEntry(day, meal, r.title + if (portions != 1.0) " (×${Quantities.format(portions)})" else "", 0.0,
                e.perServing.times(100.0 * portions), "recette:${r.id}")
        }
        changed(); say("Ajouté au journal")
    }

    /** Recherche « avec mes ingrédients » demandée depuis le placard. */
    var pantrySearch by mutableStateOf<List<String>?>(null)

    /** Lien de recette reçu par « Partager » (importé à l'ouverture). */
    var sharedLink by mutableStateOf<String?>(null)

    /** Importe un fichier de recettes (.json). */
    suspend fun importFile(uri: android.net.Uri) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val text = app.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: error("Fichier illisible")
                val list = recipes.parseFile(text)
                if (list.isEmpty()) error("Aucune recette dans ce fichier")
                recipes.saveOwn(list)
            }
        }
        result.onSuccess { n -> say(if (n == 1) "1 recette importée" else "$n recettes importées") }
            .onFailure { say("Import impossible : ${it.message}") }
    }

    fun saveRecipe(r: Recipe) = viewModelScope.launch { saveRecipeNow(r) }

    /** Enregistre et attend que la recette soit dans la liste (pour l'ouvrir juste après). */
    suspend fun saveRecipeNow(r: Recipe) { withContext(Dispatchers.IO) { recipes.saveOwn(listOf(r)) }; say("Recette enregistrée") }

    fun deleteRecipe(id: String) = viewModelScope.launch(Dispatchers.IO) { recipes.deleteOwn(id) }

    suspend fun importFromWeb(url: String): Result<Recipe> = runCatching { recipes.fromWeb(url) }

    // ------------------------------------------------------------------ produits

    /** Fiche d'un produit : celle gardée si on l'a déjà vu, puis mise à jour depuis Open Food Facts. */
    suspend fun product(barcode: String, refresh: Boolean): Result<Product?> = withContext(Dispatchers.IO) {
        val cached = db.product(barcode)
        if (cached != null && !refresh) return@withContext Result.success(cached)
        runCatching { OpenFoodFacts.product(barcode) }.map { p ->
            if (p != null) db.saveProduct(p)
            p ?: cached
        }.recoverCatching { if (cached != null) cached else throw it }
    }

    fun onBarcode(code: String) {
        if (!Levels.validBarcode(code)) { say("Code-barres illisible, réessaie"); return }
        if (current !is Screen.ProductView) push(Screen.ProductView(code))
    }

    suspend fun better(p: Product): Result<List<Product>> = runCatching { OpenFoodFacts.better(p) }

    // ------------------------------------------------------------------ journal

    var day by mutableStateOf(LocalDate.now())

    fun addFood(day: LocalDate, meal: Int, name: String, grams: Double, per100: Nutrients, source: String?) = viewModelScope.launch(Dispatchers.IO) {
        db.addEntry(day, meal, name, grams, per100.times(grams), source)
        withContext(Dispatchers.Main) { changed(); say("Ajouté au journal") }
    }

    fun deleteEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) {
        db.deleteEntry(e.id); withContext(Dispatchers.Main) { changed() }
    }

    fun restoreEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) { db.restoreEntry(e); withContext(Dispatchers.Main) { changed() } }

    fun searchFoods(q: String): List<CiqualFood> = Ciqual.search(app.foods.all, q)

    suspend fun guessMeal(b: Bitmap): List<MealVision.Guess> = withContext(Dispatchers.Default) { app.vision.guess(b) }

    fun foodByCode(code: String): CiqualFood? = app.foods.all.firstOrNull { it.code == code }

    // ------------------------------------------------------------------ courses, placard, semaine

    fun shopping(): List<ShoppingItem> = db.shopping()
    fun addShopping(text: String) { db.addShopping(listOf(text), null); changed() }
    fun toggle(item: ShoppingItem) { db.setChecked(item.id, !item.checked); changed() }
    fun deleteShopping(item: ShoppingItem) { db.deleteShopping(item.id); changed() }
    fun clearChecked() { db.clearChecked(); changed() }
    fun clearShopping() { db.clearShopping(); changed() }

    fun pantry(): List<String> = db.pantry()
    fun addPantry(name: String) { db.addPantry(name); changed() }
    fun removePantry(name: String) { db.removePantry(name); changed() }

    var weekStart by mutableStateOf(LocalDate.now().with(DayOfWeek.MONDAY))
    fun plan(): List<Planned> = db.plan(weekStart, weekStart.plusDays(6))
    fun addPlan(day: LocalDate, meal: Int, recipe: Recipe, servings: Int) { db.addPlan(day, meal, recipe.id, servings); changed(); say("Ajouté à la semaine") }
    fun deletePlan(p: Planned) { db.deletePlan(p.id); changed() }

    /** Liste de courses de toute la semaine (quantités ajustées au nombre de personnes prévu). */
    fun weekToShopping() = viewModelScope.launch(Dispatchers.IO) {
        var n = 0
        for (p in plan()) {
            val r = recipes.get(p.recipeId) ?: continue
            val f = p.servings.toDouble() / (r.servings ?: p.servings)
            n += db.addShopping(r.ingredients.map { Quantities.scale(it.text, f) }, r.title)
        }
        withContext(Dispatchers.Main) { changed(); say(if (n == 0) "Rien de nouveau à ajouter" else "$n ingrédients ajoutés aux courses") }
    }

    // ------------------------------------------------------------------ mises à jour

    fun checkUpdate() = viewModelScope.launch { updater.check() }
    fun installUpdate(r: Updater.Release) = viewModelScope.launch { updater.downloadAndInstall(r) }
}
