package com.hohuuthe.giamsat

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object UpdateScheduler {
    fun isAutoDownloadEnabled(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE).getBoolean("autoDownload", false)
    fun setAutoDownloadEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("updates", Context.MODE_PRIVATE).edit().putBoolean("autoDownload", enabled).apply()
        schedule(context)
    }
    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("check-app-update", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork() = withContext(Dispatchers.IO) {
        try {
            val result = UpdateChecker.fetch(applicationContext)
            if (result.apkUrl != null && UpdateScheduler.isAutoDownloadEnabled(applicationContext)) {
                UpdateChecker.autoDownload(applicationContext, result)
            }
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
