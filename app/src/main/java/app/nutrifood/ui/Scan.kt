package app.nutrifood.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import app.nutrifood.data.Levels
import app.nutrifood.data.Meals
import app.nutrifood.data.Product
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Analyse des images de la caméra : un code lu deux fois de suite à l'identique est validé. */
private class BarcodeAnalyzer(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val decoder = app.nutrifood.data.BarcodeDecoder()
    private var last: String? = null
    private var count = 0

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val data = ByteArray(buf.remaining()).also { buf.get(it) }
            val text = decoder.decode(data, image.width, image.height, plane.rowStride, image.imageInfo.rotationDegrees)
            if (text != null) {
                if (text == last) { if (++count == 2) onCode(text) } else { last = text; count = 1 }
            }
        } catch (_: Exception) {
            // image illisible : on passe à la suivante
        } finally {
            image.close()
        }
    }
}

@Composable
fun ScanScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var manual by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    // Rien de lu après un moment : conseils
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(allowed, vm.current) { slow = false; if (allowed && vm.current == null) { kotlinx.coroutines.delay(10_000); slow = true } }
    val history = remember(vm.revision) { vm.db.products(favFirst = true) }
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Scanner", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (allowed) IconButton(onClick = { torch = !torch }) {
                Icon(if (torch) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn, if (torch) "Éteindre la lampe" else "Allumer la lampe")
            }
            TextButton(onClick = { manual = true }) { Text("Taper le code") }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).padding(16.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (allowed && vm.current == null) CameraPreview(torch) {
                runCatching { context.getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createOneShot(60, 120)) }
                vm.onBarcode(it)
            }
            else if (!allowed) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text("Nutrifood a besoin de la caméra pour lire les codes-barres. Les images restent sur le téléphone.", color = Color.White)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Autoriser la caméra") }
            }
            // Cadre de visée
            Box(Modifier.fillMaxWidth(0.75f).height(110.dp).border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(12.dp)))
        }
        Text(if (slow) "Rien de lu pour l'instant : approche le code (10 à 20 cm), tiens-le bien droit dans le cadre, et allume la lampe s'il fait sombre. Tu peux aussi taper les chiffres."
            else "Vise le code-barres d'un produit : sa fiche s'ouvre toute seule.", fontSize = 13.sp,
            color = if (slow) c.primary else c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
        if (history.isNotEmpty()) {
            Section("Déjà scannés")
            LazyColumn {
                items(history, key = { it.first.barcode }) { (p, fav) ->
                    ProductRow(p, fav) { vm.push(Screen.ProductView(p.barcode)) }
                }
            }
        }
    }
    if (manual) {
        var code by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { manual = false }, title = { Text("Code-barres") },
            text = {
                OutlinedTextField(code, { v -> code = v.filter { it.isDigit() }.take(13) }, label = { Text("8 ou 13 chiffres sous le code") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = code.length >= 8 && !Levels.validBarcode(code),
                    supportingText = { if (code.length >= 8 && !Levels.validBarcode(code)) Text("Ce code n'est pas valable : vérifie les chiffres") })
            },
            confirmButton = { TextButton(enabled = Levels.validBarcode(code), onClick = { manual = false; vm.onBarcode(code) }) { Text("Voir le produit") } },
            dismissButton = { TextButton(onClick = { manual = false }) { Text("Annuler") } })
    }
}

@Composable
private fun CameraPreview(torch: Boolean, onCode: (String) -> Unit) {
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    // Mode « compatible » (TextureView) : avec un SurfaceView, l'aperçu reste noir dans un cadre arrondi de Compose
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(androidx.camera.core.resolutionselector.ResolutionStrategy(android.util.Size(1280, 720),
                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .build()
                .also { it.setAnalyzer(executor, BarcodeAnalyzer { code -> view.post { onCode(code) } }) }
            runCatching {
                provider?.unbindAll()
                camera = provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { provider?.unbindAll() }; executor.shutdown() }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

@Composable
fun NutriScoreBadge(grade: String?, size: Int = 34) {
    val colors = mapOf("a" to Color(0xFF038141), "b" to Color(0xFF85BB2F), "c" to Color(0xFFFECB02), "d" to Color(0xFFEE8100), "e" to Color(0xFFE63E11))
    val g = grade ?: return
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(colors[g] ?: Color.Gray), contentAlignment = Alignment.Center) {
        Text(g.uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2).sp)
    }
}

@Composable
private fun ProductRow(p: Product, fav: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            p.image?.let { AsyncImage(it, null, Modifier.size(52.dp), contentScale = ContentScale.Crop) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(p.brand, p.quantity, p.per100.kcal?.let { "${it.roundToInt()} kcal/100 g" }).joinToString(" · "),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (fav) Icon(Icons.Rounded.Favorite, "Favori", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        NutriScoreBadge(p.nutriScore, 30)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductScreen(vm: AppViewModel, barcode: String) {
    var refresh by remember { mutableIntStateOf(0) }
    val result by produceState<Result<Product?>?>(null, barcode, refresh) { value = null; value = vm.product(barcode, refresh > 0 || vm.db.product(barcode) == null) }
    val c = MaterialTheme.colorScheme
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val favs = remember(vm.revision) { vm.db.products().filter { it.second }.map { it.first.barcode }.toSet() }
    val p = result?.getOrNull()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Produit") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = {
                if (p != null) {
                    IconButton(onClick = { vm.db.setProductFavorite(barcode, barcode !in favs); vm.changed() }) {
                        if (barcode in favs) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.primary) else Icon(Icons.Rounded.FavoriteBorder, "Favori")
                    }
                    IconButton(onClick = { refresh++ }) { Icon(Icons.Rounded.Refresh, "Mettre à jour la fiche") }
                    IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Retirer de l'historique") }
                }
            })
        when {
            result == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            result!!.isFailure -> Column(Modifier.padding(24.dp)) {
                Text("Impossible de lire la fiche : ${app.nutrifood.update.friendly(result!!.exceptionOrNull()!!)}")
                Button(onClick = { refresh++ }, modifier = Modifier.padding(top = 12.dp)) { Text("Réessayer") }
            }
            p == null -> Column(Modifier.padding(24.dp)) {
                Text("Produit inconnu (code $barcode)", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("Open Food Facts ne connaît pas encore ce produit. Tu peux l'ajouter sur leur site (ou leur appli) : il sera ensuite disponible pour tout le monde.",
                    modifier = Modifier.padding(top = 8.dp))
                val context = LocalContext.current
                OutlinedButton(onClick = { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://world.openfoodfacts.org/cgi/product.pl?type=add&code=$barcode"))) }, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Ajouter sur Open Food Facts")
                }
            }
            else -> ProductDetails(vm, p) { adding = true }
        }
    }
    if (adding && p != null) AddProductDialog(p, onDismiss = { adding = false }) { meal, grams ->
        vm.addFood(LocalDate.now(), meal, p.name + (p.brand?.let { " ($it)" } ?: ""), grams, p.per100, "produit:${p.barcode}"); adding = false
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Retirer de l'historique ?") },
        confirmButton = { TextButton(onClick = { vm.db.deleteProduct(barcode); vm.changed(); deleting = false; vm.back() }) { Text("Retirer") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } })
}

@Composable
private fun ProductDetails(vm: AppViewModel, p: Product, onAdd: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerHigh)) {
                p.image?.let { AsyncImage(it, null, Modifier.size(96.dp), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(listOfNotNull(p.brand, p.quantity).joinToString(" · "), color = c.onSurfaceVariant)
                Text(p.barcode, fontSize = 12.sp, color = c.onSurfaceVariant)
            }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.nutriScore != null) {
                NutriScoreBadge(p.nutriScore, 44); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nutri-Score ${p.nutriScore.uppercase()}", fontWeight = FontWeight.SemiBold)
                    Text(when (p.nutriScore) { "a" -> "Très bonne qualité nutritionnelle"; "b" -> "Bonne qualité nutritionnelle"; "c" -> "Qualité moyenne"
                        "d" -> "Qualité médiocre : à limiter"; else -> "Mauvaise qualité nutritionnelle : à limiter" }, fontSize = 13.sp, color = c.onSurfaceVariant)
                }
            } else Text("Nutri-Score non calculé pour ce produit", color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
        p.nova?.let { n ->
            Text("NOVA $n · " + when (n) { 1 -> "aliment brut ou peu transformé"; 2 -> "ingrédient culinaire"; 3 -> "aliment transformé"; else -> "ultra-transformé" },
                fontSize = 14.sp, color = if (n == 4) c.error else c.onSurface, modifier = Modifier.padding(top = 8.dp))
        }
        // Autres indicateurs d'Open Food Facts
        val extra = listOfNotNull(
            p.ecoScore?.let { "Green-Score ${it.replace("-plus", "+").uppercase()} (impact environnemental)" },
            p.palmOil?.let { if (it) "Contient de l'huile de palme" else "Sans huile de palme" },
            when { p.vegan == true -> "Végétalien"; p.vegetarian == true -> "Végétarien"; p.vegetarian == false -> "Non végétarien"; else -> null },
        )
        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        // Conseils selon mon profil (allergies, régime, objectif)
        val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
        val tips = remember(p, profile) { app.nutrifood.data.Advice.product(p, profile) }
        if (tips.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh).padding(12.dp)) {
            Text("Pour toi (${profile.goal.label.lowercase()})", fontSize = 13.sp, color = c.onSurfaceVariant)
            tips.forEach { TipRow(it) }
        }
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Ajouter au journal") }

        Section0("Pour 100 g")
        NutriLine("Énergie", p.per100.kcal, "kcal", null)
        NutriLine("Matières grasses", p.per100.fat, "g", p.per100.fat?.let { Levels.fat(it) })
        NutriLine("  dont saturées", p.per100.saturated, "g", p.per100.saturated?.let { Levels.saturated(it) })
        NutriLine("Glucides", p.per100.carbs, "g", null)
        NutriLine("  dont sucres", p.per100.sugars, "g", p.per100.sugars?.let { Levels.sugars(it) })
        NutriLine("Fibres", p.per100.fiber, "g", null)
        NutriLine("Protéines", p.per100.proteins, "g", null)
        NutriLine("Sel", p.per100.salt, "g", p.per100.salt?.let { Levels.salt(it) })
        if (p.allergens.isNotEmpty()) { Section0("Allergènes"); Text(p.allergens.joinToString(", ").replaceFirstChar { it.uppercase() }, color = c.error) }
        if (p.additives.isNotEmpty()) { Section0("Additifs (${p.additives.size})"); Text(p.additives.joinToString(", ")) }
        p.ingredients?.let { Section0("Ingrédients"); Text(it, fontSize = 14.sp) }
        Better(vm, p)
        Text("Données : Open Food Facts (licence ODbL), complétées par ses contributeurs.", fontSize = 12.sp, color = c.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp))
    }
}

/** Produits mieux notés de la même catégorie. */
@Composable
private fun Better(vm: AppViewModel, p: Product) {
    if (p.nutriScore == null || p.nutriScore == "a" || p.categories.isEmpty()) return
    var asked by remember(p.barcode) { mutableStateOf(false) }
    if (!asked) { OutlinedButton(onClick = { asked = true }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Voir des produits similaires mieux notés") }; return }
    val result by produceState<Result<List<Product>>?>(null, p.barcode) { value = vm.better(p) }
    Section0("Mieux notés dans la même catégorie")
    val list = result?.getOrNull()
    when {
        result == null -> CircularProgressIndicator(Modifier.padding(8.dp))
        list == null -> Text("Recherche indisponible pour l'instant : ${app.nutrifood.update.friendly(result!!.exceptionOrNull()!!)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.isEmpty() -> Text("Aucun produit mieux noté dans cette catégorie.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> list.take(10).forEach { b ->
            Row(Modifier.fillMaxWidth().clickable { vm.push(Screen.ProductView(b.barcode)) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                NutriScoreBadge(b.nutriScore, 28); Spacer(Modifier.width(10.dp))
                Text(b.name + (b.brand?.let { " · $it" } ?: ""), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Section0(t: String) = Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))

@Composable
private fun NutriLine(label: String, v: Double?, unit: String, level: Levels.Level?) {
    val color = when (level) { Levels.Level.LOW -> Color(0xFF2E9E5B); Levels.Level.MEDIUM -> Color(0xFFE0A100); Levels.Level.HIGH -> Color(0xFFD9442B); null -> Color.Transparent }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, modifier = Modifier.weight(1f))
        Text(v?.let { (if (it < 10) "%.1f".format(java.util.Locale.FRENCH, it) else it.roundToInt().toString()) + " $unit" } ?: "—", fontWeight = FontWeight.Medium)
        if (level != null) Text(when (level) { Levels.Level.LOW -> "  faible"; Levels.Level.MEDIUM -> "  modéré"; Levels.Level.HIGH -> "  élevé" },
            fontSize = 12.sp, color = color, modifier = Modifier.width(56.dp))
        else Spacer(Modifier.width(56.dp))
    }
    HorizontalDivider()
}

/** Quantité mangée d'un produit (portion indiquée sur l'emballage proposée). */
@Composable
private fun AddProductDialog(p: Product, onDismiss: () -> Unit, onDone: (Int, Double) -> Unit) {
    var meal by remember { mutableIntStateOf(mealNow()) }
    var grams by remember { mutableStateOf(((p.servingGrams ?: 100.0).roundToInt()).toString()) }
    val g = grams.replace(',', '.').toDoubleOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ajouter au journal") },
        text = {
            Column {
                OutlinedTextField(grams, { grams = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) }, label = { Text("Quantité (g ou ml)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text(listOfNotNull(p.servingGrams?.let { "Portion : ${it.roundToInt()} g" },
                        g?.let { x -> p.per100.kcal?.let { "≈ ${(it * x / 100).roundToInt()} kcal" } }).joinToString(" · ")) })
                Meals.names.forEachIndexed { i, n ->
                    Row(Modifier.fillMaxWidth().clickable { meal = i }, verticalAlignment = Alignment.CenterVertically) { RadioButton(meal == i, { meal = i }); Text(n) }
                }
            }
        },
        confirmButton = { TextButton(enabled = g != null && g > 0, onClick = { onDone(meal, g!!) }) { Text("Ajouter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}
