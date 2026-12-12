package sk.routinemaker.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface PlaceDao {
    @Transaction @Query("SELECT * FROM place ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PlaceWithRule>>

    @Transaction @Query("SELECT * FROM place ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<PlaceWithRule>

    @Transaction @Query("SELECT * FROM place WHERE id = :id")
    suspend fun getById(id: Long): PlaceWithRule?

    @Query("SELECT COUNT(*) FROM place")
    suspend fun count(): Int

    @Insert suspend fun insertPlace(place: PlaceEntity): Long
    @Update suspend fun updatePlace(place: PlaceEntity)
    @Upsert suspend fun upsertRule(rule: RuleEntity)

    @Query("DELETE FROM place WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface VisitDao {
    @Query("SELECT * FROM visit WHERE placeId = :placeId AND exitedAt IS NULL LIMIT 1")
    suspend fun getOpen(placeId: Long): VisitEntity?

    @Query("SELECT * FROM visit WHERE placeId = :placeId ORDER BY enteredAt DESC LIMIT 1")
    suspend fun getLast(placeId: Long): VisitEntity?

    @Query("SELECT * FROM visit WHERE placeId = :placeId AND enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt")
    suspend fun getForPlaceBetween(placeId: Long, from: Instant, to: Instant): List<VisitEntity>

    @Query("SELECT * FROM visit WHERE enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt")
    fun observeBetween(from: Instant, to: Instant): Flow<List<VisitEntity>>

    @Query("""SELECT visit.*, place.name AS placeName FROM visit
              JOIN place ON place.id = visit.placeId
              WHERE enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt DESC""")
    fun observeWithPlaceBetween(from: Instant, to: Instant): Flow<List<VisitWithPlace>>

    @Query("SELECT * FROM visit WHERE exitedAt IS NULL AND enteredAt < :before")
    suspend fun getOpenStartedBefore(before: Instant): List<VisitEntity>

    @Insert suspend fun insert(visit: VisitEntity): Long
    @Update suspend fun update(visit: VisitEntity)
    @Delete suspend fun delete(visit: VisitEntity)
}

@Dao
interface DailyResultDao {
    @Upsert suspend fun upsertAll(results: List<DailyResultEntity>)

    @Query("SELECT * FROM daily_result WHERE date >= :from AND date <= :to")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<DailyResultEntity>>

    @Query("SELECT * FROM daily_result WHERE date >= :from AND date <= :to")
    suspend fun getBetween(from: LocalDate, to: LocalDate): List<DailyResultEntity>
}
