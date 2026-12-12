package sk.routinemaker

import android.app.Application
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import sk.routinemaker.scheduling.DailyFinalizeWorker
import java.time.Duration

class RoutineMakerApp : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.createChannels()
        enqueueDailyFinalize()
    }

    // WorkManager sa inicializuje na požiadanie (aj v Robolectric testoch, kde startup provider nebeží).
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    /** Kapitola 5.6 a 8: periodická práca raz za 24 h, krátko po polnoci, `KEEP`. */
    private fun enqueueDailyFinalize() {
        val clock = container.clock
        val now = clock.instant().atZone(clock.zone)
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(clock.zone)
        val delay = Duration.between(now, nextMidnight).plus(DELAY_AFTER_MIDNIGHT)
        val request = PeriodicWorkRequestBuilder<DailyFinalizeWorker>(Duration.ofHours(PERIOD_HOURS))
            .setInitialDelay(delay)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            DailyFinalizeWorker.UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private companion object {
        const val PERIOD_HOURS = 24L
        val DELAY_AFTER_MIDNIGHT: Duration = Duration.ofMinutes(5)
    }
}
