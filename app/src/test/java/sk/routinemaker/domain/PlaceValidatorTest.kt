package sk.routinemaker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.Instant

class PlaceValidatorTest {
    private fun place(name: String = "Gym", radius: Int = RoutineConfig.RADIUS_DEFAULT) = PlaceEntity(
        name = name,
        latitude = 48.1486,
        longitude = 17.1077,
        radiusMeters = radius,
        createdAt = Instant.parse("2026-10-20T08:00:00Z"),
    )

    private val rule = RuleEntity(
        placeId = 0,
        arriveBefore = null,
        minDurationMinutes = null,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        ),
        timesPerWeek = null,
    )

    @Test
    fun `K1_1_b empty name is rejected`() {
        assertEquals(setOf(ValidationError.NAME_BLANK), PlaceValidator.validate(place(name = ""), rule))
    }

    @Test
    fun `K1_1_b blank name is rejected`() {
        assertEquals(setOf(ValidationError.NAME_BLANK), PlaceValidator.validate(place(name = "   "), rule))
    }

    @Test
    fun `K1_1_b valid name can be saved`() {
        assertTrue(PlaceValidator.validate(place(name = "Gym"), rule).isEmpty())
    }

    @Test
    fun `K1_2_a default radius is valid`() {
        assertTrue(PlaceValidator.validate(place(), rule).isEmpty())
    }

    @Test
    fun `K1_2_a radius bounds 100 and 500 are valid`() {
        assertTrue(PlaceValidator.validate(place(radius = RoutineConfig.RADIUS_MIN), rule).isEmpty())
        assertTrue(PlaceValidator.validate(place(radius = RoutineConfig.RADIUS_MAX), rule).isEmpty())
    }

    @Test
    fun `K1_2_a radius outside 100 to 500 is rejected`() {
        val expected = setOf(ValidationError.RADIUS_OUT_OF_RANGE)
        assertEquals(expected, PlaceValidator.validate(place(radius = RoutineConfig.RADIUS_MIN - 1), rule))
        assertEquals(expected, PlaceValidator.validate(place(radius = RoutineConfig.RADIUS_MAX + 1), rule))
    }
}
