package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppUpdateChecker
import com.example.data.NotificationHelper
import com.example.data.UpdateCheckResult
import java.util.concurrent.TimeUnit

/**
 * عامل دوري خفيف يتحقق تلقائيًا عبر الإنترنت كل 6 ساعات من توفر إصدار جديد
 * على مستودع التطبيق، ويُظهر إشعار التحديث مع رابط التحميل المباشر.
 */
class AppUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val checker = AppUpdateChecker(applicationContext)
        return when (val result = checker.check(force = true)) {
            is UpdateCheckResult.Available -> {
                if (!checker.wasSystemNotifiedFor(result.update.version)) {
                    NotificationHelper.showAppUpdateNotification(applicationContext, result.update)
                    checker.markSystemNotified(result.update.version)
                }
                Result.success()
            }
            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "zad_periodic_app_update_check"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }
    }
}
