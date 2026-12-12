package sk.routinemaker.scheduling

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.annotation.Config
import sk.routinemaker.RoutineConfig
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmSchedulerTest {
    private val zone = ZoneId.of("Europe/Bratislava")
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)

    private fun clockAt(local: LocalDateTime) = Clock.fixed(local.atZone(zone).toInstant(), zone)

    @Test
    fun `K4_3_a daily summary before 21_00 is scheduled for today`() {
        val clock = clockAt(LocalDateTime.of(2026, 10, 22, 20, 55))
        AlarmScheduler(context, clock).scheduleDailySummary()

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()
        assertNotNull(alarm)
        assertEquals(LocalDateTime.of(2026, 10, 22, 21, 0).atZone(zone).toInstant(), Instant.ofEpochMilli(alarm!!.triggerAtMs))
    }

    @Test
    fun `K4_3_a daily summary after 21_00 is scheduled for tomorrow`() {
        val clock = clockAt(LocalDateTime.of(2026, 10, 22, 21, 0))
        AlarmScheduler(context, clock).scheduleDailySummary()

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()
        assertEquals(LocalDateTime.of(2026, 10, 23, 21, 0).atZone(zone).toInstant(), Instant.ofEpochMilli(alarm!!.triggerAtMs))
    }

    @Test
    fun `K5_2_a cancelled reminder is removed`() {
        val clock = clockAt(LocalDateTime.of(2026, 10, 22, 6, 0))
        val scheduler = AlarmScheduler(context, clock)
        scheduler.scheduleReminder(7, LocalDateTime.of(2026, 10, 22, 7, 30).atZone(zone))
        assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())

        scheduler.cancelReminder(7)

        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }

    @Test
    fun `K5_1_a reminders of different places are separate alarms`() {
        val scheduler = AlarmScheduler(context, clockAt(LocalDateTime.of(2026, 10, 22, 6, 0)))
        scheduler.scheduleReminder(1, LocalDateTime.of(2026, 10, 22, 7, 30).atZone(zone))
        scheduler.scheduleReminder(2, LocalDateTime.of(2026, 10, 22, 8, 30).atZone(zone))
        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)

        scheduler.cancelReminder(1)

        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)
    }

    @Test
    fun `K5_1_a reminder is exact and allowed while idle when exact alarms are permitted`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val scheduler = AlarmScheduler(context, clockAt(LocalDateTime.of(2026, 10, 22, 6, 0)))
        val at = LocalDateTime.of(2026, 10, 22, 7, 30).atZone(zone)

        scheduler.scheduleReminder(7, at)

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()!!
        assertEquals(at.toInstant().toEpochMilli(), alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        assertEquals(0L, alarm.windowLengthMs)
    }

    @Test
    fun `K5_1_a reminder uses a 10 minute window when exact alarms are not permitted`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val scheduler = AlarmScheduler(context, clockAt(LocalDateTime.of(2026, 10, 22, 6, 0)))
        val at = LocalDateTime.of(2026, 10, 22, 7, 30).atZone(zone)

        scheduler.scheduleReminder(7, at)

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()!!
        assertEquals(at.toInstant().toEpochMilli(), alarm.triggerAtMs)
        assertEquals(RoutineConfig.ALARM_WINDOW.toMillis(), alarm.windowLengthMs)
        assertFalse(alarm.isAllowWhileIdle)
    }

    @Test
    fun `K4_3_a daily summary is exact when permitted and windowed otherwise`() {
        val scheduler = AlarmScheduler(context, clockAt(LocalDateTime.of(2026, 10, 22, 20, 55)))

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.scheduleDailySummary()
        val exact = shadowOf(alarmManager).peekNextScheduledAlarm()!!
        assertTrue(exact.isAllowWhileIdle)
        assertEquals(0L, exact.windowLengthMs)

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler.scheduleDailySummary()   // ten istý PendingIntent nahradí predchádzajúci alarm
        val windowed = shadowOf(alarmManager).peekNextScheduledAlarm()!!
        assertEquals(RoutineConfig.ALARM_WINDOW.toMillis(), windowed.windowLengthMs)
        assertFalse(windowed.isAllowWhileIdle)
    }
}
