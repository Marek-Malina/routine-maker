package sk.routinemaker.scheduling

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
        val summary = SummaryRepository(db, settings, clock)
        val places = PlaceRepository(db, GeofenceManager(context), VisitRepository(db.visitDao(), clock), clock)

        ScheduleCoordinator(places, summary, settings, clock).catchUp()

        assertEquals(LocalDate.of(2026, 10, 21), settings.getLastFinalizedDate())
        assertEquals(3, db.dailyResultDao().getBetween(LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 31)).size)
    }
}
