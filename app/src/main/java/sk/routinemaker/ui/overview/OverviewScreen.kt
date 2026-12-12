package sk.routinemaker.ui.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import sk.routinemaker.R
import sk.routinemaker.ui.components.PermissionBanner

@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel = viewModel(factory = OverviewViewModel.Factory),
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()

    // K6.3-a: po návrate z nastavení sa stav povolení načíta znova.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }

    Column(modifier = Modifier.fillMaxSize()) {
        PermissionBanner(permissions, modifier = Modifier.padding(16.dp))
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.screen_overview))
        }
    }
}
