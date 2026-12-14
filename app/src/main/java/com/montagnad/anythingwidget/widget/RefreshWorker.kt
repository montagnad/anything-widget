package com.montagnad.anythingwidget.widget

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class RefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            refreshAllWidgets(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao atualizar o widget", e)
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "RefreshWorker"
    }
}
