package sk.routinemaker.domain

import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType

enum class ValidationError {
    NAME_BLANK, RADIUS_OUT_OF_RANGE, MIN_DURATION_OUT_OF_RANGE, NO_DAYS_SELECTED,
    TIMES_PER_WEEK_OUT_OF_RANGE, REMINDER_OUT_OF_RANGE,
}

object PlaceValidator {
    /** K1.1-b, K1.2-a, K2.2-a, K2.3-a, R11. Prázdna množina = dá sa uložiť. */
    fun validate(place: PlaceEntity, rule: RuleEntity): Set<ValidationError> {
        val errors = mutableSetOf<ValidationError>()
        if (place.name.isBlank()) errors += ValidationError.NAME_BLANK
        if (place.radiusMeters !in RoutineConfig.RADIUS_MIN..RoutineConfig.RADIUS_MAX) {
            errors += ValidationError.RADIUS_OUT_OF_RANGE
        }
        // K2.2-a: dĺžka je voliteľná (null), ak je nastavená, musí byť v rozsahu.
        rule.minDurationMinutes?.let {
            if (it !in RoutineConfig.MIN_DURATION_MIN..RoutineConfig.MIN_DURATION_MAX) {
                errors += ValidationError.MIN_DURATION_OUT_OF_RANGE
            }
        }
        // K2.3-a
        when (rule.scheduleType) {
            ScheduleType.DAYS -> if (rule.daysOfWeek.isEmpty()) errors += ValidationError.NO_DAYS_SELECTED
            ScheduleType.WEEKLY_COUNT -> {
                val times = rule.timesPerWeek
                if (times == null || times !in RoutineConfig.TIMES_PER_WEEK_MIN..RoutineConfig.TIMES_PER_WEEK_MAX) {
                    errors += ValidationError.TIMES_PER_WEEK_OUT_OF_RANGE
                }
            }
        }
        // R11: minúty sa kontrolujú iba pri zapnutej pripomienke.
        if (rule.reminderEnabled &&
            rule.reminderMinutesBefore !in RoutineConfig.REMINDER_MIN_MINUTES..RoutineConfig.REMINDER_MAX_MINUTES
        ) {
            errors += ValidationError.REMINDER_OUT_OF_RANGE
        }
        return errors
    }
}
