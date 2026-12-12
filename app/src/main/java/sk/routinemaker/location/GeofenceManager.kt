package sk.routinemaker.location

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import sk.routinemaker.data.db.PlaceEntity
import kotlin.coroutines.resume

class GeofenceManager(private val context: Context) {
    private val client by lazy { LocationServices.getGeofencingClient(context) }

    private val pendingIntent: PendingIntent by lazy {
        val intent = Intent(context, GeofenceReceiver::class.java)
        // Systém do intentu dopĺňa extra s udalosťou, preto FLAG_MUTABLE.
        PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    /** ENTER | EXIT, initialTrigger ENTER, NEVER_EXPIRE. */
    @SuppressLint("MissingPermission")
    suspend fun register(place: PlaceEntity): Result<Unit> = runCatching {
        addAll(listOf(place))
    }.onFailure { Log.w(TAG, "register failed for place ${place.id}", it) }

    suspend fun unregister(placeId: Long) {
        runCatching { client.removeGeofences(listOf(requestId(placeId))).await() }
            .onFailure { Log.w(TAG, "unregister failed for place $placeId", it) }
    }

    @SuppressLint("MissingPermission")
    suspend fun replaceAll(places: List<PlaceEntity>): Result<Unit> = runCatching {
        client.removeGeofences(pendingIntent).await()
        if (places.isNotEmpty()) addAll(places)
    }.onFailure { Log.w(TAG, "replaceAll failed", it) }

    @SuppressLint("MissingPermission")
    private suspend fun addAll(places: List<PlaceEntity>) {
        val geofences = places.map { place ->
            Geofence.Builder()
                .setRequestId(requestId(place.id))
                .setCircularRegion(place.latitude, place.longitude, place.radiusMeters.toFloat())
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()
        }
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofences(geofences)
            .build()
        client.addGeofences(request, pendingIntent).await()
    }

    companion object {
        private const val TAG = "GeofenceManager"
        private const val PREFIX = "place-"

        fun requestId(placeId: Long): String = "$PREFIX$placeId"

        fun placeIdOf(requestId: String): Long? =
            if (requestId.startsWith(PREFIX)) requestId.removePrefix(PREFIX).toLongOrNull() else null
    }
}

/** Čakanie na [Task] bez ďalšej závislosti (kotlinx-coroutines-play-services nie je v kapitole 14). */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            cont.resume(task.result)
        } else {
            cont.resumeWith(Result.failure(task.exception ?: IllegalStateException("Task failed")))
        }
    }
}
