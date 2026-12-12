package sk.routinemaker.domain

import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.db.VisitEntity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class DayStatus { FULFILLED, PENDING, MISSED, NOT_SCHEDULED }   // R8

data class DayEvaluation(val status: DayStatus, val qualified: Boolean)

object RuleEvaluator {
    /** R5. Príchod presne v čase arriveBefore sa ráta ako včas. Dĺžka prebiehajúcej návštevy = now − enteredAt. */
    fun isQualifying(rule: RuleEntity, visit: VisitEntity, now: Instant, zone: ZoneId): Boolean =
        arrivedInTime(rule, visit, zone) && longEnough(rule, visit, now)

    /**
     * R3 – R8, algoritmus v kapitole 7.
     * [visitsThatDay] = návštevy miesta, ktoré začali v deň [date].
     */
    fun evaluate(
        rule: RuleEntity,
        date: LocalDate,
        visitsThatDay: List<VisitEntity>,
        now: Instant,
        zone: ZoneId,
    ): DayEvaluation {
        // R7: stačí existencia jednej platnej návštevy.
        val qualified = visitsThatDay.any { isQualifying(rule, it, now, zone) }

        if (rule.scheduleType == ScheduleType.WEEKLY_COUNT) {
            return DayEvaluation(if (qualified) DayStatus.FULFILLED else DayStatus.NOT_SCHEDULED, qualified)
        }
        if (date.dayOfWeek !in rule.daysOfWeek) return DayEvaluation(DayStatus.NOT_SCHEDULED, qualified)
        if (qualified) return DayEvaluation(DayStatus.FULFILLED, true)

        val catchingUp = visitsThatDay.any {
            it.exitedAt == null && arrivedInTime(rule, it, zone)
        }
        val arriveBefore = rule.arriveBefore
        val stillPossible = if (arriveBefore != null) {
            now.isBefore(date.atTime(arriveBefore).atZone(zone).toInstant())
        } else {
            now.isBefore(date.plusDays(1).atStartOfDay(zone).toInstant())
        }
        val status = if (catchingUp || stillPossible) DayStatus.PENDING else DayStatus.MISSED
        return DayEvaluation(status, false)
    }

    private fun arrivedInTime(rule: RuleEntity, visit: VisitEntity, zone: ZoneId): Boolean {
        val limit = rule.arriveBefore ?: return true
        return !visit.enteredAt.atZone(zone).toLocalTime().isAfter(limit)
    }

    private fun longEnough(rule: RuleEntity, visit: VisitEntity, now: Instant): Boolean {
        val minutes = rule.minDurationMinutes ?: return true
        val end = visit.exitedAt ?: now
        return Duration.between(visit.enteredAt, end) >= Duration.ofMinutes(minutes.toLong())
    }
}
