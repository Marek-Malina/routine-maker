package sk.routinemaker.domain

import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek

object RuleFormatter {
    private val dayLabels = mapOf(
        DayOfWeek.MONDAY to "Po",
        DayOfWeek.TUESDAY to "Ut",
        DayOfWeek.WEDNESDAY to "St",
        DayOfWeek.THURSDAY to "Št",
        DayOfWeek.FRIDAY to "Pi",
        DayOfWeek.SATURDAY to "So",
        DayOfWeek.SUNDAY to "Ne",
    )

    /**
     * K1.3-a, napr. „pred 8:00 · 45 min · Po, St, Pi“ alebo „3× týždenne“.
     * Čas a dĺžka sa pridávajú iba ak sú nastavené (R4), pri oboch plánoch.
     */
    fun summary(rule: RuleEntity): String {
        val parts = mutableListOf<String>()
        rule.arriveBefore?.let { parts += "pred %d:%02d".format(it.hour, it.minute) }
        rule.minDurationMinutes?.let { parts += "$it min" }
        parts += when (rule.scheduleType) {
            ScheduleType.DAYS -> rule.daysOfWeek.sorted().joinToString(", ") { dayLabels.getValue(it) }
            ScheduleType.WEEKLY_COUNT -> "${rule.timesPerWeek}× týždenne"
        }
        return parts.joinToString(" · ")
    }
}
