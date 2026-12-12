package sk.routinemaker.domain

import sk.routinemaker.data.db.DailyResultEntity
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class PlaceWeek(
    val placeId: Long,
    val placeName: String,
    val days: Map<LocalDate, DayStatus>,   // Po – Ne, pre bodky v UI
    val fulfilled: Int,
    val required: Int,
) {
    val percent: Int? get() = if (required == 0) null else (fulfilled * 100.0 / required).roundToInt()
}

data class WeekSummary(
    val weekStart: LocalDate,
    val places: List<PlaceWeek>,
    val totalPercent: Int?,                // null, ak nič nie je požadované
)

object WeekCalculator {
    /** Pondelok týždňa, do ktorého patrí [date]. */
    fun weekStartOf(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    /**
     * R9. [results] obsahuje uzavreté dni z DB, dnešok sa berie z [todayStatuses]
     * (dnešné stavy počítané naživo; pre plán A sa dnešok ráta iba ak je rozhodnutý).
     */
    fun summarize(
        weekStart: LocalDate,
        today: LocalDate,
        places: List<PlaceWithRule>,
        results: List<DailyResultEntity>,
        todayStatuses: Map<Long, DayStatus>,
        zone: ZoneId,
    ): WeekSummary {
        val weekPlaces = places.map { summarizePlace(weekStart, today, it, results, todayStatuses, zone) }
        val required = weekPlaces.sumOf { it.required }
        val fulfilled = weekPlaces.sumOf { it.fulfilled }
        val total = if (required == 0) null else (fulfilled * 100.0 / required).roundToInt()
        return WeekSummary(weekStart, weekPlaces, total)
    }

    private fun summarizePlace(
        weekStart: LocalDate,
        today: LocalDate,
        item: PlaceWithRule,
        results: List<DailyResultEntity>,
        todayStatuses: Map<Long, DayStatus>,
        zone: ZoneId,
    ): PlaceWeek {
        val place = item.place
        val rule = item.rule
        val created = place.createdAt.atZone(zone).toLocalDate()
        val stored = results.filter { it.placeId == place.id }.associateBy { it.date }

        val days = LinkedHashMap<LocalDate, DayStatus>()
        var plannedRequired = 0      // plán A
        var plannedFulfilled = 0
        var weeklyQualified = 0      // plán B
        var weeklyTarget: Int? = null

        for (i in 0 until DAYS_IN_WEEK) {
            val date = weekStart.plusDays(i.toLong())
            when {
                date < created -> days[date] = DayStatus.NOT_SCHEDULED   // R9: pred vytvorením sa nerátá
                date > today -> days[date] =
                    if (rule.scheduleType == ScheduleType.DAYS && date.dayOfWeek in rule.daysOfWeek) {
                        DayStatus.PENDING
                    } else {
                        DayStatus.NOT_SCHEDULED
                    }
                date == today -> {
                    val status = todayStatuses[place.id] ?: DayStatus.PENDING
                    days[date] = status
                    if (rule.scheduleType == ScheduleType.DAYS) {
                        if (status == DayStatus.FULFILLED || status == DayStatus.MISSED) plannedRequired++
                        if (status == DayStatus.FULFILLED) plannedFulfilled++
                    } else {
                        if (status == DayStatus.FULFILLED) weeklyQualified++
                        weeklyTarget = rule.timesPerWeek
                    }
                }
                else -> {
                    val result = stored[date]
                    if (result == null) {
                        days[date] = DayStatus.NOT_SCHEDULED
                    } else if (result.scheduleType == ScheduleType.DAYS) {
                        days[date] = when {
                            !result.scheduled -> DayStatus.NOT_SCHEDULED
                            result.qualified -> DayStatus.FULFILLED
                            else -> DayStatus.MISSED
                        }
                        if (result.scheduled) {
                            plannedRequired++
                            if (result.qualified) plannedFulfilled++
                        }
                    } else {
                        days[date] = if (result.qualified) DayStatus.FULFILLED else DayStatus.NOT_SCHEDULED
                        if (result.qualified) weeklyQualified++
                        weeklyTarget = result.weeklyTarget ?: weeklyTarget
                    }
                }
            }
        }

        var required = plannedRequired
        var fulfilled = plannedFulfilled
        val target = weeklyTarget
        if (target != null) {
            required += target
            fulfilled += minOf(weeklyQualified, target)
        }
        return PlaceWeek(place.id, place.name, days, fulfilled, required)
    }

    private const val DAYS_IN_WEEK = 7
}
