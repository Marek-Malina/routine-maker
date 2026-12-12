package sk.routinemaker.domain

import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.LocalDate
import java.time.LocalTime

object ReminderPolicy {
    /**
     * R11. Čas pripomienky v deň [date], alebo null, ak sa v ten deň nepripomína.
     *
     * Počet minút sa číta až pri zapnutej pripomienke (vypnutá pripomienka môže mať uloženú
     * hodnotu mimo rozsahu). Ak by pripomienka vyšla pred polnoc predchádzajúceho dňa, nepripomína sa.
     */
    fun reminderTime(rule: RuleEntity, date: LocalDate, qualifiedDaysThisWeek: Int): LocalTime? {
        if (!rule.reminderEnabled) return null
        val arriveBefore = rule.arriveBefore ?: return null
        val minutes = rule.reminderMinutesBefore
        if (minutes < RoutineConfig.REMINDER_MIN_MINUTES || minutes > RoutineConfig.REMINDER_MAX_MINUTES) return null
        val relevant = when (rule.scheduleType) {
            ScheduleType.DAYS -> date.dayOfWeek in rule.daysOfWeek
            ScheduleType.WEEKLY_COUNT -> rule.timesPerWeek?.let { qualifiedDaysThisWeek < it } ?: false
        }
        if (!relevant) return null
        if (arriveBefore < LocalTime.MIDNIGHT.plusMinutes(minutes.toLong())) return null
        return arriveBefore.minusMinutes(minutes.toLong())
    }

    /** R11. Kontrola tesne pred zobrazením notifikácie. */
    fun shouldNotify(
        rule: RuleEntity,
        date: LocalDate,
        qualifiedDaysThisWeek: Int,
        today: DayEvaluation,
        isInside: Boolean,
    ): Boolean =
        reminderTime(rule, date, qualifiedDaysThisWeek) != null &&
            !isInside &&
            !today.qualified &&
            today.status != DayStatus.MISSED
}
