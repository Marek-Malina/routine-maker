package sk.routinemaker.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import sk.routinemaker.RoutineConfig
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.location.GeofenceManager
import sk.routinemaker.scheduling.AlarmScheduler
import java.time.Clock

class PlaceLimitReachedException : Exception()

class PlaceRepository(
    private val db: AppDatabase,
    private val geofenceManager: GeofenceManager,
    private val alarmScheduler: AlarmScheduler,
    private val visitRepository: VisitRepository,
    private val clock: Clock,
) {
    private val dao get() = db.placeDao()

    fun observePlaces(): Flow<List<PlaceWithRule>> = dao.observeAll()

    suspend fun getPlace(id: Long): PlaceWithRule? = dao.getById(id)

    suspend fun canAddPlace(): Boolean = dao.count() < RoutineConfig.MAX_PLACES // R14

    /**
     * Nové miesto (place.id == 0) alebo úprava. Place + rule v jednej transakcii,
     * potom registrácia zóny. Ak sa zmenila poloha alebo polomer, najprv
     * visitRepository.closeOpen(placeId). Pri novom mieste nad limitom PlaceLimitReachedException.
     * @return id miesta
     */
    suspend fun savePlace(place: PlaceEntity, rule: RuleEntity): Long {
        if (place.id != 0L) {
            val old = dao.getById(place.id)?.place
            if (old != null && (
                    old.latitude != place.latitude ||
                        old.longitude != place.longitude ||
                        old.radiusMeters != place.radiusMeters
                    )
            ) {
                visitRepository.closeOpen(place.id)
            }
        }
        val saved = db.withTransaction {
            if (place.id == 0L) {
                if (!canAddPlace()) throw PlaceLimitReachedException()
                val created = place.copy(createdAt = clock.instant())
                val id = dao.insertPlace(created)
                dao.upsertRule(rule.copy(placeId = id))
                created.copy(id = id)
            } else {
                dao.updatePlace(place)
                dao.upsertRule(rule.copy(placeId = place.id))
                place
            }
        }
        // Zlyhanie registrácie (chýbajúce povolenie, vypnutá poloha) miesto neruší, chyba sa zaloguje
        // v GeofenceManager. Opätovná registrácia prebehne pri trackingReady (K6.3-b).
        geofenceManager.register(saved)
        return saved.id
    }

    /** Odregistruje zónu, zruší pripomienku, zmaže miesto (kaskáda, R15). */
    suspend fun deletePlace(id: Long) {
        geofenceManager.unregister(id)
        alarmScheduler.cancelReminder(id)
        dao.delete(id)
    }

    /** Odstráni a znova pridá všetky zóny (reštart, udelenie povolenia). */
    suspend fun reRegisterAll(): Result<Unit> =
        geofenceManager.replaceAll(dao.getAll().map { it.place })
}
