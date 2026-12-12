package sk.routinemaker.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.domain.DayStatus
import sk.routinemaker.domain.ReminderPolicy

/** Kapitola 5.6, 6.5, 6.6: pripomienka (s opätovnou kontrolou) a denné zhrnutie. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != AlarmScheduler.ACTION_REMINDER && action != AlarmScheduler.ACTION_DAILY_SUMMARY) return
        // SettingsStore je v aplikácii iba jeden, preto sa všetko berie z kontajnera.
        val container = (context.applicationContext as RoutineMakerApp).container
        val placeId = intent.getLongExtra(AlarmScheduler.EXTRA_PLACE_ID, -1L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (action == AlarmScheduler.ACTION_REMINDER) {
                    showReminder(container, placeId)
                } else {
                    // Najprv ďalší alarm, aby reťaz zhrnutí nezávisela od úspechu zobrazenia.
                    container.alarmScheduler.scheduleDailySummary()
                    showSummary(container)
                }
            } catch (e: Exception) {
                Log.w(TAG, "alarm handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun showReminder(container: sk.routinemaker.AppContainer, placeId: Long) {
        val today = container.clock.instant().atZone(container.clock.zone).toLocalDate()
        val item = container.summaryRepository.getToday().firstOrNull { it.place.id == placeId } ?: return
        val arriveBefore = item.rule.arriveBefore ?: return
        // Otvorená návšteva z minulého dňa nie je v TodayItem, preto sa pýtame aj priamo.
        val inside = item.isInside || container.visitRepository.isInside(placeId)
        if (ReminderPolicy.shouldNotify(item.rule, today, item.qualifiedDaysThisWeek, item.evaluation, inside)) {
            container.notificationHelper.showReminder(item.place, arriveBefore)
        }
    }

    private suspend fun showSummary(container: sk.routinemaker.AppContainer) {
        val items = container.summaryRepository.getToday()
        val total = items.count { it.evaluation.status != DayStatus.NOT_SCHEDULED }
        val fulfilled = items.count { it.evaluation.status == DayStatus.FULFILLED }
        // R12: bez miest sa nezobrazí nič; pri total == 0 helper ukáže „Dnes nič naplánované“.
        if (items.isNotEmpty()) container.notificationHelper.showDailySummary(fulfilled, total)
    }

    private companion object {
        const val TAG = "AlarmReceiver"
    }
}
