package app.nutrifood.ui

import android.content.Intent
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Meals
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeNutrition
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/** Repas par défaut selon l'heure. */
fun mealNow(): Int = LocalTime.now().hour.let { h -> when { h < 10 -> 0; h < 15 -> 1; h < 18 -> 3; else -> 2 } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeScreen(vm: AppViewModel, id: String) {
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val r = remember(all, id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val favorites by vm.recipes.favorites.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val base = r.servings ?: 4
    var servings by rememberSaveable(id) { mutableIntStateOf(base) }
    val factor = servings.toDouble() / base
    val checked = remember(id) { mutableStateListOf<Int>() }
    var eating by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val estimate by produceState<RecipeNutrition.Estimate?>(null, r) { value = vm.nutrition(r) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = {
                IconButton(onClick = { vm.recipes.toggleFavorite(r.id) }) {
                    if (r.id in favorites) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.primary) else Icon(Icons.Rounded.FavoriteBorder, "Ajouter aux favoris")
                }
                IconButton(onClick = { planning = true }) { Icon(Icons.Rounded.CalendarMonth, "Prévoir dans la semaine") }
                IconButton(onClick = {
                    val text = buildString {
                        appendLine(r.title); appendLine()
                        appendLine("Ingrédients (pour $servings) :"); r.lines.forEach { appendLine(if (it.header) "\n${it.text} :" else "• " + Quantities.scale(it.text, factor)) }
                        appendLine(); appendLine("Préparation :")
                        var n = 0; r.steps.forEach { appendLine(if (it.header) "\n${it.text} :" else "${++n}. ${it.text}") }
                        r.sourceUrl?.let { appendLine(); appendLine(it) }
                    }
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), r.title))
                }) { Icon(Icons.Rounded.Share, "Partager") }
                if (r.own) {
                    IconButton(onClick = { vm.push(Screen.EditRecipe(r.id)) }) { Icon(Icons.Rounded.Edit, "Modifier") }
                    IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Supprimer") }
                }
            },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            r.imageUrl?.let { url ->
                AsyncImage(url, null, Modifier.fillMaxWidth().aspectRatio(16f / 10f).padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(r.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                r.altTitle?.let { Text("≈ $it (traduction automatique du nom)", fontSize = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = c.onSurfaceVariant) }
                val meta = listOfNotNull(r.kinds.firstOrNull(), r.origins.firstOrNull()?.let { "Cuisine $it" + (r.origins.getOrNull(1)?.let { reg -> " ($reg)" } ?: "") }, r.minutes?.let { Quantities.formatDuration(it * 60) }) + r.tags
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), fontSize = 14.sp, color = c.onSurfaceVariant)
                r.description?.let { Text(it, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
                // Mes allergies et mon régime
                val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
                val lines = remember(r) { r.ingredients.map { it.text + " " + it.keys.joinToString(" ") } }
                val mine = remember(r, profile) { app.nutrifood.data.Dietary.allergensIn(lines).intersect(profile.allergies) }
                val dietOk = remember(r, profile) { app.nutrifood.data.Dietary.fitsDiet(lines, r.tags, profile.diet) }
                if (mine.isNotEmpty()) app.nutrifood.ui.TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.BAD,
                    "Contient : " + mine.joinToString(", ") { it.label.lowercase() } + " (tes allergies)"))
                if (!dietOk) app.nutrifood.ui.TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.WARN, "Pas ${profile.diet.label.lowercase()} d'après ses ingrédients"))

                // Valeurs nutritionnelles estimées
                estimate?.takeIf { it.known * 2 >= it.total && it.known >= 2 && (it.perServing.kcal ?: 0.0) > 0 }?.let { e ->
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh).padding(12.dp)) {
                        NutriCell("kcal", e.perServing.kcal); NutriCell("protéines", e.perServing.proteins, "g")
                        NutriCell("glucides", e.perServing.carbs, "g"); NutriCell("lipides", e.perServing.fat, "g")
                    }
                    Text("Par personne, estimé à partir de ${e.known} ingrédient${if (e.known > 1) "s" else ""} sur ${e.total} (table Ciqual).",
                        fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }

                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingrédients", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (servings > 1) servings-- }) { Icon(Icons.Rounded.Remove, "Moins de personnes") }
                    Text("$servings pers.", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    IconButton(onClick = { if (servings < 50) servings++ }) { Icon(Icons.Rounded.Add, "Plus de personnes") }
                }
                if (r.servings == null) Text("Nombre de personnes non précisé par la recette : 4 par défaut.", fontSize = 12.sp, color = c.onSurfaceVariant)
                r.lines.forEachIndexed { i, l ->
                    if (l.header) Text(l.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    else Row(Modifier.fillMaxWidth().clickable { if (i in checked) checked.remove(i) else checked.add(i) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(i in checked, { if (it) checked.add(i) else checked.remove(i) })
                        Text(Quantities.scale(l.text, factor), fontSize = 16.sp,
                            color = if (i in checked) c.onSurfaceVariant else c.onSurface)
                    }
                }
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val lines = r.lines.withIndex().filter { !it.value.header && it.index !in checked }.map { it.value.text }
                        vm.addToShopping(r, lines, factor)
                    }) {
                        Icon(Icons.Rounded.ShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (checked.isEmpty()) "Ajouter aux courses" else "Ajouter ce qui manque")
                    }
                }
                if (checked.isNotEmpty()) Text("Coche ce que tu as déjà : seul le reste part dans les courses.", fontSize = 12.sp, color = c.onSurfaceVariant)

                Text("Préparation", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                var n = 0
                r.steps.forEach { s ->
                    if (s.header) Text(s.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    else {
                        n++
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                                Text("$n", fontSize = 13.sp, color = c.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(s.text, fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (r.tips.isNotEmpty()) {
                    Text("Conseils", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
                    r.tips.forEach { Text("• $it", fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                r.sourceUrl?.let { url ->
                    Text(when {
                        r.own -> "Source : $url"
                        r.id.startsWith("en-") -> "Recette du Cookbook de Wikibooks (licence CC BY-SA), traduite automatiquement de l'anglais : voir l'original"
                        r.id.startsWith("es-") -> "Recette de Wikilibros (licence CC BY-SA), traduite automatiquement de l'espagnol : voir l'original"
                        r.id.startsWith("it-") -> "Recette de Wikibooks en italien (licence CC BY-SA), traduite automatiquement : voir l'original"
                        r.id.startsWith("de-") -> "Recette du Kochbuch de Wikibooks (licence CC BY-SA), traduite automatiquement de l'allemand : voir l'original"
                        else -> "Recette de Wikilivres (licence CC BY-SA) : voir la page d'origine"
                    }, fontSize = 13.sp, color = c.primary,
                        modifier = Modifier.padding(top = 16.dp).clickable { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) })
                }
                Spacer(Modifier.height(100.dp))
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { eating = true }, modifier = Modifier.weight(1f)) { Text("J'en ai mangé") }
            Button(onClick = { vm.push(Screen.Cook(r.id, servings)) }, modifier = Modifier.weight(1f)) { Text("Cuisiner") }
        }
    }
    if (eating) EatDialog(onDismiss = { eating = false }) { day, meal, portions -> vm.ateRecipe(r, day, meal, portions); eating = false }
    if (planning) PlanDialog(base = servings, onDismiss = { planning = false }) { day, meal, n -> vm.addPlan(day, meal, r, n); planning = false }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Supprimer « ${r.title} » ?") },
        text = { Text("Cette recette sera retirée de Nutrifood.") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.deleteRecipe(r.id); vm.back() }) { Text("Supprimer", color = c.error) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } })
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NutriCell(label: String, v: Double?, unit: String = "") {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v?.let { "${it.roundToInt()}$unit" } ?: "—", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** « J'en ai mangé » : quel repas, combien de parts. */
@Composable
fun EatDialog(onDismiss: () -> Unit, onDone: (LocalDate, Int, Double) -> Unit) {
    var meal by remember { mutableIntStateOf(mealNow()) }
    var portions by remember { mutableStateOf(1.0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ajouter au journal") },
        text = {
            Column {
                Meals.names.forEachIndexed { i, n ->
                    Row(Modifier.fillMaxWidth().clickable { meal = i }, verticalAlignment = Alignment.CenterVertically) { RadioButton(meal == i, { meal = i }); Text(n) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Parts", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (portions > 0.5) portions -= 0.5 }) { Icon(Icons.Rounded.Remove, "Moins") }
                    Text(Quantities.format(portions), fontSize = 18.sp)
                    IconButton(onClick = { portions += 0.5 }) { Icon(Icons.Rounded.Add, "Plus") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(LocalDate.now(), meal, portions) }) { Text("Ajouter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Prévoir la recette un jour de la semaine (aujourd'hui et les 13 jours suivants). */
@Composable
fun PlanDialog(base: Int, onDismiss: () -> Unit, onDone: (LocalDate, Int, Int) -> Unit) {
    val days = remember { (0..13).map { LocalDate.now().plusDays(it.toLong()) } }
    var day by remember { mutableStateOf(days[0]) }
    var meal by remember { mutableIntStateOf(2) }
    var n by remember { mutableIntStateOf(base) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Prévoir cette recette") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { d -> androidx.compose.material3.FilterChip(day == d, { day = d }, label = { Text(if (d == days[0]) "Aujourd'hui" else fmt.format(d)) }) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    listOf(1, 2).forEach { i -> androidx.compose.material3.FilterChip(meal == i, { meal = i }, label = { Text(Meals.names[i]) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Personnes", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (n > 1) n-- }) { Icon(Icons.Rounded.Remove, "Moins") }
                    Text("$n", fontSize = 18.sp)
                    IconButton(onClick = { n++ }) { Icon(Icons.Rounded.Add, "Plus") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(day, meal, n) }) { Text("Prévoir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Mode cuisine : une étape par écran, en grand, écran toujours allumé, minuteurs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookScreen(vm: AppViewModel, id: String, servings: Int) {
    val r = remember(id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BackHandler { vm.back() }
    val factor = servings.toDouble() / (r.servings ?: 4)
    // Pages : les ingrédients, puis chaque étape (avec son sous-titre)
    val pages = remember(r) {
        val out = ArrayList<Pair<String?, String>>()
        var header: String? = null
        r.steps.forEach { s -> if (s.header) header = s.text else { out += header to s.text; header = null } }
        out
    }
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    val timers = remember { mutableStateListOf<CookTimer>() }
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(r.title, maxLines = 1) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quitter") } })
        if (timers.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            timers.forEach { t -> TimerChip(t) { timers.remove(t) } }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                if (page == 0) {
                    Text("Ingrédients pour $servings", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    r.lines.forEach { l ->
                        Text(if (l.header) l.text else "• " + Quantities.scale(l.text, factor), fontSize = 20.sp, lineHeight = 28.sp,
                            fontWeight = if (l.header) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 6.dp))
                    }
                } else {
                    val (h, text) = pages[page - 1]
                    Text("Étape $page sur ${pages.size}", fontSize = 15.sp, color = c.primary)
                    h?.let { Text(it, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                    Text(text, fontSize = 24.sp, lineHeight = 34.sp, modifier = Modifier.padding(top = 12.dp))
                    val durations = remember(text) { Quantities.durations(text) }
                    FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        durations.forEach { d ->
                            AssistChip(onClick = { timers += CookTimer("Étape $page", d) }, label = { Text("Minuteur ${Quantities.formatDuration(d)}") },
                                leadingIcon = { Icon(Icons.Rounded.Timer, null) })
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0,
                modifier = Modifier.weight(1f).height(56.dp)) { Text("Précédent", fontSize = 17.sp) }
            if (pager.currentPage < pages.size) Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.weight(1f).height(56.dp)) { Text(if (pager.currentPage == 0) "Commencer" else "Suivant", fontSize = 17.sp) }
            else Button(onClick = { vm.say("Bon appétit !"); vm.back() }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Terminé", fontSize = 17.sp) }
        }
    }
}

class CookTimer(val label: String, val seconds: Int) { val start = System.currentTimeMillis() }

@Composable
private fun TimerChip(t: CookTimer, onClose: () -> Unit) {
    val context = LocalContext.current
    var left by remember { mutableIntStateOf(t.seconds) }
    var rang by remember { mutableStateOf(false) }
    LaunchedEffect(t) {
        while (true) {
            left = (t.seconds - (System.currentTimeMillis() - t.start) / 1000).toInt()
            if (left <= 0 && !rang) {
                rang = true
                runCatching {
                    context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 300, 500), -1))
                    RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
                }
            }
            delay(250)
        }
    }
    val c = MaterialTheme.colorScheme
    AssistChip(onClick = onClose,
        label = { Text(if (left > 0) "${t.label} · ${Quantities.formatDuration(left)}" else "${t.label} · terminé !",
            color = if (left > 0) c.onSurface else c.error, fontWeight = if (left > 0) FontWeight.Normal else FontWeight.Bold) },
        leadingIcon = { Icon(Icons.Rounded.Timer, null) }, trailingIcon = { Text("✕", textAlign = TextAlign.Center) })
}
