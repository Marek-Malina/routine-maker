package sk.routinemaker.system

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

data class PermissionStatus(
    val fineLocation: Boolean,
    val backgroundLocation: Boolean,
    val notifications: Boolean,            // na Android < 13 vždy true
    val locationEnabled: Boolean,          // poloha telefónu zapnutá
    val exactAlarms: Boolean,              // AlarmManager.canScheduleExactAlarms(); na Android < 12 vždy true
) {
    val trackingReady: Boolean get() = fineLocation && backgroundLocation && locationEnabled
}

class PermissionChecker(private val context: Context) {
    fun current(): PermissionStatus {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return PermissionStatus(
            fineLocation = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            backgroundLocation = granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                granted(Manifest.permission.POST_NOTIFICATIONS),
            locationEnabled = LocationManagerCompat.isLocationEnabled(locationManager),
            exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
        )
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
