package app.nutrifood.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Goals
import app.nutrifood.data.Meals
import app.nutrifood.data.Period
import app.nutrifood.data.PeriodStats
import app.nutrifood.data.References
import app.nutrifood.data.Stats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val good = Color(0xFF2E9E5B)
private val warn = Color(0xFFE0A100)
// Protéines, glucides, lipides : trois teintes distinctes, toujours accompagnées de leur nom et de leur valeur
private val macroColors = listOf(Color(0xFF3B7DD8), Color(0xFF2BA39A), Color(0xFFD9822B))

private val dmy = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
private val dm = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
private val my = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)

fun periodLabel(p: Period, from: LocalDate, to: LocalDate): String = when (p) {
    Period.DAY -> dayLabel(from)
    Period.WEEK -> "Du ${dm.format(from)} au ${(if (from.year == to.year) dm else dmy).format(to)}" + if (to.year != LocalDate.now().year) " ${to.year}" else ""
    Period.MONTH -> my.format(from).replaceFirstChar { it.uppercase() }
    Period.YEAR -> from.year.toString()
}

private fun n0(v: Double?) = if (v == null) "–" else "%,d".format(Locale.FRENCH, v.roundToInt()).replace(' ', ' ').replace(' ', ' ')
private fun n1(v: Double?) = if (v == null) "–" else "%.1f".format(Locale.FRENCH, v)

private class StatsData(val cur: PeriodStats, val prev: PeriodStats, val weights: List<Pair<LocalDate, Double>>, val streak: Int, val recap: List<String>,
                        val firstDay: LocalDate?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: AppViewModel) {
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var anchor by rememberSaveable { mutableStateOf(minOf(vm.day, LocalDate.now())) }
    var pickDate by remember { mutableStateOf(false) }
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val (from, to) = period.range(anchor)
    val today = LocalDate.now()
    val data by produceState<StatsData?>(null, period, anchor, goals, vm.revision) {
        value = withContext(Dispatchers.IO) {
            val all = vm.db.allEntries()
            val weights = vm.db.weights()
            val info = vm.entryInfo()
            val cur = Stats.compute(all, from, to, period, goals, today, info)
            val (pf, pt) = period.range(period.shift(anchor, -1))
            val prev = Stats.compute(all, pf, pt, period, goals, today, info)
            val logged = all.filter { (it.values.kcal ?: 0.0) > 0 }.map { it.day }.toSet()
            StatsData(cur, prev, weights, Stats.streak(logged, today), Stats.recap(cur, prev, period, goals, weights), all.minOfOrNull { it.day })
        }
    }
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Statistiques") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { IconButton(onClick = { pickDate = true }) { Icon(Icons.Rounded.CalendarMonth, "Choisir une date") } })
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Period.entries.forEachIndexed { i, p ->
                SegmentedButton(selected = period == p, onClick = { period = p }, shape = SegmentedButtonDefaults.itemShape(i, Period.entries.size)) { Text(p.label) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { anchor = period.shift(anchor, -1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Période précédente") }
            Text(periodLabel(period, from, to), fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Choisir une date") { pickDate = true }.padding(vertical = 8.dp))
            IconButton(onClick = { anchor = minOf(period.shift(anchor, 1), today) }, enabled = to < today) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Période suivante")
            }
        }
        if (pickDate) DayPickerDialog(anchor, onDismiss = { pickDate = false }) { anchor = it; pickDate = false }

        val d = data
        if (d == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val s = d.cur
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp)) {
            // Récapitulatif
            item {
                Card {
                    Text("Récapitulatif", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    d.recap.forEach { line ->
                        Row(Modifier.padding(top = 6.dp)) {
                            Text("•  ", color = c.primary); Text(line, fontSize = 15.sp)
                        }
                    }
                    if (s.loggedDays == 0 && d.firstDay != null && d.firstDay > to) Text("Ton journal commence le ${dmy.format(d.firstDay)}.", fontSize = 13.sp, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp))
                    if (period == Period.DAY || s.loggedDays > 0) TextButton(onClick = { vm.day = if (period == Period.DAY) from else minOf(to, today); vm.tab = Tab.JOURNAL; vm.back() },
                        modifier = Modifier.padding(top = 4.dp)) { Text(if (period == Period.DAY) "Voir ce jour dans le journal" else "Ouvrir le journal") }
                }
            }
            if (s.loggedDays == 0) return@LazyColumn

            // Calories : moyenne, évolution, graphique
            item {
                Card {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(n0(s.avg.kcal), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(if (period == Period.DAY) " kcal" else " kcal / jour", color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                        Spacer(Modifier.weight(1f))
                        Delta(Stats.change(s.avg.kcal, d.prev.avg.kcal), Stats.previousLabel(period))
                    }
                    Text(when (period) {
                        Period.DAY -> "Par repas"
                        Period.YEAR -> "Moyenne par jour, mois par mois · trait : objectif ${goals.kcal} kcal"
                        else -> "Jour par jour · trait : objectif ${goals.kcal} kcal"
                    }, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                    BarChart(s.bars, if (period == Period.DAY) null else goals.kcal.toDouble(), unit = "kcal",
                        onOpen = { b ->
                            when {
                                b.date == null -> {}
                                period == Period.YEAR -> { period = Period.MONTH; anchor = b.date }
                                else -> { period = Period.DAY; anchor = b.date }
                            }
                        }, openLabel = when (period) { Period.YEAR -> "Voir ce mois"; Period.DAY -> null; else -> "Voir ce jour" })
                }
            }

            // Protéines, glucides, lipides
            item {
                Card {
                    Title("Protéines, glucides, lipides", if (period == Period.DAY) null else "moyenne par jour noté")
                    MacroRow("Protéines", s.avg.proteins, goals.proteins, d.prev.avg.proteins, macroColors[0])
                    MacroRow("Glucides", s.avg.carbs, goals.carbs, d.prev.avg.carbs, macroColors[1])
                    MacroRow("Lipides", s.avg.fat, goals.fat, d.prev.avg.fat, macroColors[2])
                    val p = (s.avg.proteins ?: 0.0) * 4; val g = (s.avg.carbs ?: 0.0) * 4; val l = (s.avg.fat ?: 0.0) * 9
                    val tot = p + g + l
                    if (tot > 0) {
                        Text("Part des calories", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                        SplitBar(listOf(p / tot, g / tot, l / tot), macroColors)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("Protéines", "Glucides", "Lipides").forEachIndexed { i, name ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(macroColors[i])); Spacer(Modifier.width(6.dp))
                                    Text("$name ${(listOf(p, g, l)[i] / tot * 100).roundToInt()} %", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Repères santé
            item {
                Card {
                    Title("Repères", if (period == Period.DAY) null else "moyenne par jour noté")
                    RefRow("Fruits et légumes", s.fruitVegPerDay, "g", References.FRUIT_VEG_MIN, atLeast = true, null)
                    RefRow("Fibres", s.avg.fiber, "g", References.FIBER_MIN, atLeast = true, d.prev.avg.fiber)
                    RefRow("Sucres", s.avg.sugars, "g", References.SUGARS_MAX, atLeast = false, d.prev.avg.sugars)
                    RefRow("Graisses saturées", s.avg.saturated, "g", References.SATURATED_MAX, atLeast = false, d.prev.avg.saturated)
                    RefRow("Sel", s.avg.salt, "g", References.SALT_MAX, atLeast = false, d.prev.avg.salt, decimals = true)
                    Text("Repères pour un adulte (ANSES, OMS). Seuls les aliments notés comptent : fruits et légumes reconnus depuis la table Ciqual.",
                        fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }

            // Régularité
            if (period != Period.DAY) item {
                Card {
                    Title("Régularité", null)
                    Row(Modifier.fillMaxWidth()) {
                        BigStat("${s.loggedDays}/${s.days}", "jours notés", Modifier.weight(1f))
                        BigStat("${s.daysOnTarget}", "dans l'objectif\nde calories", Modifier.weight(1f))
                        BigStat("${s.proteinDays}", "protéines\natteintes", Modifier.weight(1f))
                        BigStat("${d.streak}", "jours d'affilée\njusqu'à aujourd'hui", Modifier.weight(1f))
                    }
                }
            }

            // Repas
            item {
                Card {
                    Title("Répartition par repas", null)
                    val tot = s.kcalByMeal.sum()
                    Meals.names.forEachIndexed { i, name ->
                        ShareRow(name, if (tot > 0) s.kcalByMeal[i] / tot else 0.0, "${n0(s.kcalByMeal[i] / s.loggedDays.coerceAtLeast(1))} kcal" +
                            if (period == Period.DAY) "" else " / jour")
                    }
                }
            }

            // Découvertes
            item {
                Card {
                    Title("Découvertes", null)
                    Row(Modifier.fillMaxWidth()) {
                        BigStat("${s.distinctFoods}", "aliments\ndifférents", Modifier.weight(1f))
                        BigStat("${s.newFoods.size}", "nouveaux", Modifier.weight(1f))
                        BigStat("${s.recipes}", "recettes", Modifier.weight(1f))
                        BigStat("${s.cuisines.size}", "cuisines", Modifier.weight(1f))
                    }
                    if (s.newFoods.isNotEmpty()) {
                        Text("Nouveaux", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                        Text(s.newFoods.take(12).joinToString(" · ") + if (s.newFoods.size > 12) " · …" else "", fontSize = 14.sp)
                    }
                    if (s.cuisines.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.cuisines.forEach { (k, n) -> AssistChip(onClick = {}, label = { Text("${k.replaceFirstChar { it.uppercase() }} · $n") }) }
                    }
                }
            }

            // Les plus fréquents, les plus caloriques
            item {
                Card {
                    Title("Ce que tu manges le plus", null)
                    val max = s.topByCount.maxOfOrNull { it.second }?.toDouble() ?: 1.0
                    s.topByCount.forEach { (name, n) -> ShareRow(name, n / max, "$n fois") }
                    Title("Ce qui apporte le plus de calories", null, top = 14)
                    val tot = s.topByKcal.sumOf { it.second }.coerceAtLeast(1.0)
                    val all = s.bars.sumOf { it.value }.takeIf { period != Period.DAY && it > 0 } ?: tot
                    s.topByKcal.forEach { (name, k) -> ShareRow(name, k / all, "${n0(k)} kcal") }
                }
            }

            // D'où viennent les calories
            if (s.groups.size > 1) item {
                Card {
                    Title("D'où viennent les calories", "familles d'aliments")
                    s.groups.forEach { (g, share) -> ShareRow(g, share, "${(share * 100).roundToInt()} %") }
                }
            }

            // Produits scannés
            if (s.products > 0) item {
                Card {
                    Title("Produits scannés mangés", "${s.products} fois")
                    if (s.nutriScores.isEmpty()) Text("Nutri-Score inconnu pour ces produits.", fontSize = 14.sp, color = c.onSurfaceVariant)
                    else Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("a", "b", "c", "d", "e").forEach { g ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                NutriScoreBadge(g, 30)
                                Text("${s.nutriScores[g] ?: 0}", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                    if (s.ultraProcessed > 0) Text("Dont ${s.ultraProcessed} ultra-transformés (NOVA 4).", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }

            // Poids
            if (period != Period.DAY) item {
                val w = d.weights.filter { it.first in from..to }
                val before = d.weights.lastOrNull { it.first < from }
                val points = listOfNotNull(before) + w
                Card {
                    Title("Poids", if (points.isEmpty()) null else "${points.size} pesée${if (points.size > 1) "s" else ""}")
                    if (points.size >= 2) {
                        val dlt = points.last().second - points.first().second
                        Text("${n1(points.first().second)} → ${n1(points.last().second)} kg  (${if (dlt > 0) "+" else if (dlt < 0) "−" else ""}${n1(abs(dlt))} kg)",
                            fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        LineChart(points, from, to)
                    } else Text(if (points.size == 1) "Une seule pesée (${n1(points[0].second)} kg le ${dm.format(points[0].first)}) : il en faut deux pour voir l'évolution."
                        else "Note ton poids dans Plus › Mon profil (ou importe-le depuis Santé Connect) : chaque changement est gardé ici.",
                        fontSize = 14.sp, color = c.onSurfaceVariant)
                }
            }

            // Comparatif
            item {
                Card {
                    Title("Comparatif", "avec " + Stats.previousLabel(period))
                    val p = d.prev
                    val rows = buildList {
                        if (period != Period.DAY) add(Triple("Jours notés", "${s.loggedDays}", "${p.loggedDays}"))
                        add(Triple("Calories", n0(s.avg.kcal), n0(p.avg.kcal)))
                        add(Triple("Protéines (g)", n0(s.avg.proteins), n0(p.avg.proteins)))
                        add(Triple("Glucides (g)", n0(s.avg.carbs), n0(p.avg.carbs)))
                        add(Triple("Lipides (g)", n0(s.avg.fat), n0(p.avg.fat)))
                        add(Triple("Fibres (g)", n0(s.avg.fiber), n0(p.avg.fiber)))
                        add(Triple("Sucres (g)", n0(s.avg.sugars), n0(p.avg.sugars)))
                        add(Triple("Sel (g)", n1(s.avg.salt), n1(p.avg.salt)))
                        add(Triple("Fruits et légumes (g)", n0(s.fruitVegPerDay), n0(p.fruitVegPerDay)))
                        add(Triple("Aliments différents", "${s.distinctFoods}", "${p.distinctFoods}"))
                        add(Triple("Recettes", "${s.recipes}", "${p.recipes}"))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("", Modifier.weight(1.6f))
                        Text(when (period) { Period.DAY -> "Ce jour"; Period.WEEK -> "Semaine"; Period.MONTH -> "Mois"; Period.YEAR -> "Année" },
                            fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text("Avant", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    rows.forEach { (name, now, before) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(name, fontSize = 14.sp, modifier = Modifier.weight(1.6f))
                            Text(now, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text(before, fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                    if (period != Period.DAY) Text("Valeurs par jour noté.", fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), content = content)
}

@Composable
private fun Title(t: String, sub: String?, top: Int = 0) {
    Row(Modifier.fillMaxWidth().padding(top = top.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(t, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f, fill = false))
        sub?.let { Text("  $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Évolution par rapport à la période d'avant (texte, la couleur ne fait que souligner). */
@Composable
private fun Delta(ch: Double?, vs: String) {
    if (ch == null) return
    val pc = (ch * 100).roundToInt()
    Column(horizontalAlignment = Alignment.End) {
        Text(if (pc > 0) "+$pc %" else if (pc < 0) "−${-pc} %" else "=", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text("vs $vs", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MacroRow(name: String, v: Double?, goal: Int, prev: Double?, color: Color) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(8.dp))
            Text(name, modifier = Modifier.weight(1f))
            Text("${n0(v)} / $goal g", fontWeight = FontWeight.Medium)
            Stats.change(v, prev)?.let { val pc = (it * 100).roundToInt(); Text("  ${if (pc > 0) "+" else if (pc < 0) "−" else "±"}${abs(pc)} %", fontSize = 13.sp, color = c.onSurfaceVariant) }
        }
        LinearProgressIndicator({ ((v ?: 0.0) / goal).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = color, trackColor = color.copy(alpha = 0.18f), drawStopIndicator = {}, gapSize = 0.dp)
    }
}

/** Barre découpée en parts (avec un petit espace entre elles). */
@Composable
private fun SplitBar(parts: List<Double>, colors: List<Color>) {
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        var x = 0f
        parts.forEachIndexed { i, p ->
            val w = (size.width * p).toFloat()
            if (w > 0) drawRoundRect(colors[i], Offset(x, 0f), Size((w - 2.dp.toPx()).coerceAtLeast(1f), size.height), CornerRadius(4.dp.toPx()))
            x += w
        }
    }
}

@Composable
private fun RefRow(name: String, v: Double?, unit: String, ref: Double, atLeast: Boolean, prev: Double?, decimals: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val ok = v != null && if (atLeast) v >= ref else v <= ref
    val near = v != null && if (atLeast) v >= ref * 0.7 else v <= ref * 1.2
    val color = when { v == null -> c.outline; ok -> good; near -> warn; else -> c.error }
    val status = when { v == null -> "pas de données"; ok -> "bien"; near -> "presque"; else -> if (atLeast) "trop peu" else "trop" }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name)
            Text((if (atLeast) "au moins " else "au plus ") + (if (decimals) n1(ref) else n0(ref)) + " $unit · $status", fontSize = 12.sp, color = c.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text((if (decimals) n1(v) else n0(v)) + " $unit", fontWeight = FontWeight.SemiBold)
            Stats.change(v, prev)?.let { val pc = (it * 100).roundToInt(); Text("${if (pc > 0) "+" else if (pc < 0) "−" else "±"}${abs(pc)} %", fontSize = 12.sp, color = c.onSurfaceVariant) }
        }
    }
}

@Composable
private fun BigStat(v: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 14.sp)
    }
}

/** Une ligne avec sa part (barre fine) et sa valeur. */
@Composable
private fun ShareRow(name: String, share: Double, value: String) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.primary.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(share.toFloat().coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.primary))
        }
    }
}

/** Barres (une série), trait de l'objectif ; toucher une barre affiche sa valeur. */
@Composable
private fun BarChart(bars: List<PeriodStats.Bar>, goal: Double?, unit: String, onOpen: (PeriodStats.Bar) -> Unit, openLabel: String?) {
    val c = MaterialTheme.colorScheme
    var selected by remember(bars) { mutableStateOf<Int?>(null) }
    val max = maxOf(bars.maxOfOrNull { it.value } ?: 0.0, (goal ?: 0.0) * 1.1, 1.0)
    val sel = selected?.let { bars.getOrNull(it) }
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sel != null) {
            Text("${sel.date?.let { if (bars.size == 12) my.format(it).replaceFirstChar { ch -> ch.uppercase() } else dayLabel(it) } ?: sel.label} : " +
                if (sel.logged) "${n0(sel.value)} $unit" else "rien de noté", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (openLabel != null && sel.date != null) TextButton(onClick = { onOpen(sel) }) { Text(openLabel) }
        } else Text("Touche une barre pour voir sa valeur", fontSize = 13.sp, color = c.onSurfaceVariant)
    }
    val today = LocalDate.now()
    val barColor = c.primary; val faded = c.primary.copy(alpha = 0.3f); val goalColor = c.onSurfaceVariant; val empty = c.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(140.dp).pointerInput(bars) {
        detectTapGestures { o -> val i = (o.x / (size.width.toFloat() / bars.size)).toInt().coerceIn(0, bars.lastIndex); selected = if (selected == i) null else i }
    }) {
        val slot = size.width / bars.size
        val w = (slot * 0.62f).coerceAtMost(28.dp.toPx())
        bars.forEachIndexed { i, b ->
            val x = slot * i + (slot - w) / 2
            if (b.date != null && b.date > today) return@forEachIndexed // à venir
            if (!b.logged) {
                drawLine(empty, Offset(x, size.height - 1.dp.toPx()), Offset(x + w, size.height - 1.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            } else {
                val h = (size.height * (b.value / max)).toFloat().coerceAtLeast(3.dp.toPx())
                val col = if (selected == null || selected == i) barColor else faded
                drawRoundRect(col, Offset(x, size.height - h), Size(w, h), CornerRadius(minOf(4.dp.toPx(), w / 2)))
            }
        }
        goal?.let { g ->
            val y = (size.height * (1 - g / max)).toFloat()
            drawLine(goalColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
    }
    // Étiquettes centrées sous leur barre : toutes jusqu'à 12 barres, puis le 1er et un jour sur cinq
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = c.onSurfaceVariant)
    Canvas(Modifier.fillMaxWidth().height(18.dp).padding(top = 4.dp)) {
        val slot = size.width / bars.size
        bars.forEachIndexed { i, b ->
            if (bars.size <= 12 || i == 0 || (i + 1) % 5 == 0) {
                val m = measurer.measure(b.label, labelStyle)
                val x = (slot * i + slot / 2 - m.size.width / 2f).coerceIn(0f, size.width - m.size.width)
                drawText(m, topLeft = Offset(x, 0f))
            }
        }
    }
}

/** Courbe du poids sur la période. */
@Composable
private fun LineChart(points: List<Pair<LocalDate, Double>>, from: LocalDate, to: LocalDate) {
    val c = MaterialTheme.colorScheme
    val min = points.minOf { it.second }; val max = points.maxOf { it.second }
    val pad = maxOf((max - min) * 0.15, 0.5)
    val start = minOf(points.first().first, from); val span = java.time.temporal.ChronoUnit.DAYS.between(start, to).coerceAtLeast(1)
    val line = c.primary; val ring = c.surfaceContainerHigh
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 10.dp)) {
        fun pt(p: Pair<LocalDate, Double>) = Offset(
            size.width * java.time.temporal.ChronoUnit.DAYS.between(start, p.first) / span.toFloat(),
            (size.height * (1 - (p.second - (min - pad)) / ((max + pad) - (min - pad)))).toFloat())
        val pts = points.map(::pt)
        for (i in 1 until pts.size) drawLine(line, pts[i - 1], pts[i], 2.dp.toPx(), StrokeCap.Round)
        pts.forEach { drawCircle(ring, 6.dp.toPx(), it); drawCircle(line, 4.dp.toPx(), it) }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(dm.format(start), fontSize = 11.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("${n1(min)} – ${n1(max)} kg", fontSize = 11.sp, color = c.onSurfaceVariant)
        Text(dm.format(to), fontSize = 11.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
