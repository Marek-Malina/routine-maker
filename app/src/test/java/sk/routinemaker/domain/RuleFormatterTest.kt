package sk.routinemaker.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.LocalTime

class RuleFormatterTest {
    private val planA = RuleEntity(
        placeId = 1,
        arriveBefore = null,
        minDurationMinutes = null,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        timesPerWeek = null,
    )

    @Test
    fun `K1_3_a plan A with time and duration`() {
        val rule = planA.copy(arriveBefore = LocalTime.of(8, 0), minDurationMinutes = 45)
        assertEquals("pred 8:00 · 45 min · Po, St, Pi", RuleFormatter.summary(rule))
    }

    @Test
    fun `K1_3_a plan A without time and duration shows only days`() {
        assertEquals("Po, St, Pi", RuleFormatter.summary(planA))
    }

    @Test
    fun `K1_3_a plan A with time only`() {
        assertEquals("pred 7:05 · Po, St, Pi", RuleFormatter.summary(planA.copy(arriveBefore = LocalTime.of(7, 5))))
    }

    @Test
    fun `K1_3_a plan A with duration only`() {
        assertEquals("30 min · Po, St, Pi", RuleFormatter.summary(planA.copy(minDurationMinutes = 30)))
    }

    @Test
    fun `K1_3_a plan A days are in week order with Slovak abbreviations`() {
        val rule = planA.copy(daysOfWeek = DayOfWeek.entries.reversed().toSet())
        assertEquals("Po, Ut, St, Št, Pi, So, Ne", RuleFormatter.summary(rule))
    }

    @Test
    fun `K1_3_a plan B shows times per week`() {
        val rule = planA.copy(scheduleType = ScheduleType.WEEKLY_COUNT, daysOfWeek = emptySet(), timesPerWeek = 3)
        assertEquals("3× týždenne", RuleFormatter.summary(rule))
    }

    @Test
    fun `K1_3_a plan B with time and duration`() {
        val rule = planA.copy(
            scheduleType = ScheduleType.WEEKLY_COUNT, daysOfWeek = emptySet(), timesPerWeek = 2,
            arriveBefore = LocalTime.of(18, 30), minDurationMinutes = 60,
        )
        assertEquals("pred 18:30 · 60 min · 2× týždenne", RuleFormatter.summary(rule))
    }
}
