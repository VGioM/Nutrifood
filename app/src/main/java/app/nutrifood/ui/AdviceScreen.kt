package app.nutrifood.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Advice
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.Goal
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeFacts
import app.nutrifood.data.Tip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Couleur d'un conseil. */
@Composable
fun tipColor(l: Tip.Level): Color = when (l) {
    Tip.Level.GOOD -> Color(0xFF2E9E5B); Tip.Level.WARN -> Color(0xFFE0A100); Tip.Level.BAD -> MaterialTheme.colorScheme.error
}

@Composable
fun TipRow(t: Tip) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(tipColor(t.level)))
        Spacer(Modifier.width(10.dp))
        Text(t.text, fontSize = 15.sp, color = if (t.level == Tip.Level.BAD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (t.level == Tip.Level.BAD) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Conseils pour mon objectif : ce qui manque aujourd'hui et cette semaine, idées de repas, aliments à privilégier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdviceScreen(vm: AppViewModel) {
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val facts by vm.app.facts.facts.collectAsStateWithLifecycle()
    val today = remember(vm.revision) { vm.db.entries(LocalDate.now()).fold(Nutrients()) { a, e -> a + e.values } }
    // Les 7 jours d'avant (aujourd'hui n'est pas fini : il fausserait la moyenne)
    val week = remember(vm.revision) { vm.db.totalsByDay(LocalDate.now().minusDays(7), LocalDate.now().minusDays(1)) }
    val c = MaterialTheme.colorScheme
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.app.facts.ensure() }
    val kcalLeft = goals.kcal - (today.kcal ?: 0.0)
    val protLeft = goals.proteins - (today.proteins ?: 0.0)
    val ideas by produceState<List<Pair<Recipe, RecipeFacts>>?>(null, facts, all, profile, kcalLeft, protLeft) {
        val f = facts ?: return@produceState; val list = all ?: return@produceState
        value = withContext(Dispatchers.Default) { Advice.recipes(list, f, profile, kcalLeft, protLeft) }
    }
    val foods by produceState<List<CiqualFood>?>(null, profile) { value = withContext(Dispatchers.Default) { Advice.foods(vm.app.foods.all, profile) } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Conseils pour mon objectif") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Text("Objectif : ${profile.goal.label.lowercase()} · ${goals.kcal} kcal et ${goals.proteins} g de protéines par jour", fontSize = 14.sp, color = c.onSurfaceVariant)
                if (!profile.complete) Button(onClick = { vm.push(Screen.Profile) }, modifier = Modifier.padding(top = 8.dp)) { Text("Compléter mon profil pour des objectifs précis") }
                Head("Aujourd'hui")
                Text(if (kcalLeft >= 0) "Il te reste ${kcalLeft.roundToInt()} kcal" else "${(-kcalLeft).roundToInt()} kcal de plus que ton objectif", fontSize = 16.sp)
                Text(if (protLeft > 0) "et ${protLeft.roundToInt()} g de protéines à manger" else "Protéines : objectif atteint", fontSize = 16.sp,
                    color = if (protLeft > 20) c.primary else c.onSurface)
                Head("Les 7 derniers jours")
                val gap = Advice.week(week.values, goals)
                if (gap == null || gap.days < 2) Text("Note tes repas au moins deux jours pour voir ce qui manque en moyenne (la journée en cours n'est pas comptée).",
                    color = c.onSurfaceVariant)
                else {
                    Text("Moyenne sur ${gap.days} jour${if (gap.days > 1) "s" else ""} notés :", fontSize = 14.sp, color = c.onSurfaceVariant)
                    GapRow("Calories", gap.kcal); GapRow("Protéines", gap.proteins); GapRow("Glucides", gap.carbs); GapRow("Lipides", gap.fat)
                    weekTip(gap, profile.goal)?.let { TipRow(it) }
                }
                Head("Idées de repas pour la suite de ta journée")
                if (ideas == null) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Text("  Calcul des valeurs des recettes…") }
                else if (ideas!!.isEmpty()) Text("Aucune recette ne correspond pour l'instant.", color = c.onSurfaceVariant)
            }
            items(ideas.orEmpty(), key = { "r" + it.first.id }) { (r, f) ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Screen.RecipeView(r.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RecipeThumb(r, 48); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("≈ ${f.kcal?.roundToInt()} kcal · ${f.proteins?.roundToInt()} g de protéines par personne", fontSize = 13.sp, color = c.onSurfaceVariant)
                    }
                }
            }
            item {
                Head(when (profile.goal) { Goal.MUSCLE -> "Aliments riches en protéines"; Goal.LOSE -> "Aliments rassasiants et peu caloriques"; Goal.MAINTAIN -> "Aliments riches en fibres" })
                Text("À mettre sur ta liste de courses (sans tes allergènes" + (if (profile.diet != app.nutrifood.data.Diet.ALL) " ni ce que ton régime exclut" else "") + ").",
                    fontSize = 13.sp, color = c.onSurfaceVariant)
            }
            items(foods.orEmpty(), key = { "f" + it.code }) { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(f.per100.kcal?.let { "${it.roundToInt()} kcal" }, f.per100.proteins?.let { "protéines ${it.roundToInt()} g" },
                            f.per100.fiber?.takeIf { it >= 1 }?.let { "fibres ${it.roundToInt()} g" }).joinToString(" · ", postfix = " pour 100 g"),
                            fontSize = 13.sp, color = c.onSurfaceVariant)
                    }
                    androidx.compose.material3.TextButton(onClick = { vm.addShopping(f.name.substringBefore(',')); vm.say("Ajouté aux courses") }) { Text("+ Courses") }
                }
            }
            item {
                Head("Repères")
                generalTips(profile.goal).forEach { Text("• $it", fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                Text("Ces conseils sont des repères généraux, pas un avis médical.", fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
            }
        }
    }
}

@Composable
private fun Head(t: String) = Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
private fun GapRow(label: String, gap: Double) {
    val pct = (gap * 100).roundToInt()
    val color = when { abs(pct) <= 10 -> Color(0xFF2E9E5B); abs(pct) <= 25 -> Color(0xFFE0A100); else -> MaterialTheme.colorScheme.error }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(when { abs(pct) <= 10 -> "dans l'objectif"; pct < 0 -> "$pct %"; else -> "+$pct %" }, color = color, fontWeight = FontWeight.Medium)
    }
}

private fun weekTip(g: Advice.WeekGap, goal: Goal): Tip? = when {
    g.proteins < -0.15 -> Tip(Tip.Level.WARN, "Il te manque des protéines : œufs, poisson, viande blanche, légumineuses, skyr ou fromage blanc à chaque repas.")
    goal == Goal.LOSE && g.kcal > 0.05 -> Tip(Tip.Level.WARN, "Tu dépasses ton objectif calorique en moyenne : regarde les collations et les boissons sucrées.")
    goal == Goal.MUSCLE && g.kcal < -0.1 -> Tip(Tip.Level.WARN, "Tu manges moins que ton objectif : ajoute une collation (fruits secs, laitage, pain complet).")
    g.carbs < -0.25 -> Tip(Tip.Level.WARN, "Peu de glucides : féculents complets, fruits et légumineuses donnent de l'énergie.")
    g.fat > 0.25 -> Tip(Tip.Level.WARN, "Beaucoup de lipides : privilégie les cuissons douces et les huiles végétales en petite quantité.")
    else -> Tip(Tip.Level.GOOD, "Ta semaine est bien équilibrée par rapport à tes objectifs.")
}

private fun generalTips(goal: Goal): List<String> = when (goal) {
    Goal.LOSE -> listOf("Des légumes à chaque repas (la moitié de l'assiette) : volume et fibres pour peu de calories.",
        "Des protéines à chaque repas pour garder le muscle et tenir jusqu'au repas suivant.",
        "Limite les boissons sucrées, l'alcool et les produits ultra-transformés (NOVA 4).",
        "Vise environ 0,5 kg par semaine : plus vite, on perd aussi du muscle.")
    Goal.MUSCLE -> listOf("Des protéines réparties sur 3 à 4 repas (20 à 40 g à chaque fois).",
        "Un repas avec glucides et protéines dans les heures qui suivent l'entraînement.",
        "Des féculents complets et des bonnes graisses (huile d'olive, noix, avocat) pour l'énergie.",
        "Sans musculation régulière, les protéines en plus ne construisent pas de muscle.")
    Goal.MAINTAIN -> listOf("Cinq fruits et légumes par jour, des féculents complets, des légumineuses deux fois par semaine.",
        "Du poisson deux fois par semaine, dont un gras (sardine, maquereau, saumon).",
        "Fais-toi plaisir de temps en temps : c'est l'équilibre sur la semaine qui compte.")
}
