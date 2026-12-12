package sk.routinemaker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaceDaoTest {
    private lateinit var db: AppDatabase

    private val created = Instant.parse("2026-10-20T08:00:00Z")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun rule(placeId: Long) = RuleEntity(
        placeId = placeId,
        arriveBefore = LocalTime.of(8, 0),
        minDurationMinutes = 45,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        timesPerWeek = null,
    )

    private suspend fun savePlace(name: String): Long {
        val id = db.placeDao().insertPlace(
            PlaceEntity(name = name, latitude = 48.1486, longitude = 17.1077, createdAt = created),
        )
        db.placeDao().upsertRule(rule(id))
        return id
    }

    @Test
    fun `K1_1_a save and load PlaceWithRule`() = runBlocking {
        val id = savePlace("Gym")

        val loaded = db.placeDao().getById(id)

        assertNotNull(loaded)
        assertEquals("Gym", loaded!!.place.name)
        assertEquals(150, loaded.place.radiusMeters)
        assertEquals(created, loaded.place.createdAt)
        assertEquals(rule(id), loaded.rule)
        assertEquals(1, db.placeDao().count())
    }

    @Test
    fun `K1_3_a getAll is ordered by name ignoring case`() = runBlocking {
        savePlace("zoo")
        savePlace("Bazén")
        savePlace("Gym")

        assertEquals(listOf("Bazén", "Gym", "zoo"), db.placeDao().getAll().map { it.place.name })
    }

    @Test
    fun `R15 deleting place cascades to rule visits and daily results`() = runBlocking {
        val id = savePlace("Gym")
        db.visitDao().insert(VisitEntity(placeId = id, enteredAt = created, exitedAt = null))
        db.dailyResultDao().upsertAll(
            listOf(
                DailyResultEntity(
                    placeId = id,
                    date = LocalDate.parse("2026-10-20"),
                    scheduleType = ScheduleType.DAYS,
                    scheduled = true,
                    qualified = true,
                    weeklyTarget = null,
                ),
            ),
        )
        assertNotNull(db.visitDao().getOpen(id))

        db.placeDao().delete(id)

        assertNull(db.placeDao().getById(id))
        assertEquals(0, db.placeDao().count())
        assertNull(db.visitDao().getLast(id))
        assertEquals(
            0,
            db.dailyResultDao().getBetween(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")).size,
        )
        val ruleCount = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM rule").use {
            it.moveToFirst()
            it.getInt(0)
        }
        assertEquals(0, ruleCount)
    }
}
