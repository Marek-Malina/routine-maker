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
import java.time.LocalTime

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

    private fun planB(times: Int?) =
        rule.copy(scheduleType = ScheduleType.WEEKLY_COUNT, daysOfWeek = emptySet(), timesPerWeek = times)

    @Test
    fun `K2_1_a rule without arrival time can be saved`() {
        assertTrue(PlaceValidator.validate(place(), rule.copy(arriveBefore = null)).isEmpty())
    }

    @Test
    fun `K2_1_a rule with arrival time can be saved`() {
        for (t in listOf(LocalTime.of(0, 0), LocalTime.of(8, 0), LocalTime.of(23, 59))) {
            assertTrue(PlaceValidator.validate(place(), rule.copy(arriveBefore = t)).isEmpty())
        }
    }

    @Test
    fun `K2_2_a no minimum duration can be saved`() {
        assertTrue(PlaceValidator.validate(place(), rule.copy(minDurationMinutes = null)).isEmpty())
    }

    @Test
    fun `K2_2_a minimum duration bounds 5 and 600 are valid`() {
        for (m in listOf(RoutineConfig.MIN_DURATION_MIN, RoutineConfig.MIN_DURATION_MAX)) {
            assertTrue(PlaceValidator.validate(place(), rule.copy(minDurationMinutes = m)).isEmpty())
        }
    }

    @Test
    fun `K2_2_a minimum duration outside 5 to 600 is rejected`() {
        val expected = setOf(ValidationError.MIN_DURATION_OUT_OF_RANGE)
        for (m in listOf(0, RoutineConfig.MIN_DURATION_MIN - 1, RoutineConfig.MIN_DURATION_MAX + 1)) {
            assertEquals(expected, PlaceValidator.validate(place(), rule.copy(minDurationMinutes = m)))
        }
    }

    @Test
    fun `K2_3_a plan A without selected day is rejected`() {
        assertEquals(
            setOf(ValidationError.NO_DAYS_SELECTED),
            PlaceValidator.validate(place(), rule.copy(daysOfWeek = emptySet())),
        )
    }

    @Test
    fun `K2_3_a plan A with one day can be saved`() {
        assertTrue(PlaceValidator.validate(place(), rule.copy(daysOfWeek = setOf(DayOfWeek.SUNDAY))).isEmpty())
    }

    @Test
    fun `K2_3_a plan B target 1 to 7 is valid`() {
        for (n in RoutineConfig.TIMES_PER_WEEK_MIN..RoutineConfig.TIMES_PER_WEEK_MAX) {
            assertTrue(PlaceValidator.validate(place(), planB(n)).isEmpty())
        }
    }

    @Test
    fun `K2_3_a plan B target outside 1 to 7 or missing is rejected`() {
        val expected = setOf(ValidationError.TIMES_PER_WEEK_OUT_OF_RANGE)
        for (n in listOf(null, RoutineConfig.TIMES_PER_WEEK_MIN - 1, RoutineConfig.TIMES_PER_WEEK_MAX + 1)) {
            assertEquals(expected, PlaceValidator.validate(place(), planB(n)))
        }
    }

    @Test
    fun `R11 reminder minutes bounds 5 and 120 are valid`() {
        for (m in listOf(RoutineConfig.REMINDER_MIN_MINUTES, RoutineConfig.REMINDER_MAX_MINUTES)) {
            assertTrue(PlaceValidator.validate(place(), rule.copy(reminderMinutesBefore = m)).isEmpty())
        }
    }

    @Test
    fun `R11 reminder minutes outside 5 to 120 are rejected`() {
        val expected = setOf(ValidationError.REMINDER_OUT_OF_RANGE)
        for (m in listOf(RoutineConfig.REMINDER_MIN_MINUTES - 1, RoutineConfig.REMINDER_MAX_MINUTES + 1)) {
            assertEquals(expected, PlaceValidator.validate(place(), rule.copy(reminderMinutesBefore = m)))
        }
    }

    @Test
    fun `R11 reminder minutes are not checked when reminder is disabled`() {
        val r = rule.copy(reminderEnabled = false, reminderMinutesBefore = 0)
        assertTrue(PlaceValidator.validate(place(), r).isEmpty())
    }
}
