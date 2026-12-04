package app.nutrifood.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.BuildConfig
import app.nutrifood.data.Goals
import app.nutrifood.data.IngLine
import app.nutrifood.data.Meals
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.Step
import app.nutrifood.data.Text as T
import app.nutrifood.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------- Courses

@Composable
fun ShoppingScreen(vm: AppViewModel) {
    val items = remember(vm.revision) { vm.shopping() }
    var text by remember { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Courses", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (items.any { !it.checked }) IconButton(onClick = { vm.push(Screen.Stores) }) { Icon(Icons.Rounded.Storefront, "Où faire mes courses ?") }
            if (items.isNotEmpty()) IconButton(onClick = {
                val t = items.filter { !it.checked }.joinToString("\n") { "• " + it.text }
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Liste de courses :\n$t"), "Partager la liste"))
            }) { Icon(Icons.Rounded.Share, "Partager la liste") }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Ajouter un article") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) { vm.addShopping(text); text = "" } }))
            IconButton(onClick = { if (text.isNotBlank()) { vm.addShopping(text); text = "" } }) { Icon(Icons.Rounded.Add, "Ajouter") }
        }
        if (items.isEmpty()) Hint("Ta liste est vide. Ajoute des articles ici, ou depuis une recette (« Ajouter aux courses ») ou ta semaine.")
        LazyColumn(Modifier.weight(1f)) {
            items(items, key = { it.id }) { it2 ->
                Row(Modifier.fillMaxWidth().clickable { vm.toggle(it2) }.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(it2.checked, { _ -> vm.toggle(it2) })
                    Column(Modifier.weight(1f)) {
                        Text(it2.text, color = if (it2.checked) c.onSurfaceVariant else c.onSurface,
                            textDecoration = if (it2.checked) TextDecoration.LineThrough else null)
                        it2.recipe?.let { r -> Text(r, fontSize = 12.sp, color = c.onSurfaceVariant) }
                    }
                    IconButton(onClick = { vm.deleteShopping(it2) }) { Icon(Icons.Rounded.Close, "Retirer", tint = c.onSurfaceVariant) }
                }
            }
        }
        if (items.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.clearChecked() }, enabled = items.any { it.checked }, modifier = Modifier.weight(1f)) { Text("Retirer les cochés") }
            OutlinedButton(onClick = { clearing = true }, modifier = Modifier.weight(1f)) { Text("Tout vider") }
        }
    }
    if (clearing) AlertDialog(onDismissRequest = { clearing = false }, title = { Text("Vider la liste ?") }, text = { Text("Tous les articles seront retirés.") },
        confirmButton = { TextButton(onClick = { vm.clearShopping(); clearing = false }) { Text("Vider", color = c.error) } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("Annuler") } })
}

// ---------------------------------------------------------------------- Plus

@Composable
fun MoreScreen(vm: AppViewModel) {
    val update by vm.updater.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Plus", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp))
        MoreRow(Icons.Rounded.Person, "Mon profil et objectifs", "Poids, objectif (perdre, garder, muscle), allergies, régime") { vm.push(Screen.Profile) }
        MoreRow(Icons.Rounded.Lightbulb, "Conseils pour mon objectif", "Ce qui manque, idées de repas, aliments à privilégier") { vm.push(Screen.Advice) }
        MoreRow(Icons.Rounded.BarChart, "Statistiques", "Jour, semaine, mois, année : récapitulatifs, évolution, comparatifs") { vm.push(Screen.Stats) }
        MoreRow(Icons.Rounded.Backup, "Sauvegarde", "Journal, courses, recettes… dans un dossier, chaque jour ; restaurer") { vm.push(Screen.Backup) }
        MoreRow(Icons.Rounded.Kitchen, "Mon placard", "Ce que tu as chez toi : trouve quoi cuisiner avec") { vm.push(Screen.Pantry) }
        MoreRow(Icons.Rounded.CalendarMonth, "Ma semaine", "Repas prévus, et la liste de courses qui va avec") { vm.push(Screen.Week) }
        MoreRow(Icons.AutoMirrored.Rounded.MenuBook, "Mes recettes", "Écrire, importer depuis un lien ou un fichier, exporter") { vm.push(Screen.MyRecipes) }
        MoreRow(Icons.Rounded.SystemUpdate, "Mises à jour", when (val u = update) {
            is Updater.State.Available -> "Version ${u.release.version} disponible"
            else -> "Version ${BuildConfig.VERSION_NAME}"
        }) { vm.push(Screen.Settings) }
        MoreRow(Icons.Rounded.Info, "À propos et sources", "Recettes, données, licences") { vm.push(Screen.Settings) }
    }
}

@Composable
private fun MoreRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(vm: AppViewModel, title: String, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { actions() })
        content()
    }
}

// ---------------------------------------------------------------------- Placard

@Composable
fun PantryScreen(vm: AppViewModel) = Page(vm, "Mon placard") {
    val items = remember(vm.revision) { vm.pantry() }
    var text by remember { mutableStateOf("") }
    val suggestions = remember(text) {
        if (text.length < 2) emptyList() else vm.recipes.vocabulary.filter { T.norm(it).startsWith(T.norm(text)) }.take(6)
    }
    fun add(s: String) { if (s.isNotBlank()) { vm.addPantry(s.trim()); text = "" } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text("Note ce que tu as chez toi. Dans Recettes › « Avec mes ingrédients », le bouton placard les ajoute d'un coup.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Riz, œufs, tomates…") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add(text) }))
            IconButton(onClick = { add(text) }) { Icon(Icons.Rounded.Add, "Ajouter") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { suggestions.forEach { s -> TextButton(onClick = { add(s) }) { Text("+ $s") } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            items.forEach { s -> InputChip(true, { vm.removePantry(s) }, label = { Text(s) }, trailingIcon = { Icon(Icons.Rounded.Close, "Retirer $s", Modifier.size(16.dp)) }) }
        }
        if (items.isNotEmpty()) Button(onClick = { vm.tab = Tab.RECIPES; vm.stack.clear(); vm.pantrySearch = items }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text("Que cuisiner avec mon placard ?")
        }
    }
}

// ---------------------------------------------------------------------- Semaine

@Composable
fun WeekScreen(vm: AppViewModel) = Page(vm, "Ma semaine") {
    val plan = remember(vm.revision, vm.weekStart) { vm.plan() }
    val fmt = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH) }
    val c = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.weekStart = vm.weekStart.minusWeeks(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Semaine précédente") }
                Text("Semaine du ${DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH).format(vm.weekStart)}", fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { vm.weekStart = vm.weekStart.plusWeeks(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Semaine suivante") }
            }
            if (plan.isEmpty()) Hint("Rien de prévu. Depuis une recette, touche le calendrier pour la prévoir un jour de la semaine.")
            else FilledTonalButton(onClick = { vm.weekToShopping() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Ajouter tous les ingrédients aux courses")
            }
        }
        (0..6).map { vm.weekStart.plusDays(it.toLong()) }.forEach { d ->
            val list = plan.filter { it.day == d }
            item(key = d.toString()) {
                Text(fmt.format(d).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.SemiBold, color = c.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 14.dp))
                if (list.isEmpty()) Text("—", color = c.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp))
                list.forEach { p ->
                    val r = vm.recipe(p.recipeId)
                    Row(Modifier.fillMaxWidth().clickable(enabled = r != null) { vm.push(Screen.RecipeView(p.recipeId)) }.padding(start = 20.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(r?.title ?: "Recette supprimée")
                            Text("${Meals.names[p.meal]} · ${p.servings} pers.", fontSize = 13.sp, color = c.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.deletePlan(p) }) { Icon(Icons.Rounded.Close, "Retirer", tint = c.onSurfaceVariant) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

// ---------------------------------------------------------------------- Mes recettes

@Composable
fun MyRecipesScreen(vm: AppViewModel) {
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val own = remember(all) { all.orEmpty().filter { it.own } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(false) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { vm.importFile(uri) }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(RecipeJson.encodeAll(own).toByteArray()) } }
            withContext(Dispatchers.Main) { vm.say("${own.size} recettes exportées") }
        }
    }
    Page(vm, "Mes recettes") {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Button(onClick = { vm.push(Screen.EditRecipe(null)) }, modifier = Modifier.fillMaxWidth()) { Text("Écrire une recette") }
                    OutlinedButton(onClick = { link = true }, modifier = Modifier.fillMaxWidth()) { Text("Importer depuis un lien (Marmiton, 750g, blog…)") }
                    OutlinedButton(onClick = { openFile.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Importer un fichier de recettes (.json)")
                    }
                    if (own.isNotEmpty()) OutlinedButton(onClick = { saveFile.launch("mes-recettes.json") }, modifier = Modifier.fillMaxWidth()) { Text(if (own.size == 1) "Exporter ma recette" else "Exporter mes ${own.size} recettes") }
                    Text("Astuce : depuis le navigateur, « Partager » une page de recette vers Nutrifood l'importe directement.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                }
                if (own.isEmpty()) Hint("Aucune recette à toi pour l'instant.") else Section("${own.size} recette${if (own.size > 1) "s" else ""}")
            }
            items(own, key = { it.id }) { r ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Screen.RecipeView(r.id)) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RecipeThumb(r, 48); Spacer(Modifier.width(12.dp))
                    Text(r.title, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (link) ImportLinkDialog(vm) { link = false }
}

@Composable
fun ImportLinkDialog(vm: AppViewModel, initial: String = "", onDone: () -> Unit) {
    var url by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun go() {
        busy = true; error = null
        scope.launch {
            vm.importFromWeb(url.trim()).onSuccess { r -> vm.saveRecipeNow(r); onDone(); vm.push(Screen.RecipeView(r.id)) }
                .onFailure { error = app.nutrifood.update.friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (initial.startsWith("http")) go() }
    AlertDialog(onDismissRequest = onDone, title = { Text("Importer une recette") },
        text = {
            Column {
                OutlinedTextField(url, { url = it; error = null }, label = { Text("Lien de la page") }, singleLine = true, isError = error != null,
                    supportingText = { error?.let { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = url.startsWith("http") && !busy, onClick = { go() }) { Text("Importer") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Annuler") } })
}

/** Écrire ou modifier une recette à soi. */
@Composable
fun EditRecipeScreen(vm: AppViewModel, id: String?) {
    val old = remember(id) { id?.let { vm.recipe(it) } }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var servings by remember { mutableStateOf((old?.servings ?: 4).toString()) }
    var kind by remember { mutableStateOf(old?.kinds?.firstOrNull()) }
    var ingredients by remember { mutableStateOf(old?.lines?.joinToString("\n") { if (it.header) "# ${it.text}" else it.text } ?: "") }
    var steps by remember { mutableStateOf(old?.steps?.joinToString("\n") { if (it.header) "# ${it.text}" else it.text } ?: "") }
    val ok = title.isNotBlank() && ingredients.isNotBlank() && steps.isNotBlank()
    val scope = rememberCoroutineScope()
    Page(vm, if (old == null) "Nouvelle recette" else "Modifier", actions = {
        TextButton(enabled = ok, onClick = {
            val r = Recipe(
                id = old?.id ?: ("ma-" + T.slug(title) + "-" + System.currentTimeMillis().toString(36)), title = title.trim(),
                kinds = listOfNotNull(kind), lines = ingredients.lines().map { it.trim() }.filter { it.isNotBlank() }
                    .map { if (it.startsWith("#")) IngLine(it.trimStart('#', ' '), header = true) else IngLine(it.trimStart('-', '•', '*', ' ')) },
                steps = steps.lines().map { it.trim() }.filter { it.isNotBlank() }
                    .map { if (it.startsWith("#")) Step(it.trimStart('#', ' '), true) else Step(it.replace(Regex("^\\d+[.)]\\s*"), "")) },
                servings = servings.toIntOrNull()?.takeIf { it in 1..100 }, description = old?.description, image = old?.image,
                source = old?.source, own = true, tags = old?.tags.orEmpty(), origins = old?.origins.orEmpty(), minutes = old?.minutes,
            )
            scope.launch { vm.saveRecipeNow(r); vm.back() }
        }) { Text("Enregistrer") }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Nom") }, singleLine = true)
            OutlinedTextField(servings, { servings = it.filter { c -> c.isDigit() }.take(3) }, Modifier.padding(top = 8.dp), label = { Text("Personnes") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                listOf("Plat", "Dessert", "Entrée", "Soupe", "Accompagnement", "Sauce", "Pain", "Boisson").forEach { k ->
                    androidx.compose.material3.FilterChip(kind == k, { kind = if (kind == k) null else k }, label = { Text(k) })
                }
            }
            OutlinedTextField(ingredients, { ingredients = it }, Modifier.fillMaxWidth().padding(top = 8.dp).height(200.dp), label = { Text("Ingrédients (un par ligne)") },
                supportingText = { Text("« 200 g de farine » : la quantité au début s'ajuste au nombre de personnes. « # Pâte » pour un sous-titre.") })
            OutlinedTextField(steps, { steps = it }, Modifier.fillMaxWidth().padding(top = 8.dp).height(260.dp), label = { Text("Étapes (une par ligne)") })
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ---------------------------------------------------------------------- Objectifs, mises à jour, à propos

@Composable
fun SettingsScreen(vm: AppViewModel) = Page(vm, "Réglages") {
    val update by vm.updater.state.collectAsStateWithLifecycle()
    var auto by remember { mutableStateOf(vm.app.prefs.getBoolean("autoUpdate", true)) }
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Section0("Objectifs")
        Text("Objectifs, profil, allergies et régime : Plus › Mon profil et objectifs.", fontSize = 14.sp,
            color = c.primary, modifier = Modifier.clickable { vm.push(Screen.Profile) }.padding(vertical = 6.dp))
        Section0("Mises à jour de Nutrifood")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Version ${BuildConfig.VERSION_NAME}")
                Text(when (val u = update) {
                    Updater.State.UpToDate -> "Nutrifood est à jour."
                    is Updater.State.Error -> "Vérification impossible : ${u.message}"
                    is Updater.State.Available -> u.note ?: "Version ${u.release.version} disponible"
                    else -> "Depuis les versions publiées sur GitHub"
                }, fontSize = 13.sp, color = c.onSurfaceVariant)
            }
            when (val u = update) {
                Updater.State.Checking, Updater.State.Installing -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                is Updater.State.Downloading -> Text("${(u.progress * 100).toInt()} %", color = c.primary)
                is Updater.State.Available -> TextButton(onClick = { vm.installUpdate(u.release) }) { Text("Installer") }
                else -> TextButton(onClick = { vm.checkUpdate() }) { Text("Rechercher") }
            }
        }
        when (val u = update) {
            is Updater.State.Downloading -> Column {
                Text("Téléchargement de la version ${u.release.version} : ${(u.progress * 100).toInt()} %", fontSize = 13.sp, color = c.primary)
                LinearProgressIndicator({ u.progress }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            Updater.State.Installing -> Text("Installation… confirme dans la fenêtre d'Android si elle s'affiche.", fontSize = 13.sp, color = c.primary)
            is Updater.State.Available -> if (u.release.notes.isNotBlank()) Column(Modifier.padding(top = 6.dp)) {
                Text("Ce qu'apporte la mise à jour", fontSize = 13.sp, color = c.primary)
                Text(u.release.notes.replace(Regex("(?m)^- "), "• "), fontSize = 14.sp)
            }
            else -> {}
        }
        Row(Modifier.fillMaxWidth().clickable { auto = !auto; vm.app.prefs.edit().putBoolean("autoUpdate", auto).apply() }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Vérifier à l'ouverture", modifier = Modifier.weight(1f))
            Switch(auto, { auto = it; vm.app.prefs.edit().putBoolean("autoUpdate", it).apply() })
        }

        Section0("À propos et sources")
        Text("Nutrifood ne contient ni publicité ni pistage, et ne demande aucun compte. Ton journal, tes recettes et tes listes restent sur le téléphone. " +
            "Internet sert seulement à lire les fiches produits (Open Food Facts), afficher les photos des recettes, importer une recette depuis un lien et vérifier les mises à jour.",
            fontSize = 14.sp)
        val sources = listOf(
            "Recettes : Wikilivres « Livre de cuisine » et les livres de cuisine Wikibooks anglais, espagnol, italien et allemand (traduits automatiquement), licence CC BY-SA 4.0" to "https://fr.wikibooks.org/wiki/Livre_de_cuisine",
            "Valeurs nutritionnelles : table Ciqual 2020 de l'ANSES (licence ouverte Etalab)" to "https://ciqual.anses.fr",
            "Produits : Open Food Facts (licence ODbL)" to "https://world.openfoodfacts.org",
            "Reconnaissance des plats : MobileCLIP d'Apple (licence Apple, voir le dépôt)" to "https://github.com/apple/ml-mobileclip",
            "Lecture des codes-barres : ZXing (Apache 2.0)" to "https://github.com/zxing/zxing",
            "Code source de Nutrifood (GPL 3.0)" to "https://github.com/VGioM/Nutrifood",
        )
        sources.forEach { (t, u) ->
            Text(t, fontSize = 14.sp, color = c.primary, modifier = Modifier.fillMaxWidth().clickable {
                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)))
            }.padding(vertical = 6.dp))
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Section0(t: String) = Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))

@Composable
private fun GoalField(label: String, value: Int, onChange: (Int) -> Unit) {
    var t by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(t, { v -> t = v.filter { it.isDigit() }.take(5); t.toIntOrNull()?.takeIf { it in 1..20000 }?.let(onChange) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
}
