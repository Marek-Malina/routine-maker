package sk.routinemaker

import java.time.Duration
import java.time.LocalTime

object RoutineConfig {
    val MIN_VISIT: Duration = Duration.ofMinutes(5)              // R1
    val MERGE_WINDOW: Duration = Duration.ofMinutes(10)          // R2
    const val RADIUS_MIN = 100                                   // R13
    const val RADIUS_MAX = 500
    const val RADIUS_DEFAULT = 150
    const val MAX_PLACES = 100                                   // R14
    const val MIN_DURATION_MIN = 5                               // K2.2-a
    const val MIN_DURATION_MAX = 600
    const val TIMES_PER_WEEK_MIN = 1                             // K2.3-a
    const val TIMES_PER_WEEK_MAX = 7
    const val REMINDER_MIN_MINUTES = 5                           // R11
    const val REMINDER_MAX_MINUTES = 120
    const val REMINDER_DEFAULT_MINUTES = 30
    val DAILY_SUMMARY_TIME: LocalTime = LocalTime.of(21, 0)      // R12
    val ALARM_WINDOW: Duration = Duration.ofMinutes(10)          // 6.5, náhrada bez presných alarmov
    val FORGOTTEN_VISIT_CLOSE: LocalTime = LocalTime.of(23, 59)  // O2
}
