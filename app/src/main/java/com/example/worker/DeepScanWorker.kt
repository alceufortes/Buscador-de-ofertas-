package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.scanner.DeepScanOrchestrator
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException

class DeepScanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val query = inputData.getString(KEY_QUERY).orEmpty()
            // Only invoke Firebase AI in background if FirebaseApp is already initialized
            val hasFirebaseApp = FirebaseApp.getApps(applicationContext).isNotEmpty()
            val orchestrator = DeepScanOrchestrator(applicationContext)
            orchestrator.runDeepScan(
                query = query,
                notifyOnNew = true,
                useAiGrounding = hasFirebaseApp
            )
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background deep scan failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "DeepScanWorker"
        const val KEY_QUERY = "key_query"
    }
}
