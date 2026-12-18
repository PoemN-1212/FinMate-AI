package com.example.pjmobile.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.pjmobile.FinMateApplication
import com.example.pjmobile.data.remote.SupabaseException

class FinMateSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FinMateApplication ?: return Result.success()
        val container = app.container
        val user = container.preferencesManager.getCachedUser() ?: return Result.success()
        val outcome = container.syncEngine.syncNow(user.id)
        return outcome.fold(
            onSuccess = { Result.success() },
            onFailure = { err ->
                if (err is SupabaseException && err.isNetworkError) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            },
        )
    }
}
