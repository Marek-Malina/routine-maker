package sk.routinemaker.scheduling

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import sk.routinemaker.RoutineMakerApp

/** Denné uzavretie (kapitola 6.4, 8): zavolá `ScheduleCoordinator.catchUp()`. */
class DailyFinalizeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // SettingsStore je v aplikácii iba jeden, preto sa berie z kontajnera.
        val container = (applicationContext as RoutineMakerApp).container
        return try {
            container.scheduleCoordinator.catchUp()
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "catchUp failed", e)
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_NAME = "daily-finalize"
        private const val TAG = "DailyFinalizeWorker"
    }
}
