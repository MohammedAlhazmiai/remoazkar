package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.ota.OtaContentManager
import java.util.concurrent.TimeUnit

/**
 * عامل دوري خفيف يزامن ملف المحتوى والإعدادات الهوائية (JSON عبر HTTPS)
 * كل 6 ساعات عند توفر الإنترنت، دون الحاجة لإعادة بناء ملف الـ APK.
 */
class OtaContentWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        OtaContentManager.sync(applicationContext, force = true)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "zad_periodic_ota_content_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<OtaContentWorker>(6, TimeUnit.HOURS)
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
