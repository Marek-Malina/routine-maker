package sk.routinemaker.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.routinemaker.RoutineMakerApp
import java.time.Instant

/** Prijíma ENTER / EXIT z Geofencing API a zapisuje návštevy (DESIGN.md 5.6, 6.2). */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Log.w(TAG, "geofencing error ${event.errorCode}")
            return
        }
        val transition = event.geofenceTransition
        if (transition != Geofence.GEOFENCE_TRANSITION_ENTER && transition != Geofence.GEOFENCE_TRANSITION_EXIT) return

        val container = (context.applicationContext as RoutineMakerApp).container
        // 6.2: čas polohy z udalosti, nie čas spracovania. Bez polohy sa použije injektované hodiny.
        val at = event.triggeringLocation?.let { Instant.ofEpochMilli(it.time) } ?: container.clock.instant()
        val placeIds = event.triggeringGeofences.orEmpty().mapNotNull { GeofenceManager.placeIdOf(it.requestId) }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                placeIds.forEach { id ->
                    if (transition == Geofence.GEOFENCE_TRANSITION_ENTER) {
                        container.visitRepository.onEnter(id, at)
                    } else {
                        container.visitRepository.onExit(id, at)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "geofence event handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "GeofenceReceiver"
    }
}
