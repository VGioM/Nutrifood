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
import app.nutrifood.data.BackupFormat
import app.nutrifood.data.BackupWorker
import app.nutrifood.data.Ciqual
import app.nutrifood.data.EntryInfo
import app.nutrifood.data.Stats
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Levels
import app.nutrifood.data.Nutrients
import app.nutrifood.data.OpenFoodFacts
import app.nutrifood.data.Planned
import app.nutrifood.data.Profile
import app.nutrifood.data.Targets
import app.nutrifood.data.Product
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeNutrition
import app.nutrifood.data.ShoppingItem
import app.nutrifood.data.ShopsWorker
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
    data object Profile : Screen
    data object Advice : Screen
    data object Stats : Screen
    data object Backup : Screen
    data object Stores : Screen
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
        // Valeurs, allergènes et régime de chaque recette (calculés une fois, puis gardés)
        viewModelScope.launch { runCatching { app.facts.ensure() } }
        if (app.prefs.getBoolean("autoUpdate", true)) viewModelScope.launch { updater.check() }
    }

    // ------------------------------------------------------------------ recettes

    fun recipe(id: String): Recipe? = recipes.get(id)

    /** Ajoute les ingrédients (à la bonne quantité) à la liste de courses. */
    fun addToShopping(r: Recipe, lines: List<String>, factor: Double) = viewModelScope.launch(Dispatchers.IO) {
        val n = db.addShopping(lines.map { Quantities.scale(it, factor) }, r.title)
        if (n > 0) ShopsWorker.enqueue(app)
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

    private fun refreshFacts() { app.facts.invalidate(); viewModelScope.launch { runCatching { app.facts.ensure() } } }

    /** Enregistre et attend que la recette soit dans la liste (pour l'ouvrir juste après). */
    suspend fun saveRecipeNow(r: Recipe) { withContext(Dispatchers.IO) { recipes.saveOwn(listOf(r)) }; say("Recette enregistrée"); refreshFacts() }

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

    fun updateEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) { db.updateEntry(e); withContext(Dispatchers.Main) { changed() } }

    fun restoreEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) { db.restoreEntry(e); withContext(Dispatchers.Main) { changed() } }

    fun searchFoods(q: String): List<CiqualFood> = Ciqual.search(app.foods.all, q)

    suspend fun guessMeal(b: Bitmap): List<MealVision.Guess> = withContext(Dispatchers.Default) { app.vision.guess(b) }

    fun foodByCode(code: String): CiqualFood? = app.foods.all.firstOrNull { it.code == code }

    // ------------------------------------------------------------------ courses, placard, semaine

    fun shopping(): List<ShoppingItem> = db.shopping()
    fun addShopping(text: String) { db.addShopping(listOf(text), null); changed(); ShopsWorker.enqueue(app) }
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

    // ------------------------------------------------------------------ profil, objectifs, conseils

    /** Enregistre le profil ; objectifs recalculés si le calcul automatique est actif. */
    fun setProfile(p: Profile) {
        val before = app.profile.profile.value.weightKg
        app.profile.set(p)
        // Historique du poids (pour suivre son évolution dans les statistiques)
        p.weightKg?.let { w -> if (w != before || db.weights().isEmpty()) viewModelScope.launch(Dispatchers.IO) { db.setWeight(LocalDate.now(), w) } }
        if (p.autoGoals) Targets.compute(p)?.let { app.goals.set(it) }
    }

    val healthPermissions = setOf(
        androidx.health.connect.client.permission.HealthPermission.getReadPermission(androidx.health.connect.client.records.WeightRecord::class),
        androidx.health.connect.client.permission.HealthPermission.getReadPermission(androidx.health.connect.client.records.HeightRecord::class),
    )

    fun healthAvailable(): Boolean = androidx.health.connect.client.HealthConnectClient.getSdkStatus(app) == androidx.health.connect.client.HealthConnectClient.SDK_AVAILABLE

    fun healthPermissionContract() = androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()

    /** Dernier poids et dernière taille enregistrés dans Santé Connect. */
    suspend fun importFromHealth(granted: Set<String>) {
        if (!granted.containsAll(healthPermissions)) { say("Autorisation refusée : rien n'a été importé."); return }
        val result = runCatching {
            val client = androidx.health.connect.client.HealthConnectClient.getOrCreate(app)
            val range = androidx.health.connect.client.time.TimeRangeFilter.after(java.time.Instant.now().minus(java.time.Duration.ofDays(3650)))
            val w = client.readRecords(androidx.health.connect.client.request.ReadRecordsRequest(androidx.health.connect.client.records.WeightRecord::class, range))
                .records.maxByOrNull { it.time }?.weight?.inKilograms
            val h = client.readRecords(androidx.health.connect.client.request.ReadRecordsRequest(androidx.health.connect.client.records.HeightRecord::class, range))
                .records.maxByOrNull { it.time }?.height?.inMeters
            w to h
        }
        result.onSuccess { (w, h) ->
            if (w == null && h == null) { say("Aucun poids ni taille dans Santé Connect."); return }
            val p = app.profile.profile.value
            setProfile(p.copy(weightKg = w?.let { Math.round(it * 10) / 10.0 } ?: p.weightKg, heightCm = h?.let { Math.round(it * 100).toInt() } ?: p.heightCm))
            say(listOfNotNull(w?.let { "poids ${Math.round(it * 10) / 10.0} kg" }, h?.let { "taille ${Math.round(it * 100)} cm" }).joinToString(" et ", "Importé : "))
        }.onFailure { say("Lecture de Santé Connect impossible : ${it.message}") }
    }

    // ------------------------------------------------------------------ sauvegarde

    /** Écrit une sauvegarde complète dans le fichier choisi. */
    fun exportBackup(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(app.backup.export().toByteArray()) } }
        withContext(Dispatchers.Main) { say(if (r.isSuccess) "Sauvegarde enregistrée" else "Sauvegarde impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    /** Lit une sauvegarde (sans rien changer) : son contenu, à confirmer. */
    suspend fun readBackup(uri: android.net.Uri): Result<BackupFormat.Content> = withContext(Dispatchers.IO) {
        runCatching { BackupFormat.decode(app.contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() }) }
    }

    fun restoreBackup(c: BackupFormat.Content) = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.backup.restore(c) }
        if (r.isSuccess) { app.facts.invalidate(); runCatching { app.facts.ensure() } }
        withContext(Dispatchers.Main) { changed(); say(if (r.isSuccess) "Sauvegarde restaurée" else "Restauration impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    /** Dossier des sauvegardes automatiques (null pour les arrêter). */
    fun setBackupFolder(uri: android.net.Uri?) {
        val old = app.backup.folder
        if (old != null && old != uri) runCatching {
            app.contentResolver.releasePersistableUriPermission(old, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        if (uri != null) app.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        app.backup.folder = uri
        BackupWorker.schedule(app, uri != null)
        if (uri != null) backupNow() else changed()
    }

    fun backupNow() = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.backup.saveToFolder() }
        withContext(Dispatchers.Main) { changed(); say(if (r.isSuccess) "Sauvegardé dans le dossier" else "Sauvegarde impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    // ------------------------------------------------------------------ statistiques

    /** Infos utiles aux statistiques sur chaque ligne du journal (aliment Ciqual, recette, produit). */
    fun entryInfo(): (JournalEntry) -> EntryInfo {
        val foods = app.foods.all
        val byCode = foods.associateBy { it.code }
        val byName = foods.associateBy { it.name.lowercase() }
        val products = HashMap<String, Product?>()
        return { e ->
            val src = e.source.orEmpty()
            when {
                src.startsWith("recette:") -> EntryInfo(recipe = true, cuisine = recipes.get(src.removePrefix("recette:"))?.origins?.firstOrNull())
                src.startsWith("produit:") -> products.getOrPut(src) { db.product(src.removePrefix("produit:")) }.let { p ->
                    EntryInfo(nutriScore = p?.nutriScore, nova = p?.nova)
                }
                else -> (byCode[src.removePrefix("ciqual:")] ?: byName[e.name.lowercase()])?.let { f ->
                    EntryInfo(group = f.group, fruitVeg = Stats.isFruitVeg(f))
                } ?: EntryInfo()
            }
        }
    }

    // ------------------------------------------------------------------ mises à jour

    fun checkUpdate() = viewModelScope.launch { updater.check() }
    fun installUpdate(r: Updater.Release) = viewModelScope.launch { updater.downloadAndInstall(r) }
}
