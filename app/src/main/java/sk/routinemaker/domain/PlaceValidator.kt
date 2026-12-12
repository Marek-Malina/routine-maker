package sk.routinemaker.domain

import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity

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
        // Časť pre pravidlo (K2.1 – K2.3, R11) pribudne v kroku 3.
        return errors
    }
}
