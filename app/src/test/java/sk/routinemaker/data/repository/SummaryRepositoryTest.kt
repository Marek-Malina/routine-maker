package sk.routinemaker.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.db.DailyResultEntity
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.db.VisitEntity
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.domain.DayStatus
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SummaryRepositoryTest {
    /** Hodiny, ktorých čas sa dá v teste posúvať. */
    private class MutableClock(var current: Instant, private val zoneId: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)
        override fun instant(): Instant = current
    }

    private val zone = ZoneId.of("Europe/Bratislava")
    private val monday = LocalDate.of(2026, 10, 19)
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsStore
    private lateinit var clock: MutableClock
    private lateinit var repo: SummaryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = SettingsStore(context)
        clock = MutableClock(at(monday.plusDays(1), 10, 0), zone)
        repo = SummaryRepository(db, VisitRepository(db.visitDao(), clock), settings, clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun at(date: LocalDate, h: Int, m: Int): Instant = date.atTime(h, m).atZone(zone).toInstant()

    private fun rule(
        id: Long,
        minDuration: Int? = null,
        arriveBefore: LocalTime? = null,
        days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
        type: ScheduleType = ScheduleType.DAYS,
        target: Int? = null,
    ) = RuleEntity(id, arriveBefore, minDuration, type, days, target)

    private suspend fun addPlace(created: Instant, rule: (Long) -> RuleEntity): Long {
        val id = db.placeDao().insertPlace(
            PlaceEntity(name = "Gym", latitude = 48.0, longitude = 17.0, createdAt = created),
        )
        db.placeDao().upsertRule(rule(id))
        return id
    }

    private suspend fun addVisit(placeId: Long, date: LocalDate, from: Int, to: Int?) =
        db.visitDao().insert(
            VisitEntity(
                placeId = placeId,
                enteredAt = at(date, from, 0),
                exitedAt = to?.let { at(date, it, 0) },
            ),
        )

    private suspend fun results(from: LocalDate = monday, to: LocalDate = monday.plusDays(30)) =
        db.dailyResultDao().getBetween(from, to).sortedWith(compareBy({ it.date }, { it.placeId }))

    @Test
    fun `K2_3_b rule change shows in today immediately and does not change closed days`() = runBlocking {
        // Pondelok bol 20 min návšteva, pravidlo žiadalo 45 min; dnes je utorok.
        val created = at(monday, 6, 0)
        val id = addPlace(created) {
            rule(it, minDuration = 45, days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY))
        }
        db.visitDao().insert(VisitEntity(placeId = id, enteredAt = at(monday, 9, 0), exitedAt = at(monday, 9, 20)))
        db.visitDao().insert(VisitEntity(placeId = id, enteredAt = at(monday.plusDays(1), 9, 0), exitedAt = at(monday.plusDays(1), 9, 20)))
        repo.finalizeUpTo(monday)
        assertFalse(results().single().qualified)
        assertEquals(DayStatus.PENDING, repo.getToday().single().evaluation.status)

        // Používateľ zruší minimálnu dĺžku.
        db.placeDao().upsertRule(rule(id, minDuration = null, days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)))

        assertEquals(DayStatus.FULFILLED, repo.getToday().single().evaluation.status)
        repo.finalizeUpTo(monday)
        assertFalse(results().single().qualified)   // pondelok sa nezmenil
    }

    @Test
    fun `R10 closed day keeps its snapshot after the rule is changed and days are re-finalized`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it, days = setOf(DayOfWeek.MONDAY)) }
        addVisit(id, monday, 9, 10)
        repo.finalizeUpTo(monday)
        val before = results().single()
        assertTrue(before.scheduled)
        assertTrue(before.qualified)

        db.placeDao().upsertRule(rule(id, minDuration = 600, days = setOf(DayOfWeek.TUESDAY)))
        repo.finalizeUpTo(monday)

        assertEquals(listOf(before), results())
    }

    @Test
    fun `catching up 3 missed days creates results for each day and moves lastFinalizedDate`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it, days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)) }
        addVisit(id, monday, 9, 10)
        settings.setLastFinalizedDate(monday.minusDays(1))
        clock.current = at(monday.plusDays(3), 10, 0)   // štvrtok

        repo.finalizeUpTo(monday.plusDays(2))

        val saved = results()
        assertEquals(listOf(monday, monday.plusDays(1), monday.plusDays(2)), saved.map { it.date })
        assertEquals(listOf(true, false, true), saved.map { it.scheduled })
        assertEquals(listOf(true, false, false), saved.map { it.qualified })
        assertEquals(monday.plusDays(2), settings.getLastFinalizedDate())
    }

    @Test
    fun `catching up without lastFinalizedDate starts at the creation day of the oldest place`() = runBlocking {
        addPlace(at(monday.plusDays(1), 6, 0)) { rule(it) }
        addPlace(at(monday.plusDays(2), 6, 0)) { rule(it) }

        repo.finalizeUpTo(monday.plusDays(3))

        val dates = results().map { it.date }
        assertEquals(
            listOf(monday.plusDays(1), monday.plusDays(2), monday.plusDays(2), monday.plusDays(3), monday.plusDays(3)),
            dates,
        )
        assertEquals(monday.plusDays(3), settings.getLastFinalizedDate())
    }

    @Test
    fun `finalizeUpTo is idempotent`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it) }
        addVisit(id, monday, 9, 10)
        repo.finalizeUpTo(monday.plusDays(2))
        val first: List<DailyResultEntity> = results()

        repo.finalizeUpTo(monday.plusDays(2))
        repo.finalizeUpTo(monday.plusDays(1))

        assertEquals(3, first.size)
        assertEquals(first, results())
        assertEquals(monday.plusDays(2), settings.getLastFinalizedDate())
    }

    @Test
    fun `finalizeUpTo without any place does nothing`() = runBlocking {
        repo.finalizeUpTo(monday)
        assertTrue(results().isEmpty())
        assertNull(settings.getLastFinalizedDate())
    }

    @Test
    fun `O2 finalizing closes a forgotten open visit at 23_59 of its start day`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it) }
        addVisit(id, monday, 21, null)

        repo.finalizeUpTo(monday)

        val visit = db.visitDao().getLast(id)!!
        assertEquals(monday.atTime(23, 59).atZone(zone).toInstant(), visit.exitedAt)
        assertTrue(results().single().qualified)
    }

    @Test
    fun `R9 weekly plan snapshot stores the target and ignores the scheduled flag`() = runBlocking {
        addPlace(at(monday, 6, 0)) { rule(it, type = ScheduleType.WEEKLY_COUNT, days = emptySet(), target = 3) }
        repo.finalizeUpTo(monday)
        val result = results().single()
        assertEquals(ScheduleType.WEEKLY_COUNT, result.scheduleType)
        assertFalse(result.scheduled)
        assertEquals(3, result.weeklyTarget)
    }

    @Test
    fun `K4_1_a getToday reports fulfilled with the week progress and inside flag`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it, type = ScheduleType.WEEKLY_COUNT, days = emptySet(), target = 3) }
        addVisit(id, monday, 9, 10)                  // pondelok, uzavretý
        repo.finalizeUpTo(monday)
        addVisit(id, monday.plusDays(1), 9, null)    // dnes prebieha

        val item = repo.getToday().single()

        assertEquals(DayStatus.FULFILLED, item.evaluation.status)
        assertEquals(2, item.qualifiedDaysThisWeek)
        assertTrue(item.isInside)
        assertEquals(2, repo.qualifiedDaysThisWeek(id, monday.plusDays(1)))
    }

    @Test
    fun `K4_1_d observeToday emits live state and picks up a new visit`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it, days = setOf(DayOfWeek.TUESDAY)) }
        assertEquals(DayStatus.PENDING, repo.observeToday().first().single().evaluation.status)

        addVisit(id, monday.plusDays(1), 9, 10)

        assertEquals(DayStatus.FULFILLED, repo.observeToday().first().single().evaluation.status)
    }

    @Test
    fun `K4_2_a observeWeek combines stored days with today live`() = runBlocking {
        val id = addPlace(at(monday, 6, 0)) { rule(it, days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)) }
        addVisit(id, monday, 9, 10)
        repo.finalizeUpTo(monday)
        addVisit(id, monday.plusDays(1), 9, 10)

        val week = repo.observeWeek(monday).first()

        val place = week.places.single()
        assertEquals(DayStatus.FULFILLED, place.days.getValue(monday))
        assertEquals(DayStatus.FULFILLED, place.days.getValue(monday.plusDays(1)))
        assertEquals(2, place.fulfilled)
        assertEquals(2, place.required)
        assertEquals(100, week.totalPercent)
    }
}
