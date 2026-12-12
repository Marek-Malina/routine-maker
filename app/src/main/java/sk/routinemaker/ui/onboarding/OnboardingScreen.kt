package sk.routinemaker.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import sk.routinemaker.R

private data class StepTexts(
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val action: Int?,
)

private val steps = listOf(
    StepTexts(R.string.onboarding_intro_title, R.string.onboarding_intro_body, null),
    StepTexts(R.string.onboarding_location_title, R.string.onboarding_location_body, R.string.onboarding_location_action),
    StepTexts(R.string.onboarding_background_title, R.string.onboarding_background_body, R.string.onboarding_background_action),
    StepTexts(R.string.onboarding_notifications_title, R.string.onboarding_notifications_body, R.string.onboarding_notifications_action),
)

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory),
) {
    val context = LocalContext.current
    val step by viewModel.step.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()

    // Po návrate z nastavení sa stav povolení načíta znova.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.refreshPermissions() }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshPermissions() }

    val texts = steps[step]
    val granted = when (step) {
        1 -> permissions.fineLocation
        2 -> permissions.backgroundLocation
        3 -> permissions.notifications
        else -> false
    }
    val isLast = step == OnboardingViewModel.LAST_STEP

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_step_counter, step + 1, steps.size),
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(texts.title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(texts.body), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(32.dp))

        if (texts.action != null) {
            if (granted) {
                Text(
                    stringResource(R.string.onboarding_granted),
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        when (step) {
                            1 -> locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                            // Android 11+: „Povoliť vždy“ sa dá udeliť iba v nastaveniach.
                            2 -> context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                            3 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                ) { Text(stringResource(texts.action)) }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (isLast) {
            if (texts.action != null && !granted) {
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = viewModel::finish) {
                    Text(stringResource(R.string.onboarding_skip_finish))
                }
            } else {
                Button(modifier = Modifier.fillMaxWidth(), onClick = viewModel::finish) {
                    Text(stringResource(R.string.onboarding_finish))
                }
            }
        } else if (texts.action != null && !granted) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = viewModel::next) {
                Text(stringResource(R.string.onboarding_skip))
            }
        } else {
            Button(modifier = Modifier.fillMaxWidth(), onClick = viewModel::next) {
                Text(stringResource(R.string.onboarding_next))
            }
        }
    }
}
