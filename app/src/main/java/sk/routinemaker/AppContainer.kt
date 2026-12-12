package sk.routinemaker

import android.content.Context
import androidx.room.Room
import sk.routinemaker.data.db.AppDatabase
import sk.routinemaker.data.repository.PlaceRepository
import java.time.Clock

/** Manuálna dependency injection (DESIGN.md, kapitola 2). */
class AppContainer(context: Context) {
    val clock: Clock = Clock.systemDefaultZone()

    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "routinemaker.db",
    ).build()

    val placeRepository = PlaceRepository(database, clock)
}
