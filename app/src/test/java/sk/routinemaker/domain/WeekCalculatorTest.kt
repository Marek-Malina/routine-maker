package sk.routinemaker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import sk.routinemaker.data.db.DailyResultEntity
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WeekCalculatorTest {
    private val zone = ZoneId.of("Europe/Bratislava")
    private val weekStart = LocalDate.of(2026, 10, 19)   // pondelok
    private val nextMonday = weekStart.plusWeeks(1)
    private val longAgo = Instant.parse("2026-01-01T00:00:00Z")

    private fun placeA(id: Long, days: Set<DayOfWeek>, created: Instant = longAgo) = PlaceWithRule(
        PlaceEntity(id = id, name = "A$id", latitude = 0.0, longitude = 0.0, createdAt = created),
        RuleEntity(id, null, null, ScheduleType.DAYS, days, null),
    )

    private fun placeB(id: Long, target: Int, created: Instant = longAgo) = PlaceWithRule(
        PlaceEntity(id = id, name = "B$id", latitude = 0.0, longitude = 0.0, createdAt = created),
        RuleEntity(id, null, null, ScheduleType.WEEKLY_COUNT, emptySet(), target),
    )

    private fun resultA(id: Long, date: LocalDate, scheduled: Boolean, qualified: Boolean) =
        DailyResultEntity(id, date, ScheduleType.DAYS, scheduled, qualified, null)

    private fun resultB(id: Long, date: LocalDate, qualified: Boolean, target: Int) =
        DailyResultEntity(id, date, ScheduleType.WEEKLY_COUNT, false, qualified, target)

    /** Plán B s cieľom [target] a platnými návštevami v prvých [visits] dňoch uzavretého týždňa. */
    private fun closedWeekB(id: Long, target: Int, visits: Int): List<DailyResultEntity> =
        (0 until 7).map { resultB(id, weekStart.plusDays(it.toLong()), it < visits, target) }

    private fun summarize(
        places: List<PlaceWithRule>,
        results: List<DailyResultEntity>,
        today: LocalDate = nextMonday,
        todayStatuses: Map<Long, DayStatus> = emptyMap(),
    ) = WeekCalculator.summarize(weekStart, today, places, results, todayStatuses, zone)

    @Test
    fun `weekStartOf returns Monday for every day of the week`() {
        for (i in 0 until 7) {
            assertEquals(weekStart, WeekCalculator.weekStartOf(weekStart.plusDays(i.toLong())))
        }
        assertEquals(nextMonday, WeekCalculator.weekStartOf(nextMonday))
    }

    @Test
    fun `K4_2_a weekly plan target 3 with visits on Monday and Tuesday shows 2 of 3 (67 percent)`() {
        val week = summarize(listOf(placeB(1, 3)), closedWeekB(1, 3, visits = 2))
        val place = week.places.single()
        assertEquals(2, place.fulfilled)
        assertEquals(3, place.required)
        assertEquals(67, place.percent)
        assertEquals(DayStatus.FULFILLED, place.days.getValue(weekStart))
        assertEquals(DayStatus.FULFILLED, place.days.getValue(weekStart.plusDays(1)))
        assertEquals(DayStatus.NOT_SCHEDULED, place.days.getValue(weekStart.plusDays(2)))
    }

    @Test
    fun `K4_2_b weekly plan target 3 with 5 visits is capped at 100 percent`() {
        val week = summarize(listOf(placeB(1, 3)), closedWeekB(1, 3, visits = 5))
        val place = week.places.single()
        assertEquals(3, place.fulfilled)
        assertEquals(3, place.required)
        assertEquals(100, place.percent)
        assertEquals(100, week.totalPercent)
    }

    @Test
    fun `K4_2_c total is sum of fulfilled over sum of required not average of percents`() {
        val results = listOf(
            resultA(1, weekStart, scheduled = true, qualified = true),
            resultA(1, weekStart.plusDays(2), scheduled = true, qualified = false),
        ) + closedWeekB(2, 4, visits = 4)
        val week = summarize(
            listOf(placeA(1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), placeB(2, 4)),
            results,
        )
        assertEquals(50, week.places[0].percent)
        assertEquals(100, week.places[1].percent)
        assertEquals(83, week.totalPercent)   // 5 / 6, nie priemer 75
    }

    @Test
    fun `K4_2_c total is null when nothing is required`() {
        val week = summarize(listOf(placeA(1, setOf(DayOfWeek.MONDAY))), emptyList(), today = weekStart.plusWeeks(2))
        assertNull(week.totalPercent)
        assertNull(week.places.single().percent)
    }

    @Test
    fun `K4_2_a plan A dots follow stored results`() {
        val results = listOf(
            resultA(1, weekStart, scheduled = true, qualified = true),
            resultA(1, weekStart.plusDays(1), scheduled = false, qualified = false),
            resultA(1, weekStart.plusDays(2), scheduled = true, qualified = false),
        )
        val days = summarize(listOf(placeA(1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))), results)
            .places.single().days
        assertEquals(7, days.size)
        assertEquals(DayStatus.FULFILLED, days.getValue(weekStart))
        assertEquals(DayStatus.NOT_SCHEDULED, days.getValue(weekStart.plusDays(1)))
        assertEquals(DayStatus.MISSED, days.getValue(weekStart.plusDays(2)))
    }

    private val wednesday = weekStart.plusDays(2)
    private val monWedFri = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
    private val mondayAndTuesday = listOf(
        resultA(1, weekStart, scheduled = true, qualified = true),
        resultA(1, weekStart.plusDays(1), scheduled = false, qualified = false),
    )

    @Test
    fun `R9 unfinished week does not count today while it is pending nor future days`() {
        val week = summarize(
            listOf(placeA(1, monWedFri)), mondayAndTuesday, today = wednesday,
            todayStatuses = mapOf(1L to DayStatus.PENDING),
        )
        val place = week.places.single()
        assertEquals(1, place.required)
        assertEquals(1, place.fulfilled)
        assertEquals(DayStatus.PENDING, place.days.getValue(wednesday))
        assertEquals(DayStatus.PENDING, place.days.getValue(weekStart.plusDays(4)))   // budúci piatok
    }

    @Test
    fun `R9 unfinished week counts today when it is missed`() {
        val week = summarize(
            listOf(placeA(1, monWedFri)), mondayAndTuesday, today = wednesday,
            todayStatuses = mapOf(1L to DayStatus.MISSED),
        )
        assertEquals(1, week.places.single().fulfilled)
        assertEquals(2, week.places.single().required)
        assertEquals(50, week.totalPercent)
    }

    @Test
    fun `R9 unfinished week counts today when it is fulfilled`() {
        val week = summarize(
            listOf(placeA(1, monWedFri)), mondayAndTuesday, today = wednesday,
            todayStatuses = mapOf(1L to DayStatus.FULFILLED),
        )
        assertEquals(2, week.places.single().fulfilled)
        assertEquals(2, week.places.single().required)
        assertEquals(100, week.totalPercent)
    }

    @Test
    fun `R9 weekly plan in an unfinished week still requires the full target`() {
        val results = listOf(resultB(1, weekStart, true, 3), resultB(1, weekStart.plusDays(1), true, 3))
        val week = summarize(
            listOf(placeB(1, 3)), results, today = wednesday,
            todayStatuses = mapOf(1L to DayStatus.NOT_SCHEDULED),
        )
        assertEquals(2, week.places.single().fulfilled)
        assertEquals(3, week.places.single().required)
        assertEquals(67, week.totalPercent)
    }

    @Test
    fun `R9 days before the place was created are not counted`() {
        val created = wednesday.atTime(9, 0).atZone(zone).toInstant()
        val friday = weekStart.plusDays(4)
        val results = listOf(
            resultA(1, weekStart, scheduled = true, qualified = true),   // pred vytvorením, ignoruje sa
            resultA(1, wednesday, scheduled = true, qualified = true),
        )
        val week = summarize(
            listOf(placeA(1, monWedFri, created)), results, today = friday,
            todayStatuses = mapOf(1L to DayStatus.MISSED),
        )
        val place = week.places.single()
        assertEquals(DayStatus.NOT_SCHEDULED, place.days.getValue(weekStart))
        assertEquals(1, place.fulfilled)
        assertEquals(2, place.required)
    }

    @Test
    fun `R9 place created after the viewed week has nothing required`() {
        val created = nextMonday.atTime(9, 0).atZone(zone).toInstant()
        val week = summarize(listOf(placeB(1, 3, created)), emptyList(), today = nextMonday.plusDays(1))
        assertEquals(0, week.places.single().required)
        assertNull(week.totalPercent)
    }

    @Test
    fun `R10 stored days keep their own plan after the rule changed`() {
        // Pravidlo je dnes plán B, uzavreté dni sú z plánu A.
        val results = listOf(
            resultA(1, weekStart, scheduled = true, qualified = false),
        )
        val week = summarize(listOf(placeB(1, 3)), results)
        val place = week.places.single()
        assertEquals(DayStatus.MISSED, place.days.getValue(weekStart))
        assertEquals(1, place.required)
        assertEquals(0, place.fulfilled)
    }
}
