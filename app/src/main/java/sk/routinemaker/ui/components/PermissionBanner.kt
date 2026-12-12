package sk.routinemaker.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import sk.routinemaker.R
import sk.routinemaker.system.PermissionStatus

/**
 * K6.3-a: upozornenie s tlačidlom do príslušných nastavení. Zobrazí sa, ak `!trackingReady`.
 * Ak je poloha v poriadku, ale `!exactAlarms`, ukáže sa banner o presných alarmoch (kapitola 11).
 * Banner o polohe má prednosť, ak chýbajú obe.
 */
@Composable
fun PermissionBanner(status: PermissionStatus, modifier: Modifier = Modifier) {
    if (status.trackingReady && status.exactAlarms) return
    val context = LocalContext.current

    val locationOff = !status.locationEnabled
    val message: Int
    val action: Int
    val intent: () -> Intent
    when {
        !status.trackingReady -> {
            message = if (locationOff) R.string.banner_location_off else R.string.banner_permission_missing
            action = if (locationOff) R.string.banner_open_location_settings else R.string.banner_open_app_settings
            intent = {
                if (locationOff) {
                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                } else {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                }
            }
        }
        else -> {
            message = R.string.banner_exact_alarms
            action = R.string.banner_open_alarm_settings
            intent = {
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.fromParts("package", context.packageName, null),
                )
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                modifier = Modifier.padding(top = 8.dp),
                onClick = { context.startActivity(intent()) },
            ) { Text(stringResource(action)) }
        }
    }
}
