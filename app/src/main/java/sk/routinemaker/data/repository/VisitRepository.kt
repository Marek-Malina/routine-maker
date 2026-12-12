package sk.routinemaker.data.repository

import kotlinx.coroutines.flow.Flow
import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.VisitDao
import sk.routinemaker.data.db.VisitEntity
import sk.routinemaker.data.db.VisitWithPlace
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class VisitRepository(private val dao: VisitDao, private val clock: Clock) {
    /** Kapitola 6.2: ignoruje duplicitu, zlúči do MERGE_WINDOW (R2), inak vytvorí návštevu. */
    suspend fun onEnter(placeId: Long, at: Instant) {
        if (dao.getOpen(placeId) != null) return
        val last = dao.getLast(placeId)
        val lastExit = last?.exitedAt
        if (last != null && lastExit != null &&
            Duration.between(lastExit, at) <= RoutineConfig.MERGE_WINDOW
        ) {
            dao.update(last.copy(exitedAt = null))
            return
        }
        dao.insert(VisitEntity(placeId = placeId, enteredAt = at, exitedAt = null))
    }

    /** Kapitola 6.2: uzavrie otvorenú návštevu, kratšiu ako MIN_VISIT zmaže (R1). */
    suspend fun onExit(placeId: Long, at: Instant) {
        val open = dao.getOpen(placeId) ?: return
        if (Duration.between(open.enteredAt, at) < RoutineConfig.MIN_VISIT) {
            dao.delete(open)
        } else {
            dao.update(open.copy(exitedAt = at))
        }
    }

    /** Uzavrie prípadnú otvorenú návštevu časom clock.instant(), napr. pri zmene zóny. */
    suspend fun closeOpen(placeId: Long) {
        val open = dao.getOpen(placeId) ?: return
        dao.update(open.copy(exitedAt = clock.instant()))
    }

    /** O2: otvorené návštevy, ktoré začali v deň [date] alebo skôr, uzavrie o FORGOTTEN_VISIT_CLOSE dňa začiatku. */
    suspend fun closeForgotten(date: LocalDate) {
        val zone = clock.zone
        val before = date.plusDays(1).atStartOfDay(zone).toInstant()
        for (visit in dao.getOpenStartedBefore(before)) {
            val startDay = visit.enteredAt.atZone(zone).toLocalDate()
            val closeAt = startDay.atTime(RoutineConfig.FORGOTTEN_VISIT_CLOSE).atZone(zone).toInstant()
            dao.update(visit.copy(exitedAt = maxOf(closeAt, visit.enteredAt)))
        }
    }

    suspend fun isInside(placeId: Long): Boolean = dao.getOpen(placeId) != null

    /** Návštevy začaté v dňoch od [from] po [to] vrátane, najnovšie prvé. */
    fun observeHistory(from: LocalDate, to: LocalDate): Flow<List<VisitWithPlace>> {
        val zone = clock.zone
        return dao.observeWithPlaceBetween(
            from.atStartOfDay(zone).toInstant(),
            to.plusDays(1).atStartOfDay(zone).toInstant(),
        )
    }
}
