package sk.routinemaker.scheduling

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.data.repository.PlaceRepository
import sk.routinemaker.data.repository.SummaryRepository
import sk.routinemaker.data.repository.VisitRepository
import sk.routinemaker.location.GeofenceManager
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScheduleCoordinatorTest {
    private val zone = ZoneId.of("Europe/Bratislava")
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `K4_1_a catchUp finalizes everything up to yesterday and not today`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clock = Clock.fixed(Instant.parse("2026-10-22T08:00:00Z"), zone)   // štvrtok
        val settings = SettingsStore(context)
        val id = db.placeDao().insertPlace(
            PlaceEntity(name = "Gym", latitude = 48.0, longitude = 17.0, createdAt = Instant.parse("2026-10-19T04:00:00Z")),
        )
        db.placeDao().upsertRule(RuleEntity(id, null, null, ScheduleType.DAYS, setOf(DayOfWeek.MONDAY), null))
        val summary = SummaryRepository(db, VisitRepository(db.visitDao(), clock), settings, clock)
        val alarms = AlarmScheduler(context, clock)
        val places = PlaceRepository(db, GeofenceManager(context), alarms, VisitRepository(db.visitDao(), clock), clock)

        ScheduleCoordinator(places, summary, alarms, settings, clock).catchUp()

        assertEquals(LocalDate.of(2026, 10, 21), settings.getLastFinalizedDate())
        assertEquals(3, db.dailyResultDao().getBetween(LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 31)).size)
    }

    private suspend fun setUpPlace(rule: (Long) -> RuleEntity, clock: Clock): Triple<ScheduleCoordinator, AlarmScheduler, Long> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context)
        val id = db.placeDao().insertPlace(
            PlaceEntity(name = "Gym", latitude = 48.0, longitude = 17.0, createdAt = Instant.parse("2026-10-01T04:00:00Z")),
        )
        db.placeDao().upsertRule(rule(id))
        val alarms = AlarmScheduler(context, clock)
        val places = PlaceRepository(db, GeofenceManager(context), alarms, VisitRepository(db.visitDao(), clock), clock)
        val coordinator = ScheduleCoordinator(places, SummaryRepository(db, VisitRepository(db.visitDao(), clock), settings, clock), alarms, settings, clock)
        return Triple(coordinator, alarms, id)
    }

    private fun gymRule(id: Long, reminderEnabled: Boolean = true) = RuleEntity(
        placeId = id,
        arriveBefore = LocalTime.of(8, 0),
        minDurationMinutes = null,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(DayOfWeek.THURSDAY),
        timesPerWeek = null,
        reminderEnabled = reminderEnabled,
        reminderMinutesBefore = 30,
    )

    @Test
    fun `K5_1_a rescheduleToday sets the reminder 30 minutes before arrival`() = runBlocking {
        val clock = Clock.fixed(LocalDateTime.of(2026, 10, 22, 6, 0).atZone(zone).toInstant(), zone)   // štvrtok
        val (coordinator, _, _) = setUpPlace({ gymRule(it) }, clock)

        coordinator.rescheduleToday()

        val alarm = shadowOf(context().getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()
        assertEquals(
            LocalDateTime.of(2026, 10, 22, 7, 30).atZone(zone).toInstant().toEpochMilli(),
            alarm!!.triggerAtMs,
        )
    }

    @Test
    fun `K5_2_a rescheduleToday removes the reminder when it was disabled`() = runBlocking {
        val clock = Clock.fixed(LocalDateTime.of(2026, 10, 22, 6, 0).atZone(zone).toInstant(), zone)
        val (coordinator, _, id) = setUpPlace({ gymRule(it) }, clock)
        coordinator.rescheduleToday()
        db.placeDao().upsertRule(gymRule(id, reminderEnabled = false))

        coordinator.rescheduleToday()

        assertNull(shadowOf(context().getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm())
    }

    @Test
    fun `K5_1_a rescheduleToday skips a reminder time that already passed`() = runBlocking {
        val clock = Clock.fixed(LocalDateTime.of(2026, 10, 22, 7, 45).atZone(zone).toInstant(), zone)
        val (coordinator, _, _) = setUpPlace({ gymRule(it) }, clock)

        coordinator.rescheduleToday()

        assertNull(shadowOf(context().getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm())
    }

    @Test
    fun `K4_3_a catchUp schedules the daily summary and reminders`() = runBlocking {
        val clock = Clock.fixed(LocalDateTime.of(2026, 10, 22, 6, 0).atZone(zone).toInstant(), zone)
        val (coordinator, _, _) = setUpPlace({ gymRule(it) }, clock)

        coordinator.catchUp()

        assertEquals(2, shadowOf(context().getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}
