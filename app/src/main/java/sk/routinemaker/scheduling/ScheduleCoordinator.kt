package sk.routinemaker.scheduling

import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.data.repository.PlaceRepository
import sk.routinemaker.data.repository.SummaryRepository
import java.time.Clock

/**
 * Krok 6: iba `catchUp()` bez alarmov. `alarmScheduler`, `rescheduleToday()` a alarmy v `catchUp()` pribudnú v kroku 7.
 */
@Suppress("unused")
class ScheduleCoordinator(
    private val placeRepository: PlaceRepository,
    private val summaryRepository: SummaryRepository,
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    /** finalizeUpTo(včera). Pri štarte, po reštarte, z workera. */
    suspend fun catchUp() {
        val yesterday = clock.instant().atZone(clock.zone).toLocalDate().minusDays(1)
        summaryRepository.finalizeUpTo(yesterday)
    }
}
