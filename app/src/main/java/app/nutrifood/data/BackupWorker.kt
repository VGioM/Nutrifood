package app.nutrifood.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nutrifood.NutrifoodApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Sauvegarde automatique : une par jour dans le dossier choisi. Toutes les 6 heures, celle du jour est
 * écrite ou rafraîchie (elle suit l'état de la journée) ; au démarrage, faite si elle manque.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val backup = (applicationContext as NutrifoodApp).backup
        if (backup.folder == null) return@withContext Result.success()
        // Au démarrage : seulement si celle du jour manque ; toutes les 6 h : rafraîchie (état de la journée)
        if (tags.contains(AT_START) && backup.doneToday()) return@withContext Result.success()
        runCatching { backup.saveToFolder() }.fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })
    }

    companion object {
        private const val NAME = "sauvegarde-auto"
        private const val AT_START = "au-demarrage"

        /** Active (ou arrête) la sauvegarde de chaque jour. */
        fun schedule(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!on) { wm.cancelUniqueWork(NAME); return }
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).build())
            // Et tout de suite (au démarrage de l'appli) si la sauvegarde du jour manque
            wm.enqueueUniqueWork("$NAME-maintenant", androidx.work.ExistingWorkPolicy.KEEP, androidx.work.OneTimeWorkRequestBuilder<BackupWorker>().addTag(AT_START).build())
        }
    }
}
