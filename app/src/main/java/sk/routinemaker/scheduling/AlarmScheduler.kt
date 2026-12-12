package sk.routinemaker.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import sk.routinemaker.RoutineConfig
import java.time.Clock
import java.time.ZonedDateTime

class AlarmScheduler(private val context: Context, private val clock: Clock) {
    private val alarmManager: AlarmManager get() = context.getSystemService(AlarmManager::class.java)

    /** Kapitola 6.5: presný alarm, ak je povolený, inak okno ALARM_WINDOW. requestCode = placeId. */
    fun scheduleReminder(placeId: Long, at: ZonedDateTime) {
        set(at, reminderIntent(placeId))
    }

    fun cancelReminder(placeId: Long) {
        val pending = reminderIntent(placeId)
        alarmManager.cancel(pending)
        pending.cancel()
    }

    /** Najbližšie DAILY_SUMMARY_TIME (R12). */
    fun scheduleDailySummary() {
        val at = nextSummaryTime(clock.instant().atZone(clock.zone))
        set(at, summaryIntent())
    }

    /** Kapitola 6.5: `setAndAllowWhileIdle` sa zámerne nepoužíva (okno až 1 hodina). */
    private fun set(at: ZonedDateTime, pending: PendingIntent) {
        val millis = at.toInstant().toEpochMilli()
        // Na Android < 12 povolenie neexistuje, presné alarmy sú vždy dostupné.
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (exact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, millis, RoutineConfig.ALARM_WINDOW.toMillis(), pending)
        }
    }

    private fun reminderIntent(placeId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_REMINDER)
            .putExtra(EXTRA_PLACE_ID, placeId)
        return PendingIntent.getBroadcast(context, placeId.toInt(), intent, FLAGS)
    }

    private fun summaryIntent(): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION_DAILY_SUMMARY)
        return PendingIntent.getBroadcast(context, SUMMARY_REQUEST_CODE, intent, FLAGS)
    }

    companion object {
        const val ACTION_REMINDER = "sk.routinemaker.action.REMINDER"
        const val ACTION_DAILY_SUMMARY = "sk.routinemaker.action.DAILY_SUMMARY"
        const val EXTRA_PLACE_ID = "placeId"

        // Ids miest sa generujú od 1, 0 je pre zhrnutie voľné.
        private const val SUMMARY_REQUEST_CODE = 0
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        /** Najbližší DAILY_SUMMARY_TIME, ktorý je striktne po [now]. */
        fun nextSummaryTime(now: ZonedDateTime): ZonedDateTime {
            val today = now.toLocalDate().atTime(RoutineConfig.DAILY_SUMMARY_TIME).atZone(now.zone)
            return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1)
                .atTime(RoutineConfig.DAILY_SUMMARY_TIME).atZone(now.zone)
        }
    }
}
