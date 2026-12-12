package sk.routinemaker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import sk.routinemaker.MainActivity
import sk.routinemaker.R
import sk.routinemaker.data.db.PlaceEntity
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class NotificationHelper(private val context: Context) {
    private val manager: NotificationManager get() = context.getSystemService(NotificationManager::class.java)

    /** Kanály „reminders“ (vysoká dôležitosť) a „summaries“ (predvolená). Volá `RoutineMakerApp`. */
    fun createChannels() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.notif_channel_reminders),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SUMMARIES,
                context.getString(R.string.notif_channel_summaries),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    /** ID notifikácie = placeId, nová pripomienka pre to isté miesto nahradí starú. Kliknutie otvorí detail miesta. */
    fun showReminder(place: PlaceEntity, arriveBefore: LocalTime) {
        val text = context.getString(R.string.notif_reminder_text, TIME_FORMAT.format(arriveBefore))
        val open = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_PLACE)
            .putExtra(EXTRA_PLACE_ID, place.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val content = PendingIntent.getActivity(context, place.id.toInt(), open, FLAGS)
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(place.name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(content)
            .build()
        manager.notify(place.id.toInt(), notification)
    }

    /** Pevné ID 0. Kliknutie otvorí obrazovku Dnes. */
    fun showDailySummary(fulfilled: Int, total: Int) {
        val open = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_TODAY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val content = PendingIntent.getActivity(context, SUMMARY_ID, open, FLAGS)
        val text = if (total == 0) {
            context.getString(R.string.notif_summary_none)
        } else {
            context.getString(R.string.notif_summary_text, fulfilled, total)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_SUMMARIES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_summary_title))
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(content)
            .build()
        manager.notify(SUMMARY_ID, notification)
    }

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_SUMMARIES = "summaries"
        const val ACTION_OPEN_PLACE = "sk.routinemaker.action.OPEN_PLACE"
        const val ACTION_OPEN_TODAY = "sk.routinemaker.action.OPEN_TODAY"
        const val EXTRA_PLACE_ID = "placeId"

        private const val SUMMARY_ID = 0
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private val TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("H:mm", Locale.forLanguageTag("sk-SK"))
    }
}
