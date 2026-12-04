package app.nutrifood

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.nutrifood.ui.AddFoodScreen
import app.nutrifood.ui.AppViewModel
import app.nutrifood.ui.CookScreen
import app.nutrifood.ui.EditRecipeScreen
import app.nutrifood.ui.ImportLinkDialog
import app.nutrifood.ui.JournalScreen
import app.nutrifood.ui.MoreScreen
import app.nutrifood.ui.MyRecipesScreen
import app.nutrifood.ui.PantryScreen
import app.nutrifood.ui.ProductScreen
import app.nutrifood.ui.RecipeScreen
import app.nutrifood.ui.RecipesScreen
import app.nutrifood.ui.ScanScreen
import app.nutrifood.ui.Screen
import app.nutrifood.ui.SettingsScreen
import app.nutrifood.ui.ShoppingScreen
import app.nutrifood.ui.Tab
import app.nutrifood.ui.WeekScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            val dark = isSystemInDarkTheme()
            val context = LocalContext.current
            val scheme = when {
                Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                dark -> darkColorScheme(primary = Color(0xFF7FD9A0))
                else -> lightColorScheme(primary = Color(0xFF2E9E5B))
            }
            MaterialTheme(colorScheme = scheme) { App(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() { super.onStart(); vm.updater.onAppVisible() }
    override fun onStop() { super.onStop(); vm.updater.onAppHidden() }

    /** « Partager » un lien de recette vers Nutrifood, ou ouvrir un fichier de recettes. */
    private fun handle(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { t ->
                Regex("""https?://\S+""").find(t)?.value?.let { vm.sharedLink = it; vm.tab = Tab.RECIPES }
            }
            Intent.ACTION_VIEW -> i.data?.let { uri -> lifecycleScope.launch { vm.importFile(uri) } }
        }
    }
}

@androidx.compose.runtime.Composable
private fun App(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
    BackHandler(enabled = vm.stack.isNotEmpty()) { vm.back() }
    val current = vm.current
    // Marges des barres du système appliquées une seule fois : par les barres du haut des écrans, la barre d'onglets, ou ici
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (current == null) NavigationBar {
                val icons = mapOf(Tab.RECIPES to Icons.AutoMirrored.Rounded.MenuBook, Tab.SCAN to Icons.Rounded.QrCodeScanner, Tab.JOURNAL to Icons.Rounded.Today,
                    Tab.SHOPPING to Icons.Rounded.ShoppingCart, Tab.MORE to Icons.Rounded.MoreHoriz)
                Tab.entries.forEach { t ->
                    NavigationBarItem(vm.tab == t, { vm.tab = t }, icon = { Icon(icons.getValue(t), null) }, label = { Text(t.label) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).then(
            if (current == null) Modifier.statusBarsPadding()
            else if (current is Screen.RecipeView || current is Screen.Cook) Modifier
            else Modifier.navigationBarsPadding())) {
            when (current) {
                null -> when (vm.tab) {
                    Tab.RECIPES -> RecipesScreen(vm)
                    Tab.SCAN -> ScanScreen(vm)
                    Tab.JOURNAL -> JournalScreen(vm, snack)
                    Tab.SHOPPING -> ShoppingScreen(vm)
                    Tab.MORE -> MoreScreen(vm)
                }
                is Screen.RecipeView -> RecipeScreen(vm, current.id)
                is Screen.Cook -> CookScreen(vm, current.id, current.servings)
                is Screen.ProductView -> ProductScreen(vm, current.barcode)
                is Screen.AddFood -> AddFoodScreen(vm, current.day, current.meal)
                is Screen.EditRecipe -> EditRecipeScreen(vm, current.id)
                Screen.Pantry -> PantryScreen(vm)
                Screen.Week -> WeekScreen(vm)
                Screen.MyRecipes -> MyRecipesScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Profile -> app.nutrifood.ui.ProfileScreen(vm)
                Screen.Advice -> app.nutrifood.ui.AdviceScreen(vm)
                Screen.Stores -> app.nutrifood.ui.StoresScreen(vm)
                Screen.Stats -> app.nutrifood.ui.StatsScreen(vm)
                Screen.Backup -> app.nutrifood.ui.BackupScreen(vm)
            }
        }
    }
    vm.sharedLink?.let { link -> ImportLinkDialog(vm, link) { vm.sharedLink = null } }
}
