package com.ksk.quicksearch.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * 백그라운드 동기화. 6시간마다 노션·드라이브·기기 색인을 갱신합니다.
 * (파일 전체 스캔은 무거워서 수동 동기화로만 돌립니다.)
 */
class AllSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        SyncEngine.runNotion(applicationContext)
        SyncEngine.runDrive(applicationContext)
        SyncEngine.runDevice(applicationContext)
        return Result.success()
    }
}

class NotionSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        SyncEngine.runNotion(applicationContext)
        return Result.success()
    }
}

class DriveSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        SyncEngine.runDrive(applicationContext)
        return Result.success()
    }
}

class FileSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        SyncEngine.runFiles(applicationContext)
        return Result.success()
    }
}

object SyncScheduler {

    private const val PERIODIC_SYNC = "ksk-periodic-sync"

    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AllSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
