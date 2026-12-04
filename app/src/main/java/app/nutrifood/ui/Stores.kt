package app.nutrifood.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.nutrifood.data.Chains
import app.nutrifood.data.Shop
import app.nutrifood.data.Shops
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * « Où faire mes courses ? » : pour chaque enseigne proche, combien d'articles de la liste on y trouve
 * d'habitude (d'après les produits signalés sur Open Food Facts), lesquels manquent, et un lien
 * vers la recherche de son site pour vérifier le prix.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoresScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val shops = vm.app.shops
    val scope = rememberCoroutineScope()
    val items = remember(vm.revision) { vm.shopping().filter { !it.checked }.map { it.text } }
    var place by remember { mutableStateOf(shops.place) }
    var nearby by remember { mutableStateOf<List<Shop>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var known by remember { mutableStateOf(shops.known(items)) }
    var askCity by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }

    fun useLocation() {
        val lm = context.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (provider == null) { problem = "La localisation du téléphone est coupée. Active-la, ou tape plutôt ta ville."; return }
        locating = true
        @Suppress("MissingPermission")
        lm.getCurrentLocation(provider, null, Executors.newSingleThreadExecutor()) { loc ->
            scope.launch {
                locating = false
                if (loc == null) problem = "Position introuvable pour l'instant. Réessaie dehors, ou tape ta ville."
                else { shops.place = Triple(loc.latitude, loc.longitude, "ma position"); place = shops.place; nearby = null }
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) useLocation() else problem = "Sans la permission, tape plutôt ta ville ou ton code postal."
    }

    // Magasins proches (une fois par position)
    LaunchedEffect(place, retry) {
        if (place == null) return@LaunchedEffect
        problem = null
        nearby = runCatching { shops.nearby() }.getOrElse { problem = "Les magasins proches n'ont pas pu être chargés : OpenStreetMap est peut-être saturé, ou pas de réseau."; null }
    }
    // Articles encore inconnus : cherchés petit à petit (Open Food Facts limite le nombre de recherches)
    LaunchedEffect(items) {
        runCatching { shops.fetch(items) { d, t -> progress = if (d < t) d to t else null; known = shops.known(items) } }
        progress = null
        known = shops.known(items)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Où faire mes courses ?") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Pour chaque magasin près de chez toi : combien d'articles de ta liste on y trouve d'habitude. " +
                    "D'après les produits signalés sur Open Food Facts : ce n'est pas le stock du jour.", fontSize = 14.sp, color = c.onSurfaceVariant)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (place == null) {
                            Text("Où es-tu ?", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Ta position approximative (à 1 km près) est envoyée à OpenStreetMap pour trouver les magasins, et gardée sur le téléphone.",
                                fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                        } else Text("Autour de : ${place!!.third}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            Button(onClick = {
                                problem = null
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) useLocation()
                                else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }, enabled = !locating) {
                                if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else { Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp)); Text("  Ma position") }
                            }
                            OutlinedButton(onClick = { askCity = true }) { Text("Taper une ville") }
                        }
                        problem?.let {
                            Text(it, color = c.error, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                            if (place != null) TextButton(onClick = { problem = null; nearby = null; retry++ }) { Text("Réessayer") }
                        }
                    }
                }
            }
            if (items.isEmpty()) item { Text("Ta liste de courses est vide.", color = c.onSurfaceVariant) }
            progress?.let { (d, t) ->
                item {
                    Text("Recherche des articles chez les enseignes : $d / $t (environ ${((t - d) * 7 + 59) / 60} min)", fontSize = 13.sp, color = c.onSurfaceVariant)
                    LinearProgressIndicator({ d.toFloat() / t.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            if (place != null && nearby == null && problem == null) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("  Recherche des magasins proches…") } }
            val list = nearby
            if (list != null && items.isNotEmpty()) {
                // Le magasin le plus proche de chaque enseigne, les mieux fournis d'abord
                val withInfo = items.filter { known[it]?.chains?.isNotEmpty() == true }
                val byChain = list.groupBy { it.chain }.map { (chain, s) -> s.minBy { it.km } to withInfo.count { known[it]!!.chains.containsKey(chain) } }
                    .sortedWith(compareByDescending<Pair<Shop, Int>> { it.second }.thenBy { it.first.km })
                if (byChain.isEmpty()) item { Text("Aucun supermarché connu à moins de 6 km.", color = c.onSurfaceVariant) }
                items(byChain, key = { it.first.chain }) { (shop, n) -> ChainCard(shop, n, withInfo, items, known) { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
                val noInfo = items.filter { known[it] != null && known[it]!!.chains.isEmpty() }
                if (noInfo.isNotEmpty()) item {
                    Text("Pas d'information pour : " + noInfo.joinToString(", ") { shops.itemName(it) } + " (produits peu signalés, ou vendus partout en vrac).",
                        fontSize = 13.sp, color = c.onSurfaceVariant)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (askCity) CityDialog(onDismiss = { askCity = false }) { q ->
        askCity = false
        scope.launch {
            val p = runCatching { shops.geocode(q) }.getOrNull()
            if (p == null) problem = "« $q » introuvable. Essaie un code postal."
            else { shops.place = p; place = shops.place; nearby = null }
        }
    }
}

@Composable
private fun ChainCard(shop: Shop, n: Int, withInfo: List<String>, items: List<String>, known: Map<String, Shops.Seen?>, open: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val chain = Chains.byId(shop.chain)
    var expanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(shop.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("%.1f km".format(shop.km).replace('.', ','), fontSize = 14.sp, color = c.onSurfaceVariant)
            }
            if (withInfo.isEmpty()) Text("Recherche en cours…", fontSize = 14.sp, color = c.onSurfaceVariant)
            else {
                Text("D'habitude : $n article${if (n > 1) "s" else ""} sur ${withInfo.size}", fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
                LinearProgressIndicator({ n.toFloat() / withInfo.size }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            val missing = withInfo.filter { known[it]?.chains?.containsKey(shop.chain) != true }
            if (expanded) {
                if (missing.isNotEmpty()) {
                    Text("Pas vus chez ${chain?.label ?: shop.name} (touche pour chercher sur leur site) :", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    missing.forEach { m -> LinkRow(m) { open(Chains.searchUrl(shop.chain, it)) } }
                }
                Text("Vérifier un prix sur leur site :", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                items.filter { it !in missing }.take(30).forEach { m -> LinkRow(m) { open(Chains.searchUrl(shop.chain, it)) } }
            } else if (missing.isNotEmpty()) Text("Pas vus chez eux : ${missing.size} · touche pour le détail", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            else Text("Touche pour vérifier les prix sur leur site", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun LinkRow(line: String, onOpen: (String) -> Unit) {
    val name = remember(line) { app.nutrifood.data.Shops.itemNameOf(line) }
    Row(Modifier.fillMaxWidth().clickable { onOpen(name) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name.replaceFirstChar { it.uppercase() }, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!line.equals(name, ignoreCase = true)) Text(line, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Chercher sur le site", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CityDialog(onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ta ville") },
        text = { OutlinedTextField(text, { text = it }, placeholder = { Text("Ville ou code postal") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onOk(text.trim()) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}
