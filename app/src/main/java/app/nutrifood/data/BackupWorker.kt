package app.nutrifood.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nutrifood.NutrifoodApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Sauvegarde automatique : une par jour dans le dossier choisi. Vérifiée toutes les 6 heures et vers
 * 23 h 50 : la sauvegarde du jour est écrite si elle manque, ou réécrite si les données ont changé
 * depuis la dernière (sinon rien n'est écrit : pas de travail inutile pour la batterie).
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Freshness.armEvening(applicationContext, EveningReceiver::class.java)
        val backup = (applicationContext as NutrifoodApp).backup
        if (backup.folder == null) return@withContext Result.success()
        if (backup.doneToday() && !Freshness.changed(applicationContext)) return@withContext Result.success()
        runCatching { backup.saveToFolder() }.fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })
    }

    companion object {
        private const val NAME = "sauvegarde-auto"

        /** Active (ou arrête) la sauvegarde de chaque jour. */
        fun schedule(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!on) { wm.cancelUniqueWork(NAME); return }
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).build())
            now(context)
        }

        /** Vérification tout de suite (démarrage de l'appli, réveil du soir). */
        fun now(context: Context) {
            val req = OneTimeWorkRequestBuilder<BackupWorker>()
            if (Build.VERSION.SDK_INT >= 31) req.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            WorkManager.getInstance(context).enqueueUniqueWork("$NAME-maintenant", ExistingWorkPolicy.REPLACE, req.build())
        }
    }
}

/** Réveil vers 23 h 50 : dernière vérification de la journée. */
class EveningReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = BackupWorker.now(context)
}
