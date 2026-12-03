package app.nutrifood.ui

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Activity
import app.nutrifood.data.Allergen
import app.nutrifood.data.Diet
import app.nutrifood.data.Goal
import app.nutrifood.data.Goals
import app.nutrifood.data.Profile
import app.nutrifood.data.Sex
import app.nutrifood.data.Targets
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(vm: AppViewModel) {
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    fun update(p: Profile) = vm.setProfile(p)
    val health = rememberLauncherForActivityResult(vm.healthPermissionContract()) { granted -> scope.launch { vm.importFromHealth(granted) } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Mon profil et objectifs") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Ces informations restent sur le téléphone. Elles servent à calculer tes objectifs et à adapter les conseils.", fontSize = 14.sp, color = c.onSurfaceVariant)

            Title("Objectif")
            Goal.entries.forEach { g ->
                Row(Modifier.fillMaxWidth().clickable { update(profile.copy(goal = g)) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(profile.goal == g, { update(profile.copy(goal = g)) }); Text(g.label)
                }
            }

            Title("Moi")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sex.entries.forEach { s -> FilterChip(profile.sex == s, { update(profile.copy(sex = s)) }, label = { Text(s.label) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumberField("Âge", profile.age?.toString(), Modifier.weight(1f)) { update(profile.copy(age = it?.toInt()?.takeIf { a -> a in 10..110 })) }
                NumberField("Taille (cm)", profile.heightCm?.toString(), Modifier.weight(1f)) { update(profile.copy(heightCm = it?.toInt()?.takeIf { h -> h in 100..250 })) }
                NumberField("Poids (kg)", profile.weightKg?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }, Modifier.weight(1f), decimal = true) {
                    update(profile.copy(weightKg = it?.takeIf { w -> w in 25.0..400.0 }))
                }
            }
            OutlinedButton(onClick = { if (vm.healthAvailable()) health.launch(vm.healthPermissions) else vm.say("Santé Connect n'est pas disponible sur ce téléphone.") },
                modifier = Modifier.padding(top = 8.dp)) { Text("Importer poids et taille de Santé Connect") }
            Text("MyFitnessPal et les applis de santé peuvent y enregistrer ton poids (Réglages Android › Santé Connect). Leurs objectifs, eux, ne sont pas partagés : Nutrifood calcule les siens.",
                fontSize = 12.sp, color = c.onSurfaceVariant)
            Targets.bmi(profile)?.let { b ->
                Text("IMC : ${"%.1f".format(java.util.Locale.FRENCH, b)} (" + when { b < 18.5 -> "maigreur"; b < 25 -> "corpulence normale"; b < 30 -> "surpoids"; else -> "obésité" } + ")",
                    fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            }

            Title("Activité")
            Activity.entries.forEach { a ->
                Row(Modifier.fillMaxWidth().clickable { update(profile.copy(activity = a)) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(profile.activity == a, { update(profile.copy(activity = a)) })
                    Column { Text(a.label); Text(a.detail, fontSize = 12.sp, color = c.onSurfaceVariant) }
                }
            }

            Title("Objectifs du jour")
            val suggested = Targets.compute(profile)
            Row(Modifier.fillMaxWidth().clickable { update(profile.copy(autoGoals = !profile.autoGoals)) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Calcul automatique")
                    Text(if (profile.complete) "D'après ton profil (formule de Mifflin-St Jeor)" else "Renseigne sexe, âge, taille et poids", fontSize = 12.sp, color = c.onSurfaceVariant)
                }
                Switch(profile.autoGoals, { update(profile.copy(autoGoals = it)) })
            }
            if (suggested != null) Card(colors = CardDefaults.cardColors(containerColor = c.surfaceContainerHigh), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Dépense estimée : ${Targets.tdee(profile)!!.roundToInt()} kcal/jour", fontSize = 14.sp)
                    Text(when (profile.goal) {
                        Goal.LOSE -> "Pour perdre environ 0,5 kg par semaine : 500 kcal de moins, et beaucoup de protéines pour garder le muscle."
                        Goal.MAINTAIN -> "Pour garder ton poids : autant que ta dépense."
                        Goal.MUSCLE -> "Pour prendre du muscle : 300 kcal de plus et 2 g de protéines par kg, avec de la musculation."
                    }, fontSize = 13.sp, color = c.onSurfaceVariant)
                    Text("${suggested.kcal} kcal · ${suggested.proteins} g de protéines · ${suggested.carbs} g de glucides · ${suggested.fat} g de lipides",
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    if (!profile.autoGoals && suggested != goals) Button(onClick = { vm.app.goals.set(suggested); update(profile.copy(autoGoals = true)) },
                        modifier = Modifier.padding(top = 6.dp)) { Text("Utiliser ces objectifs") }
                }
            }
            Text("À la main (désactive le calcul automatique) :", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun manual(v: Goals.Values) { vm.app.goals.set(v); if (profile.autoGoals) update(profile.copy(autoGoals = false)) }
                NumberField("kcal", goals.kcal.toString(), Modifier.weight(1.2f)) { it?.toInt()?.takeIf { v -> v in 800..6000 }?.let { v -> manual(goals.copy(kcal = v)) } }
                NumberField("Prot. g", goals.proteins.toString(), Modifier.weight(1f)) { it?.toInt()?.takeIf { v -> v in 10..400 }?.let { v -> manual(goals.copy(proteins = v)) } }
                NumberField("Gluc. g", goals.carbs.toString(), Modifier.weight(1f)) { it?.toInt()?.takeIf { v -> v in 10..900 }?.let { v -> manual(goals.copy(carbs = v)) } }
                NumberField("Lip. g", goals.fat.toString(), Modifier.weight(1f)) { it?.toInt()?.takeIf { v -> v in 10..300 }?.let { v -> manual(goals.copy(fat = v)) } }
            }
            Text("Sur la semaine : ${goals.kcal * 7} kcal et ${goals.proteins * 7} g de protéines. Le Journal te dit chaque jour ce qui manque.",
                fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            Title("Régime")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Diet.entries.forEach { d -> FilterChip(profile.diet == d, { update(profile.copy(diet = d)) }, label = { Text(d.label) }) }
            }

            Title("Allergies et intolérances")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Allergen.entries.forEach { a ->
                    FilterChip(a in profile.allergies, { update(profile.copy(allergies = if (a in profile.allergies) profile.allergies - a else profile.allergies + a)) },
                        label = { Text(a.label) })
                }
            }
            Row(Modifier.fillMaxWidth().clickable { update(profile.copy(hideAllergenRecipes = !profile.hideAllergenRecipes)) }.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cacher les recettes qui en contiennent")
                    Text("Sinon, elles restent visibles avec un avertissement. Les produits scannés sont toujours signalés.", fontSize = 12.sp, color = c.onSurfaceVariant)
                }
                Switch(profile.hideAllergenRecipes, { update(profile.copy(hideAllergenRecipes = it)) })
            }
            Text("Les recettes sont analysées d'après leurs ingrédients : vérifie toujours l'étiquette des produits que tu utilises.",
                fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            Text("Ces calculs sont des repères, pas un avis médical.", fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

@Composable
private fun Title(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))

/** Champ numérique : enregistré à chaque modification valable. */
@Composable
private fun NumberField(label: String, value: String?, modifier: Modifier, decimal: Boolean = false, onChange: (Double?) -> Unit) {
    // Texte tapé gardé tel quel (« 72, » en cours de saisie) ; remplacé seulement si la valeur change ailleurs (import)
    var t by remember { mutableStateOf(value.orEmpty()) }
    androidx.compose.runtime.LaunchedEffect(value) { if (t.replace(',', '.').toDoubleOrNull() != value?.toDoubleOrNull()) t = value.orEmpty() }
    OutlinedTextField(t, { v ->
        t = v.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) }.take(6)
        onChange(t.replace(',', '.').toDoubleOrNull())
    }, modifier = modifier, label = { Text(label, maxLines = 1) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number))
}
