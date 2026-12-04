package app.nutrifood.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nutrifood.NutrifoodApp

/**
 * Prépare en arrière-plan ce qui est long à calculer (valeurs, allergènes et régime des ~4 700
 * recettes, table des aliments), pour que l'appli soit prête dès qu'on l'ouvre. Le résultat est
 * gardé dans un fichier : ensuite, rien n'est recalculé tant que les recettes ne changent pas.
 */
class PrepareWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NutrifoodApp
        runCatching { app.facts.ensure(wait = false) }
        return Result.success()
    }

    companion object {
        private const val NAME = "preparation"

        /** Demande la préparation (rien n'est fait si elle est déjà prévue ou en cours). */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<PrepareWorker>().setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build())
        }
    }
}

/** Juste après une mise à jour de l'appli : préparation sans attendre qu'on l'ouvre. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) PrepareWorker.enqueue(context)
    }
}

/**
 * Disponibilité habituelle des articles de la liste de courses, cherchée en arrière-plan dès qu'on
 * en ajoute (seulement si « Où faire mes courses ? » a déjà servi : une position est enregistrée).
 */
class ShopsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as NutrifoodApp
        if (app.shops.place == null) return Result.success()
        val items = app.db.shopping().filter { !it.checked }.map { it.text }
        return if (runCatching { app.shops.fetch(items) }.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("disponibilite", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ShopsWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()).build())
        }
    }
}
