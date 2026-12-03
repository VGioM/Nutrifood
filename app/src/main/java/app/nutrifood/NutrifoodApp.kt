package app.nutrifood

import android.app.Application
import app.nutrifood.ai.MealVision
import app.nutrifood.data.Db
import app.nutrifood.data.Foods
import app.nutrifood.data.Goals
import app.nutrifood.data.RecipeStore

class NutrifoodApp : Application() {
    val updater by lazy { app.nutrifood.update.Updater(this) }
    val recipes by lazy { RecipeStore(this) }
    val foods by lazy { Foods(this) }
    val db by lazy { Db(this) }
    val goals by lazy { Goals(this) }
    val vision by lazy { MealVision(this) }
    val prefs by lazy { getSharedPreferences("reglages", MODE_PRIVATE) }
}
