package sk.routinemaker.scheduling

import kotlinx.coroutines.flow.first
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.data.repository.PlaceRepository
import sk.routinemaker.data.repository.SummaryRepository
import sk.routinemaker.domain.ReminderPolicy
import java.time.Clock

@Suppress("unused") // `settings` je súčasťou záväznej signatúry (DESIGN.md 5.5)
class ScheduleCoordinator(
    private val placeRepository: PlaceRepository,
    private val summaryRepository: SummaryRepository,
    private val alarmScheduler: AlarmScheduler,
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    /** Pre každé miesto zruší a podľa ReminderPolicy.reminderTime znova nastaví dnešnú pripomienku. */
    suspend fun rescheduleToday() {
        val now = clock.instant().atZone(clock.zone)
        val today = now.toLocalDate()
        for (item in placeRepository.observePlaces().first()) {
            val placeId = item.place.id
            alarmScheduler.cancelReminder(placeId)
            val qualified = summaryRepository.qualifiedDaysThisWeek(placeId, today)
            val time = ReminderPolicy.reminderTime(item.rule, today, qualified) ?: continue
            val at = today.atTime(time).atZone(clock.zone)
            if (at.isAfter(now)) alarmScheduler.scheduleReminder(placeId, at)
        }
    }

    /** finalizeUpTo(včera) + rescheduleToday() + scheduleDailySummary(). Pri štarte, po reštarte, z workera. */
    suspend fun catchUp() {
        val yesterday = clock.instant().atZone(clock.zone).toLocalDate().minusDays(1)
        summaryRepository.finalizeUpTo(yesterday)
        rescheduleToday()
        alarmScheduler.scheduleDailySummary()
    }
}
