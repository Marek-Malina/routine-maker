package sk.routinemaker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.db.VisitEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class RuleEvaluatorTest {
    private val zone = ZoneId.of("Europe/Bratislava")
    private val monday = LocalDate.of(2026, 10, 19)
    private val tuesday = monday.plusDays(1)

    private val gymRule = RuleEntity(
        placeId = 1,
        arriveBefore = LocalTime.of(8, 0),
        minDurationMinutes = 45,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        timesPerWeek = null,
    )

    private fun at(date: LocalDate, h: Int, m: Int, s: Int = 0): Instant =
        date.atTime(h, m, s).atZone(zone).toInstant()

    private fun visit(date: LocalDate, from: LocalTime, to: LocalTime?) = VisitEntity(
        placeId = 1,
        enteredAt = at(date, from.hour, from.minute, from.second),
        exitedAt = to?.let { at(date, it.hour, it.minute, it.second) },
    )

    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    private fun evaluate(rule: RuleEntity, date: LocalDate, visits: List<VisitEntity>, now: Instant) =
        RuleEvaluator.evaluate(rule, date, visits, now, zone)

    @Test
    fun `K4_1_a arrival 7_40 leave 8_30 is fulfilled`() {
        val result = evaluate(gymRule, monday, listOf(visit(monday, t(7, 40), t(8, 30))), at(monday, 12, 0))
        assertEquals(DayStatus.FULFILLED, result.status)
        assertTrue(result.qualified)
    }

    @Test
    fun `K4_1_b arrival 8_10 is missed`() {
        val result = evaluate(gymRule, monday, listOf(visit(monday, t(8, 10), t(9, 30))), at(monday, 12, 0))
        assertEquals(DayStatus.MISSED, result.status)
        assertFalse(result.qualified)
    }

    @Test
    fun `K4_1_c arrival 7_40 leave 8_00 is too short and missed`() {
        val result = evaluate(gymRule, monday, listOf(visit(monday, t(7, 40), t(8, 0))), at(monday, 12, 0))
        assertEquals(DayStatus.MISSED, result.status)
    }

    @Test
    fun `K4_1_d without visit at 7_00 is pending`() {
        assertEquals(DayStatus.PENDING, evaluate(gymRule, monday, emptyList(), at(monday, 7, 0)).status)
    }

    @Test
    fun `K4_1_d without visit at 8_01 is missed`() {
        assertEquals(DayStatus.MISSED, evaluate(gymRule, monday, emptyList(), at(monday, 8, 1)).status)
    }

    @Test
    fun `K4_1_e unselected Tuesday is not scheduled`() {
        assertEquals(DayStatus.NOT_SCHEDULED, evaluate(gymRule, tuesday, emptyList(), at(tuesday, 7, 0)).status)
    }

    @Test
    fun `boundary arrival exactly 8_00 counts as in time`() {
        val rule = gymRule.copy(minDurationMinutes = null)
        val result = evaluate(rule, monday, listOf(visit(monday, t(8, 0), t(9, 0))), at(monday, 12, 0))
        assertEquals(DayStatus.FULFILLED, result.status)
    }

    @Test
    fun `boundary arrival 8_00_01 is late`() {
        val rule = gymRule.copy(minDurationMinutes = null)
        val late = VisitEntity(placeId = 1, enteredAt = at(monday, 8, 0, 1), exitedAt = at(monday, 9, 0))
        assertEquals(DayStatus.MISSED, evaluate(rule, monday, listOf(late), at(monday, 12, 0)).status)
    }

    @Test
    fun `boundary now exactly 8_00 without visit is missed`() {
        assertEquals(DayStatus.MISSED, evaluate(gymRule, monday, emptyList(), at(monday, 8, 0)).status)
    }

    @Test
    fun `boundary now 7_59 without visit is pending`() {
        assertEquals(DayStatus.PENDING, evaluate(gymRule, monday, emptyList(), at(monday, 7, 59)).status)
    }

    @Test
    fun `boundary duration exactly 45 minutes qualifies`() {
        val result = evaluate(gymRule, monday, listOf(visit(monday, t(7, 0), t(7, 45))), at(monday, 12, 0))
        assertEquals(DayStatus.FULFILLED, result.status)
    }

    @Test
    fun `R5 ongoing visit that is on time but still too short is pending after 8_00`() {
        val ongoing = visit(monday, t(7, 50), null)
        val result = evaluate(gymRule, monday, listOf(ongoing), at(monday, 8, 20))
        assertEquals(DayStatus.PENDING, result.status)
        assertFalse(result.qualified)
    }

    @Test
    fun `R5 ongoing visit becomes fulfilled once the duration is reached`() {
        val ongoing = visit(monday, t(7, 50), null)
        val result = evaluate(gymRule, monday, listOf(ongoing), at(monday, 8, 35))
        assertEquals(DayStatus.FULFILLED, result.status)
    }

    @Test
    fun `R5 ongoing visit that arrived late is missed`() {
        val ongoing = visit(monday, t(8, 10), null)
        assertEquals(DayStatus.MISSED, evaluate(gymRule, monday, listOf(ongoing), at(monday, 8, 20)).status)
    }

    @Test
    fun `R5 isQualifying uses now as end of an ongoing visit`() {
        val ongoing = visit(monday, t(7, 0), null)
        assertFalse(RuleEvaluator.isQualifying(gymRule, ongoing, at(monday, 7, 44), zone))
        assertTrue(RuleEvaluator.isQualifying(gymRule, ongoing, at(monday, 7, 45), zone))
    }

    @Test
    fun `R4 rule without time is pending until midnight`() {
        val rule = gymRule.copy(arriveBefore = null)
        assertEquals(DayStatus.PENDING, evaluate(rule, monday, emptyList(), at(monday, 23, 59, 59)).status)
    }

    @Test
    fun `boundary midnight rule without time is missed at 00_00 of next day`() {
        val rule = gymRule.copy(arriveBefore = null)
        val midnight = at(tuesday, 0, 0)
        assertEquals(DayStatus.MISSED, evaluate(rule, monday, emptyList(), midnight).status)
    }

    @Test
    fun `R4 rule without time and duration is fulfilled by any visit`() {
        val rule = gymRule.copy(arriveBefore = null, minDurationMinutes = null)
        val result = evaluate(rule, monday, listOf(visit(monday, t(23, 50), t(23, 59))), at(tuesday, 0, 5))
        assertEquals(DayStatus.FULFILLED, result.status)
    }

    @Test
    fun `R7 two visits count as a single qualified day`() {
        val visits = listOf(visit(monday, t(7, 0), t(8, 0)), visit(monday, t(17, 0), t(18, 0)))
        val result = evaluate(gymRule, monday, visits, at(monday, 20, 0))
        assertEquals(DayStatus.FULFILLED, result.status)
        assertTrue(result.qualified)
    }

    @Test
    fun `R8 weekly plan with a qualifying visit is fulfilled`() {
        val rule = gymRule.copy(scheduleType = ScheduleType.WEEKLY_COUNT, timesPerWeek = 3)
        val result = evaluate(rule, tuesday, listOf(visit(tuesday, t(7, 0), t(8, 0))), at(tuesday, 12, 0))
        assertEquals(DayStatus.FULFILLED, result.status)
        assertTrue(result.qualified)
    }

    @Test
    fun `R8 weekly plan without a qualifying visit is not scheduled never missed`() {
        val rule = gymRule.copy(scheduleType = ScheduleType.WEEKLY_COUNT, timesPerWeek = 3)
        val result = evaluate(rule, tuesday, emptyList(), at(tuesday, 23, 0))
        assertEquals(DayStatus.NOT_SCHEDULED, result.status)
        assertFalse(result.qualified)
    }

    @Test
    fun `R8 unscheduled day with a qualifying visit still reports qualified`() {
        val result = evaluate(gymRule, tuesday, listOf(visit(tuesday, t(7, 0), t(8, 0))), at(tuesday, 12, 0))
        assertEquals(DayStatus.NOT_SCHEDULED, result.status)
        assertTrue(result.qualified)
    }
}
