package sk.routinemaker.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.db.RuleEntity
import java.time.Clock

class PlaceLimitReachedException : Exception()

/**
 * Krok 2: bez GeofenceManager, AlarmScheduler a VisitRepository (doplnia sa v krokoch 5 a 7),
 * preto konštruktor zatiaľ prijíma iba [db] a [clock].
 */
class PlaceRepository(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private val dao get() = db.placeDao()

    fun observePlaces(): Flow<List<PlaceWithRule>> = dao.observeAll()

    suspend fun getPlace(id: Long): PlaceWithRule? = dao.getById(id)

    suspend fun canAddPlace(): Boolean = dao.count() < RoutineConfig.MAX_PLACES // R14

    /**
     * Nové miesto (place.id == 0) alebo úprava. Place + rule v jednej transakcii.
     * Pri novom mieste nad limitom PlaceLimitReachedException.
     * @return id miesta
     */
    suspend fun savePlace(place: PlaceEntity, rule: RuleEntity): Long = db.withTransaction {
        if (place.id == 0L) {
            if (!canAddPlace()) throw PlaceLimitReachedException()
            val id = dao.insertPlace(place.copy(createdAt = clock.instant()))
            dao.upsertRule(rule.copy(placeId = id))
            id
        } else {
            dao.updatePlace(place)
            dao.upsertRule(rule.copy(placeId = place.id))
            place.id
        }
    }

    /** Zmaže miesto (kaskáda, R15). */
    suspend fun deletePlace(id: Long) {
        dao.delete(id)
    }
}
