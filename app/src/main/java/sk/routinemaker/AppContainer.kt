package sk.routinemaker

import android.content.Context
import androidx.room.Room
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.data.repository.PlaceRepository
import sk.routinemaker.data.repository.SummaryRepository
import sk.routinemaker.data.repository.VisitRepository
import sk.routinemaker.location.GeofenceManager
import sk.routinemaker.notifications.NotificationHelper
import sk.routinemaker.scheduling.AlarmScheduler
import sk.routinemaker.scheduling.ScheduleCoordinator
import sk.routinemaker.system.PermissionChecker
import java.time.Clock

/** Manuálna dependency injection (DESIGN.md, kapitola 2). */
class AppContainer(context: Context) {
    val clock: Clock = Clock.systemDefaultZone()

    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "routinemaker.db",
    ).build()

    val geofenceManager = GeofenceManager(context.applicationContext)
    val alarmScheduler = AlarmScheduler(context.applicationContext, clock)
    val notificationHelper = NotificationHelper(context.applicationContext)
    val visitRepository = VisitRepository(database.visitDao(), clock)
    val placeRepository = PlaceRepository(database, geofenceManager, alarmScheduler, visitRepository, clock)

    val settings = SettingsStore(context)
    val summaryRepository = SummaryRepository(database, visitRepository, settings, clock)
    val scheduleCoordinator = ScheduleCoordinator(placeRepository, summaryRepository, alarmScheduler, settings, clock)
    val permissionChecker = PermissionChecker(context.applicationContext)
}
