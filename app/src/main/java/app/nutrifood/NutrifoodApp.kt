package app.nutrifood

import android.app.Application
import okio.Path.Companion.toPath
import kotlinx.coroutines.launch
import app.nutrifood.ai.MealVision
import app.nutrifood.data.Db
import app.nutrifood.data.Foods
import app.nutrifood.data.Goals
import app.nutrifood.data.RecipeStore

class NutrifoodApp : Application(), coil3.SingletonImageLoader.Factory {
    /**
     * Images (photos des recettes, produits) : Wikimedia refuse les requêtes sans nom d'appli (403),
     * d'où l'en-tête User-Agent. Gardées sur le disque (100 Mo au plus) pour ne pas les retélécharger.
     */
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader {
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", app.nutrifood.net.Http.userAgent).build()) }
            .build()
        return coil3.ImageLoader.Builder(context)
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .diskCache { coil3.disk.DiskCache.Builder().directory(cacheDir.resolve("images").absolutePath.toPath()).maxSizeBytes(100L * 1024 * 1024).build() }
            .build()
    }

    val updater by lazy { app.nutrifood.update.Updater(this) }
    val recipes by lazy { RecipeStore(this) }
    val foods by lazy { Foods(this) }
    val db by lazy { Db(this) }
    val goals by lazy { Goals(this) }
    val vision by lazy { MealVision(this) }
    val profile by lazy { app.nutrifood.data.ProfileStore(this) }
    val shops by lazy { app.nutrifood.data.Shops(this) }
    val facts by lazy { app.nutrifood.data.RecipeFactsStore(this, recipes, foods) }
    val prefs by lazy { getSharedPreferences("reglages", MODE_PRIVATE) }
    val backup by lazy { app.nutrifood.data.Backup(this, db, recipes, profile, goals) }

    override fun onCreate() {
        super.onCreate()
        // Recettes chargées dès le lancement, avant même l'écran
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            recipes.load()
            // Puis, sans gêner l'affichage : valeurs des recettes (fichier gardé) et table des aliments
            facts.ensure()
            foods.all
        }
        // Et en arrière-plan, même si l'appli est fermée (après une installation ou une mise à jour)
        app.nutrifood.data.PrepareWorker.enqueue(this)
        // Sauvegarde du jour (si elle manque) : planifiée toutes les 6 h et vérifiée maintenant
        if (backup.folder != null) app.nutrifood.data.BackupWorker.schedule(this, true)
    }
}
