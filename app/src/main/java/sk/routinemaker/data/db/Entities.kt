package sk.routinemaker.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import sk.routinemaker.RoutineConfig
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class ScheduleType { DAYS, WEEKLY_COUNT }   // plán A, plán B (R6)

@Entity(tableName = "place")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                              // neprázdny (K1.1-b)
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = RoutineConfig.RADIUS_DEFAULT,   // R13
    val createdAt: Instant,
)

@Entity(
    tableName = "rule",
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
)
data class RuleEntity(
    @PrimaryKey val placeId: Long,
    val arriveBefore: LocalTime?,                  // null = bez času (R4)
    val minDurationMinutes: Int?,                  // null = bez dĺžky (R4)
    val scheduleType: ScheduleType,
    val daysOfWeek: Set<DayOfWeek>,                // plán A, neprázdne
    val timesPerWeek: Int?,                        // plán B, 1 – 7
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = RoutineConfig.REMINDER_DEFAULT_MINUTES,
)

@Entity(
    tableName = "visit",
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("placeId"), Index("enteredAt")],
)
data class VisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: Long,
    val enteredAt: Instant,
    val exitedAt: Instant?,                        // null = prebieha; max. jedna otvorená na miesto
)

@Entity(
    tableName = "daily_result",
    primaryKeys = ["placeId", "date"],
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
)
data class DailyResultEntity(
    val placeId: Long,
    val date: LocalDate,
    val scheduleType: ScheduleType,                // kópia z pravidla v ten deň
    val scheduled: Boolean,                        // plán A: vybraný deň; plán B: vždy false
    val qualified: Boolean,                        // existovala platná návšteva (R5, R7)
    val weeklyTarget: Int?,                        // kópia timesPerWeek (plán B)
)

data class PlaceWithRule(
    @Embedded val place: PlaceEntity,
    @Relation(parentColumn = "id", entityColumn = "placeId") val rule: RuleEntity,
)

data class VisitWithPlace(
    @Embedded val visit: VisitEntity,
    val placeName: String,
)
