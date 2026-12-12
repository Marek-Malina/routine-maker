package sk.routinemaker.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.db.DailyResultEntity
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.db.VisitEntity
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.domain.DayEvaluation
import sk.routinemaker.domain.DayStatus
import sk.routinemaker.domain.RuleEvaluator
import sk.routinemaker.domain.WeekCalculator
import sk.routinemaker.domain.WeekSummary
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

data class TodayItem(
    val place: PlaceEntity,
    val rule: RuleEntity,
    val evaluation: DayEvaluation,
    val qualifiedDaysThisWeek: Int,        // pre plán B „2 / 3“
    val isInside: Boolean,                 // „práve tu“
)

class SummaryRepository(
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    // Konštruktor podľa DESIGN.md 5.4 neobsahuje VisitRepository, preto si ho (bezstavový) vytvára sám.
    private val visitRepository = VisitRepository(db.visitDao(), clock)

    private fun today(): LocalDate = clock.instant().atZone(clock.zone).toLocalDate()

    private fun startOf(date: LocalDate): Instant = date.atStartOfDay(clock.zone).toInstant()

    /** 4.1. Počíta sa naživo a prepočítava sa aj každú minútu (ticker), lebo stav závisí od času. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeToday(): Flow<List<TodayItem>> =
        ticker().map { today() }.distinctUntilChanged().flatMapLatest { date ->
            combine(
                db.placeDao().observeAll(),
                db.visitDao().observeBetween(startOf(date), startOf(date.plusDays(1))),
                ticker(),
            ) { places, visits, _ -> computeToday(date, places, visits) }
        }

    suspend fun getToday(): List<TodayItem> {
        val date = today()
        val visits = db.visitDao().observeBetween(startOf(date), startOf(date.plusDays(1))).first()
        return computeToday(date, db.placeDao().getAll(), visits)
    }

    /** 4.2. Uzavreté dni z daily_result + dnešok naživo, cez WeekCalculator. */
    fun observeWeek(weekStart: LocalDate): Flow<WeekSummary> =
        combine(
            db.placeDao().observeAll(),
            db.dailyResultDao().observeBetween(weekStart, weekStart.plusDays(WEEK_LAST_OFFSET)),
            observeToday(),
        ) { places, results, todayItems ->
            WeekCalculator.summarize(
                weekStart = weekStart,
                today = today(),
                places = places,
                results = results,
                todayStatuses = todayItems.associate { it.place.id to it.evaluation.status },
                zone = clock.zone,
            )
        }

    /** Platné dni miesta v týždni dňa [date] vrátane dneška. */
    suspend fun qualifiedDaysThisWeek(placeId: Long, date: LocalDate): Int {
        val item = db.placeDao().getById(placeId) ?: return 0
        val visits = db.visitDao().getForPlaceBetween(placeId, startOf(date), startOf(date.plusDays(1)))
        return qualifiedDays(item, date, visits)
    }

    /** Kapitola 6.4: uzavrie všetky dni od lastFinalizedDate + 1 po [date] vrátane. Idempotentné. */
    suspend fun finalizeUpTo(date: LocalDate) {
        val zone = clock.zone
        val places = db.placeDao().getAll()
        val from = settings.getLastFinalizedDate()?.plusDays(1)
            ?: places.minOfOrNull { it.place.createdAt.atZone(zone).toLocalDate() }
            ?: return

        var day = from
        while (!day.isAfter(date)) {
            visitRepository.closeForgotten(day)                       // O2
            val dayEnd = startOf(day.plusDays(1))
            val results = places
                .filter { !it.place.createdAt.atZone(zone).toLocalDate().isAfter(day) }
                .map { item ->
                    val visits = db.visitDao().getForPlaceBetween(item.place.id, startOf(day), dayEnd)
                    // Deň je uzavretý, vyhodnocuje sa preto k jeho koncu.
                    val evaluation = RuleEvaluator.evaluate(item.rule, day, visits, dayEnd, zone)
                    DailyResultEntity(
                        placeId = item.place.id,
                        date = day,
                        scheduleType = item.rule.scheduleType,
                        scheduled = item.rule.scheduleType == ScheduleType.DAYS &&
                            evaluation.status != DayStatus.NOT_SCHEDULED,
                        qualified = evaluation.qualified,
                        weeklyTarget = if (item.rule.scheduleType == ScheduleType.WEEKLY_COUNT) {
                            item.rule.timesPerWeek
                        } else {
                            null
                        },
                    )
                }
            db.dailyResultDao().upsertAll(results)
            settings.setLastFinalizedDate(day)
            day = day.plusDays(1)
        }
    }

    private suspend fun computeToday(
        date: LocalDate,
        places: List<PlaceWithRule>,
        visits: List<VisitEntity>,
    ): List<TodayItem> {
        val now = clock.instant()
        return places.map { item ->
            val placeVisits = visits.filter { it.placeId == item.place.id }
            TodayItem(
                place = item.place,
                rule = item.rule,
                evaluation = RuleEvaluator.evaluate(item.rule, date, placeVisits, now, clock.zone),
                qualifiedDaysThisWeek = qualifiedDays(item, date, placeVisits),
                isInside = placeVisits.any { it.exitedAt == null },
            )
        }
    }

    /** Uzavreté dni týždňa z DB + deň [date] vyhodnotený naživo. */
    private suspend fun qualifiedDays(item: PlaceWithRule, date: LocalDate, visitsThatDay: List<VisitEntity>): Int {
        val weekStart = WeekCalculator.weekStartOf(date)
        val closed = if (date.isAfter(weekStart)) {
            db.dailyResultDao().getBetween(weekStart, date.minusDays(1))
                .count { it.placeId == item.place.id && it.qualified }
        } else {
            0
        }
        val live = RuleEvaluator.evaluate(item.rule, date, visitsThatDay, clock.instant(), clock.zone)
        return closed + if (live.qualified) 1 else 0
    }

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MILLIS)
        }
    }

    private companion object {
        const val TICK_MILLIS = 60_000L
        const val WEEK_LAST_OFFSET = 6L
    }
}
