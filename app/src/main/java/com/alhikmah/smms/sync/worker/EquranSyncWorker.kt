package com.alhikmah.smms.sync.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alhikmah.smms.SmmsApp
import com.alhikmah.smms.domain.Outcome

class EquranSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? SmmsApp)?.container ?: return Result.failure()
        val config = container.syncService.config()
        if (!config.isEquran || !config.autoSync) return Result.success()

        return when (
            val result = container.syncService.fetchAndStage(
                forceRefresh = false,
                monthsAhead = 1,
                autoApproveNew = config.autoApproveNew,
                adminId = null,
                ip = null,
            )
        ) {
            is Outcome.Success -> Result.success()
            is Outcome.Failure -> if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
