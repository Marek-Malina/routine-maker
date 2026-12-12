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
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.VisitEntity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VisitRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: VisitRepository

    private val zone = ZoneId.of("Europe/Bratislava")
    private val now = Instant.parse("2026-10-21T10:00:00Z")
    private val t0 = Instant.parse("2026-10-20T06:00:00Z")
    private var placeId = 0L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = VisitRepository(db.visitDao(), Clock.fixed(now, zone))
        placeId = runBlocking { addPlace("Gym") }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun addPlace(name: String): Long =
        db.placeDao().insertPlace(
            PlaceEntity(name = name, latitude = 48.0, longitude = 17.0, createdAt = t0),
        )

    private suspend fun visits(id: Long = placeId) =
        db.visitDao().getForPlaceBetween(id, Instant.EPOCH, Instant.parse("2100-01-01T00:00:00Z"))

    @Test
    fun `K3_1_a enter creates an open visit`() = runBlocking {
        repo.onEnter(placeId, t0)
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0, all[0].enteredAt)
        assertNull(all[0].exitedAt)
        assertTrue(repo.isInside(placeId))
    }

    @Test
    fun `K3_1_b exit closes the visit with exit time`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(3600))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0.plusSeconds(3600), all[0].exitedAt)
        assertFalse(repo.isInside(placeId))
    }

    @Test
    fun `K3_1_c visit shorter than 5 minutes is deleted`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(4 * 60 + 59))
        assertTrue(visits().isEmpty())
    }

    @Test
    fun `K3_1_c visit of exactly 5 minutes is kept`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(5 * 60))
        assertEquals(1, visits().size)
    }

    @Test
    fun `K3_1_d leave and return within 10 minutes is one visit`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(30 * 60))
        repo.onEnter(placeId, t0.plusSeconds(30 * 60 + 8 * 60))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0, all[0].enteredAt)
        assertNull(all[0].exitedAt)
    }

    @Test
    fun `K3_1_d return exactly 10 minutes after leaving still merges`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(30 * 60))
        repo.onEnter(placeId, t0.plusSeconds(40 * 60))
        assertEquals(1, visits().size)
    }

    @Test
    fun `K3_1_d return after more than 10 minutes is a new visit`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(30 * 60))
        repo.onEnter(placeId, t0.plusSeconds(40 * 60 + 1))
        assertEquals(2, visits().size)
    }

    @Test
    fun `K3_1_d merged visit keeps full length after final exit`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(30 * 60))
        repo.onEnter(placeId, t0.plusSeconds(35 * 60))
        repo.onExit(placeId, t0.plusSeconds(60 * 60))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0.plusSeconds(60 * 60), all[0].exitedAt)
    }

    @Test
    fun `K3_1_d merge after a deleted short visit starts a new visit`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(60))
        repo.onEnter(placeId, t0.plusSeconds(120))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0.plusSeconds(120), all[0].enteredAt)
    }

    @Test
    fun `K3_1_a duplicate enter does not create a second visit`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.onEnter(placeId, t0.plusSeconds(120))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0, all[0].enteredAt)
    }

    @Test
    fun `K3_1_b exit without an open visit changes nothing`() = runBlocking {
        repo.onExit(placeId, t0)
        assertTrue(visits().isEmpty())
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(3600))
        repo.onExit(placeId, t0.plusSeconds(7200))
        val all = visits()
        assertEquals(1, all.size)
        assertEquals(t0.plusSeconds(3600), all[0].exitedAt)
    }

    @Test
    fun `K3_1_a visits of different places are independent`() = runBlocking {
        val other = addPlace("Work")
        repo.onEnter(placeId, t0)
        repo.onEnter(other, t0)
        repo.onExit(other, t0.plusSeconds(3600))
        assertTrue(repo.isInside(placeId))
        assertFalse(repo.isInside(other))
    }

    @Test
    fun `K3_1_a closeOpen closes the open visit at clock time`() = runBlocking {
        repo.onEnter(placeId, t0)
        repo.closeOpen(placeId)
        assertEquals(now, visits()[0].exitedAt)
        repo.closeOpen(placeId) // bez otvorenej návštevy nerobí nič
        assertEquals(1, visits().size)
    }

    @Test
    fun `R1 closeOpen deletes an open visit shorter than 5 minutes`() = runBlocking {
        repo.onEnter(placeId, now.minusSeconds(2 * 60))
        repo.closeOpen(placeId)
        assertEquals(0, visits().size)
    }

    @Test
    fun `R1 closeOpen keeps an open visit of exactly 5 minutes`() = runBlocking {
        repo.onEnter(placeId, now.minusSeconds(5 * 60))
        repo.closeOpen(placeId)
        assertEquals(now, visits()[0].exitedAt)
    }

    @Test
    fun `O2 closeForgotten closes open visit at 23_59 of its start day`() = runBlocking {
        val entered = Instant.parse("2026-10-20T16:30:00Z") // 18:30 lokálne
        db.visitDao().insert(VisitEntity(placeId = placeId, enteredAt = entered, exitedAt = null))
        repo.closeForgotten(LocalDate.of(2026, 10, 20))
        val expected = LocalDate.of(2026, 10, 20).atTime(23, 59).atZone(zone).toInstant()
        assertEquals(expected, visits()[0].exitedAt)
    }

    @Test
    fun `O2 closeForgotten also closes older open visits`() = runBlocking {
        val entered = Instant.parse("2026-10-18T10:00:00Z")
        db.visitDao().insert(VisitEntity(placeId = placeId, enteredAt = entered, exitedAt = null))
        repo.closeForgotten(LocalDate.of(2026, 10, 20))
        val expected = LocalDate.of(2026, 10, 18).atTime(23, 59).atZone(zone).toInstant()
        assertEquals(expected, visits()[0].exitedAt)
    }

    @Test
    fun `O2 closeForgotten leaves later and already closed visits alone`() = runBlocking {
        val closedExit = Instant.parse("2026-10-20T08:00:00Z")
        db.visitDao().insert(VisitEntity(placeId = placeId, enteredAt = t0, exitedAt = closedExit))
        val later = Instant.parse("2026-10-21T06:00:00Z")
        db.visitDao().insert(VisitEntity(placeId = placeId, enteredAt = later, exitedAt = null))
        repo.closeForgotten(LocalDate.of(2026, 10, 20))
        val all = visits()
        assertEquals(closedExit, all[0].exitedAt)
        assertNull(all[1].exitedAt)
    }

    @Test
    fun `K3_3_a observeHistory returns newest first with place name`() = runBlocking {
        val other = addPlace("Work")
        repo.onEnter(placeId, t0)
        repo.onExit(placeId, t0.plusSeconds(3600))
        repo.onEnter(other, t0.plusSeconds(7200))
        repo.onExit(other, t0.plusSeconds(10800))
        val history = repo.observeHistory(LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 20)).first()
        assertEquals(listOf("Work", "Gym"), history.map { it.placeName })
        val outside = repo.observeHistory(LocalDate.of(2026, 10, 21), LocalDate.of(2026, 10, 21)).first()
        assertTrue(outside.isEmpty())
    }
}
