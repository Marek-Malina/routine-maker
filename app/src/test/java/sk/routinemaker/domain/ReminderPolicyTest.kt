package sk.routinemaker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class ReminderPolicyTest {
    private val monday = LocalDate.of(2026, 10, 19)
    private val tuesday = monday.plusDays(1)

    private val gym = RuleEntity(
        placeId = 1,
        arriveBefore = LocalTime.of(8, 0),
        minDurationMinutes = null,
        scheduleType = ScheduleType.DAYS,
        daysOfWeek = setOf(DayOfWeek.MONDAY),
        timesPerWeek = null,
        reminderEnabled = true,
        reminderMinutesBefore = 30,
    )
    private val weekly = gym.copy(scheduleType = ScheduleType.WEEKLY_COUNT, daysOfWeek = emptySet(), timesPerWeek = 3)

    private val pending = DayEvaluation(DayStatus.PENDING, qualified = false)
    private val fulfilled = DayEvaluation(DayStatus.FULFILLED, qualified = true)

    @Test
    fun `K5_1_a reminder time is arrive before minus reminder minutes`() {
        assertEquals(LocalTime.of(7, 30), ReminderPolicy.reminderTime(gym, monday, 0))
        assertEquals(LocalTime.of(7, 55), ReminderPolicy.reminderTime(gym.copy(reminderMinutesBefore = 5), monday, 0))
    }

    @Test
    fun `K5_1_b no notification when user is already inside`() {
        assertTrue(ReminderPolicy.shouldNotify(gym, monday, 0, pending, isInside = false))
        assertFalse(ReminderPolicy.shouldNotify(gym, monday, 0, pending, isInside = true))
    }

    @Test
    fun `K5_1_b no notification when today already has a qualifying visit`() {
        assertFalse(ReminderPolicy.shouldNotify(gym, monday, 1, fulfilled, isInside = false))
    }

    @Test
    fun `K5_1_c plan A on a day that is not selected has no reminder`() {
        assertNull(ReminderPolicy.reminderTime(gym, tuesday, 0))
        val notScheduled = DayEvaluation(DayStatus.NOT_SCHEDULED, qualified = false)
        assertFalse(ReminderPolicy.shouldNotify(gym, tuesday, 0, notScheduled, isInside = false))
    }

    @Test
    fun `K5_1_c plan B with fulfilled weekly goal has no reminder`() {
        assertNull(ReminderPolicy.reminderTime(weekly, tuesday, 3))
        assertNull(ReminderPolicy.reminderTime(weekly, tuesday, 4))
        assertEquals(LocalTime.of(7, 30), ReminderPolicy.reminderTime(weekly, tuesday, 2))
    }

    @Test
    fun `K5_1_c plan B with goal not yet reached notifies on any day`() {
        val notScheduled = DayEvaluation(DayStatus.NOT_SCHEDULED, qualified = false)
        assertTrue(ReminderPolicy.shouldNotify(weekly, tuesday, 2, notScheduled, isInside = false))
    }

    @Test
    fun `K5_1_c rule without arrival time has no reminder`() {
        assertNull(ReminderPolicy.reminderTime(gym.copy(arriveBefore = null), monday, 0))
    }

    @Test
    fun `K5_1_c no notification after the arrival time has passed`() {
        val missed = DayEvaluation(DayStatus.MISSED, qualified = false)
        assertFalse(ReminderPolicy.shouldNotify(gym, monday, 0, missed, isInside = false))
    }

    @Test
    fun `K5_2_a disabled reminder never fires`() {
        val off = gym.copy(reminderEnabled = false)
        assertNull(ReminderPolicy.reminderTime(off, monday, 0))
        assertFalse(ReminderPolicy.shouldNotify(off, monday, 0, pending, isInside = false))
    }

    @Test
    fun `K5_2_a disabled reminder with out of range minutes does not misbehave`() {
        for (minutes in listOf(0, -10, 1000, Int.MAX_VALUE, Int.MIN_VALUE)) {
            val off = gym.copy(reminderEnabled = false, reminderMinutesBefore = minutes)
            assertNull(ReminderPolicy.reminderTime(off, monday, 0))
            assertFalse(ReminderPolicy.shouldNotify(off, monday, 0, pending, isInside = false))
        }
    }

    @Test
    fun `K5_2_a changed minutes shift the reminder time`() {
        assertEquals(LocalTime.of(6, 0), ReminderPolicy.reminderTime(gym.copy(reminderMinutesBefore = 120), monday, 0))
    }

    @Test
    fun `K5_2_a enabled reminder with out of range minutes is ignored`() {
        assertNull(ReminderPolicy.reminderTime(gym.copy(reminderMinutesBefore = 0), monday, 0))
        assertNull(ReminderPolicy.reminderTime(gym.copy(reminderMinutesBefore = 121), monday, 0))
    }

    @Test
    fun `K5_1_a reminder that would fall before midnight is skipped`() {
        val early = gym.copy(arriveBefore = LocalTime.of(0, 20), reminderMinutesBefore = 30)
        assertNull(ReminderPolicy.reminderTime(early, monday, 0))
        val exact = gym.copy(arriveBefore = LocalTime.of(0, 30), reminderMinutesBefore = 30)
        assertEquals(LocalTime.MIDNIGHT, ReminderPolicy.reminderTime(exact, monday, 0))
    }
}
