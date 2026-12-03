package app.nutrifood.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.ai.MealVision
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.EntryEdit
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Meals
import app.nutrifood.data.Nutrients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

fun dayLabel(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Aujourd'hui"
    LocalDate.now().minusDays(1) -> "Hier"
    else -> dayFmt.format(d).replaceFirstChar { it.uppercase() }
}

@Composable
fun JournalScreen(vm: AppViewModel, snack: androidx.compose.material3.SnackbarHostState) {
    val day = vm.day
    val entries = remember(day, vm.revision) { vm.db.entries(day) }
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val total = entries.fold(Nutrients()) { a, e -> a + e.values }
    val week = remember(day, vm.revision) { vm.db.kcalByDay(day.minusDays(6), day) }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<JournalEntry?>(null) }
    var pickDate by remember { mutableStateOf(false) }
    if (pickDate) DayPickerDialog(day, onDismiss = { pickDate = false }) { vm.day = it; pickDate = false }
    editing?.let { e ->
        EditEntryDialog(e, onDismiss = { editing = null }, onSave = { vm.updateEntry(it); editing = null }, onDelete = {
            editing = null
            vm.deleteEntry(e)
            scope.launch {
                if (snack.showSnackbar("« ${e.name} » retiré", "Annuler", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) vm.restoreEntry(e)
            }
        })
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Journal", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.push(Screen.Stats) }) { Icon(Icons.Rounded.BarChart, "Statistiques") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Jour précédent") }
                Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Choisir une date") { pickDate = true }.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp), tint = c.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(dayLabel(day), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
                IconButton(onClick = { vm.day = day.plusDays(1) }, enabled = day < LocalDate.now()) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Jour suivant") }
            }
            // Calories du jour par rapport à l'objectif
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh).padding(16.dp)) {
                val kcal = total.kcal ?: 0.0
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${kcal.roundToInt()}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(" / ${goals.kcal} kcal", fontSize = 16.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 5.dp))
                    Spacer(Modifier.weight(1f))
                    val left = goals.kcal - kcal.roundToInt()
                    Text(if (left >= 0) "reste $left" else "${-left} de plus", color = if (left >= 0) c.primary else c.error, modifier = Modifier.padding(bottom = 5.dp))
                }
                LinearProgressIndicator({ (kcal / goals.kcal).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = if (kcal > goals.kcal * 1.1) c.error else c.primary)
                Row {
                    Macro("Protéines", total.proteins, goals.proteins); Macro("Glucides", total.carbs, goals.carbs); Macro("Lipides", total.fat, goals.fat)
                }
                // Les 7 derniers jours
                Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    (6 downTo 0).map { day.minusDays(it.toLong()) }.forEach { d ->
                        val v = week[d] ?: 0.0
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).clickable { vm.day = d }) {
                            Box(Modifier.width(14.dp).height((40 * (v / goals.kcal).coerceIn(0.0, 1.3) / 1.3).dp.coerceAtLeast(2.dp))
                                .clip(RoundedCornerShape(3.dp)).background(if (d == day) c.primary else c.primary.copy(alpha = 0.35f)))
                            Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.FRENCH), fontSize = 11.sp, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(key = "conseils") {
            val totals = remember(day, vm.revision) { vm.db.totalsByDay(day.minusDays(7), day.minusDays(1)) }
            val gap = app.nutrifood.data.Advice.week(totals.values, goals)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.secondaryContainer)
                .clickable { vm.push(Screen.Advice) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Conseils pour mon objectif", fontWeight = FontWeight.SemiBold, color = c.onSecondaryContainer)
                    val protLeft = goals.proteins - (total.proteins ?: 0.0)
                    Text(when {
                        gap != null && gap.days >= 3 && gap.proteins < -0.15 -> "Cette semaine : il te manque ${(-gap.proteins * 100).roundToInt()} % de protéines en moyenne"
                        protLeft > 15 && day == LocalDate.now() -> "Encore ${protLeft.roundToInt()} g de protéines aujourd'hui : voir des idées de repas"
                        else -> "Idées de repas, aliments à privilégier, bilan de la semaine"
                    }, fontSize = 13.sp, color = c.onSecondaryContainer)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.onSecondaryContainer)
            }
        }
        Meals.names.forEachIndexed { meal, name ->
            val list = entries.filter { it.meal == meal }
            item(key = "m$meal") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${list.sumOf { it.values.kcal ?: 0.0 }.roundToInt()} kcal", color = c.onSurfaceVariant)
                    IconButton(onClick = { vm.push(Screen.AddFood(day, meal)) }) { Icon(Icons.Rounded.Add, "Ajouter au $name") }
                }
            }
            items(list, key = { "e${it.id}" }) { e ->
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Modifier") { editing = e }.padding(start = 20.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(if (e.grams > 0) "${e.grams.roundToInt()} g" else null, e.values.kcal?.let { "${it.roundToInt()} kcal" }).joinToString(" · "),
                            fontSize = 13.sp, color = c.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        vm.deleteEntry(e)
                        scope.launch {
                            if (snack.showSnackbar("« ${e.name} » retiré", "Annuler", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) vm.restoreEntry(e)
                        }
                    }) { Icon(Icons.Rounded.Close, "Retirer", tint = c.onSurfaceVariant) }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Macro(label: String, v: Double?, goal: Int) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).padding(end = 8.dp)) {
        Text("$label  ${(v ?: 0.0).roundToInt()}/$goal g", fontSize = 12.sp, color = c.onSurfaceVariant)
        LinearProgressIndicator({ ((v ?: 0.0) / goal).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

/** Ajouter un aliment : recherche Ciqual, récents, produits scannés, photo du repas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodScreen(vm: AppViewModel, day: LocalDate, meal: Int) {
    var tab by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Triple<String, Nutrients, Double?>?>(null) } // nom, valeurs pour 100 g, quantité proposée
    var source by remember { mutableStateOf<String?>(null) } // « ciqual:code » ou « produit:code » (pour les statistiques)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("${Meals.names[meal]} · ${dayLabel(day)}") },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        PrimaryTabRow(tab) {
            listOf("Aliments", "Récents", "Produits", "Photo").forEachIndexed { i, l -> Tab(tab == i, { tab = i }, text = { Text(l) }) }
        }
        when (tab) {
            0 -> FoodSearch(vm) { f -> source = "ciqual:${f.code}"; picked = Triple(f.name, f.per100, null) }
            1 -> {
                val recent = remember(vm.revision) { vm.db.recentFoods() }
                if (recent.isEmpty()) Hint("Ce que tu ajoutes au journal apparaîtra ici pour le rajouter en un geste.")
                LazyColumn { items(recent, key = { it.id }) { e -> RecentRow(e) { vm.addFood(day, meal, e.name, if (e.grams > 0) e.grams else 100.0, perHundred(e), e.source); vm.back() } } }
            }
            2 -> {
                val products = remember(vm.revision) { vm.db.products(favFirst = true) }
                if (products.isEmpty()) Hint("Les produits que tu scannes apparaîtront ici.")
                LazyColumn {
                    items(products, key = { it.first.barcode }) { (p, _) ->
                        Row(Modifier.fillMaxWidth().clickable { source = "produit:${p.barcode}"; picked = Triple(p.name, p.per100, p.servingGrams) }.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(p.brand, p.per100.kcal?.let { "${it.roundToInt()} kcal/100 g" }).joinToString(" · "), fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            NutriScoreBadge(p.nutriScore, 26)
                        }
                    }
                }
            }
            else -> PhotoGuess(vm) { food, grams -> source = "ciqual:${food.code}"; picked = Triple(food.name, food.per100, grams) }
        }
    }
    picked?.let { (name, per100, grams) ->
        QuantityDialog(name, per100, grams, onDismiss = { picked = null }) { g -> vm.addFood(day, meal, name, g, per100, source); picked = null; vm.back() }
    }
}

/** Valeurs pour 100 g d'une ligne du journal (pour la rajouter avec une autre quantité). */
private fun perHundred(e: JournalEntry): Nutrients = if (e.grams > 0) e.values.times(100.0 / e.grams) else e.values.times(100.0)

@Composable
private fun RecentRow(e: JournalEntry, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(if (e.grams > 0) "${e.grams.roundToInt()} g" else null, e.values.kcal?.let { "${it.roundToInt()} kcal" }).joinToString(" · "),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.Add, "Ajouter")
    }
}

@Composable
private fun FoodSearch(vm: AppViewModel, onPick: (CiqualFood) -> Unit) {
    var q by remember { mutableStateOf("") }
    val results by produceState(emptyList<CiqualFood>(), q) { value = withContext(Dispatchers.Default) { if (q.length < 2) emptyList() else vm.searchFoods(q) } }
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = { Text("Pomme, riz cuit, yaourt…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(28.dp))
        if (q.length < 2) Hint("Plus de 2 000 aliments de la table Ciqual (ANSES), utilisables sans Internet.")
        else if (results.isEmpty()) Hint("Aucun aliment ne correspond. Essaie un mot plus simple.")
        LazyColumn {
            items(results, key = { it.code }) { f ->
                Row(Modifier.fillMaxWidth().clickable { onPick(f) }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${f.per100.kcal?.roundToInt() ?: "?"} kcal pour 100 g", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider(Modifier.padding(start = 20.dp))
            }
        }
    }
}

/** Photo du repas : suggestions d'aliments (sur le téléphone), on choisit puis on ajuste la portion. */
@Composable
private fun PhotoGuess(vm: AppViewModel, onPick: (CiqualFood, Double) -> Unit) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var guesses by remember { mutableStateOf<List<MealVision.Guess>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val photoFile = remember { File(context.cacheDir, "repas.jpg") }
    val photoUri = remember { FileProvider.getUriForFile(context, context.packageName + ".files", photoFile) }
    fun analyze(b: Bitmap) {
        bitmap = b; busy = true; guesses = null
        scope.launch { guesses = runCatching { vm.guessMeal(b) }.getOrElse { vm.say("Analyse impossible : ${it.message}"); emptyList() }; busy = false }
    }
    fun load(uri: android.net.Uri) = scope.launch {
        val b = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                val s = 1024f / maxOf(info.size.width, info.size.height); if (s < 1f) d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } }.getOrNull()
        }
        if (b != null) analyze(b) else vm.say("Photo illisible")
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(photoUri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { load(it) } }
    var portion by remember { mutableIntStateOf(1) }
    val grams = listOf(150.0, 250.0, 400.0)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { camera.launch(photoUri) }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Prendre") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Galerie")
                }
            }
            bitmap?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) }
            if (bitmap == null) Text("Prends ton assiette en photo : Nutrifood propose les aliments les plus ressemblants. L'analyse se fait sur le téléphone, la photo n'est envoyée nulle part. " +
                "C'est une estimation : choisis le bon aliment et ajuste la portion.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (busy) Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp)); Text("  Analyse…") }
            if (!guesses.isNullOrEmpty()) {
                // Score mesuré : un plat dépasse presque toujours 0,19, une photo sans nourriture rarement
                if (guesses!!.first().score < 0.19f) Text("Cette photo ne ressemble pas beaucoup à un plat : vérifie-la, ou cherche l'aliment dans « Aliments ».",
                    color = MaterialTheme.colorScheme.error, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                Text("Portion : ${grams[portion].roundToInt()} g", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Petite", "Moyenne", "Grande").forEachIndexed { i, l -> FilterChip(portion == i, { portion = i }, label = { Text(l) }) }
                }
                Text("C'est plutôt…", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            }
        }
        items(guesses.orEmpty(), key = { it.code }) { g ->
            val food = remember(g.code) { vm.foodByCode(g.code) }
            if (food != null) Row(Modifier.fillMaxWidth().clickable { onPick(food, grams[portion]) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(food.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("≈ ${((food.per100.kcal ?: 0.0) * grams[portion] / 100).roundToInt()} kcal pour ${grams[portion].roundToInt()} g", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!guesses.isNullOrEmpty()) item {
            Text("Pas dans la liste ? Cherche l'aliment dans l'onglet « Aliments ».", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

@Composable
fun QuantityDialog(name: String, per100: Nutrients, proposed: Double?, onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var grams by remember { mutableStateOf((proposed ?: 100.0).roundToInt().toString()) }
    val g = grams.replace(',', '.').toDoubleOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(name, maxLines = 3) },
        text = {
            Column {
                OutlinedTextField(grams, { grams = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) }, label = { Text("Quantité (g)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (g != null) {
                    val v = per100.times(g)
                    Text(listOfNotNull(v.kcal?.let { "${it.roundToInt()} kcal" }, v.proteins?.let { "protéines ${it.roundToInt()} g" },
                        v.carbs?.let { "glucides ${it.roundToInt()} g" }, v.fat?.let { "lipides ${it.roundToInt()} g" }).joinToString(" · "),
                        fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(enabled = g != null && g > 0, onClick = { onDone(g!!) }) { Text("Ajouter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Modifier une ligne du journal : nom, repas, quantité (grammes, ou portions pour une recette). */
@Composable
private fun EditEntryDialog(e: JournalEntry, onDismiss: () -> Unit, onSave: (JournalEntry) -> Unit, onDelete: () -> Unit) {
    val inGrams = e.grams > 0
    var name by remember(e.id) { mutableStateOf(EntryEdit.baseName(e)) }
    var meal by remember(e.id) { mutableIntStateOf(e.meal) }
    var amount by remember(e.id) { mutableStateOf(EntryEdit.amount(e).let { if (inGrams) it.roundToInt().toString() else app.nutrifood.data.Quantities.format(it) }) }
    val a = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Modifier") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text("Nom") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) },
                    label = { Text(if (inGrams) "Quantité (g)" else "Portions") }, singleLine = true, isError = a == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (!inGrams) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5, 1.0, 1.5, 2.0).forEach { p ->
                        val t = app.nutrifood.data.Quantities.format(p)
                        FilterChip(a == p, { amount = t }, label = { Text("×$t") })
                    }
                }
                if (a != null) {
                    val v = EntryEdit.apply(e, name, meal, a).values
                    Text(listOfNotNull(v.kcal?.let { "${it.roundToInt()} kcal" }, v.proteins?.let { "protéines ${it.roundToInt()} g" },
                        v.carbs?.let { "glucides ${it.roundToInt()} g" }, v.fat?.let { "lipides ${it.roundToInt()} g" }).joinToString(" · "),
                        fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
                Text("Repas", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                Meals.names.forEachIndexed { i, n ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { meal = i }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(meal == i, { meal = i }); Text(n)
                    }
                }
                TextButton(onClick = onDelete, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                    Text("Retirer du journal", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(enabled = a != null, onClick = { onSave(EntryEdit.apply(e, name, meal, a!!)) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Aller à une date (jamais dans le futur). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val utc = java.time.ZoneOffset.UTC
    val todayMs = LocalDate.now().atStartOfDay(utc).toInstant().toEpochMilli()
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(utc).toInstant().toEpochMilli(),
        yearRange = 2000..LocalDate.now().year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMs
        })
    androidx.compose.material3.DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) } ?: onDismiss() }) { Text("Aller à cette date") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onPick(LocalDate.now()) }) { Text("Aujourd'hui") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        }) { androidx.compose.material3.DatePicker(state, showModeToggle = true) }
}
