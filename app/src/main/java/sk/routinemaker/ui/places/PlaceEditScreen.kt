package sk.routinemaker.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import sk.routinemaker.R
import sk.routinemaker.RoutineConfig
import sk.routinemaker.domain.ValidationError
import kotlin.math.roundToInt

private const val EDIT_MAP_ZOOM = 15f

@Composable
fun PlaceEditScreen(
    onDone: () -> Unit,
    viewModel: PlaceEditViewModel = viewModel(factory = PlaceEditViewModel.Factory),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val limitReached by viewModel.limitReached.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        if (saved) onDone()
    }

    val placePosition = LatLng(form.latitude, form.longitude)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(form.latitude, form.longitude), EDIT_MAP_ZOOM)
    }
    // Existujúce miesto sa načíta asynchrónne, kamera ho po načítaní vycentruje.
    LaunchedEffect(form.loaded, form.placeId) {
        if (form.loaded) {
            cameraPositionState.position = CameraPosition.fromLatLngZoom(placePosition, EDIT_MAP_ZOOM)
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(
                if (form.placeId == 0L) R.string.place_edit_title_new else R.string.place_edit_title_edit,
            ),
            style = MaterialTheme.typography.titleLarge,
        )

        GoogleMap(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            cameraPositionState = cameraPositionState,
            onMapLongClick = { latLng ->
                viewModel.update(form.copy(latitude = latLng.latitude, longitude = latLng.longitude))
            },
        ) {
            Marker(state = rememberUpdatedMarkerState(position = placePosition))
            // K1.2-b: kruh sa prekreslí okamžite podľa aktuálnej hodnoty polomeru.
            Circle(
                center = placePosition,
                radius = form.radiusMeters.toDouble(),
                fillColor = Color(0x332196F3),
                strokeColor = Color(0xFF2196F3),
                strokeWidth = 3f,
            )
        }
        Text(
            text = stringResource(R.string.place_edit_move_hint),
            style = MaterialTheme.typography.bodySmall,
        )

        OutlinedTextField(
            value = form.name,
            onValueChange = { viewModel.update(form.copy(name = it)) },
            label = { Text(stringResource(R.string.place_edit_name)) },
            singleLine = true,
            isError = ValidationError.NAME_BLANK in errors,
            supportingText = {
                if (ValidationError.NAME_BLANK in errors) {
                    Text(stringResource(R.string.place_edit_error_name))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(stringResource(R.string.place_edit_radius, form.radiusMeters))
        Slider(
            value = form.radiusMeters.toFloat(),
            onValueChange = { viewModel.update(form.copy(radiusMeters = it.roundToInt())) },
            valueRange = RoutineConfig.RADIUS_MIN.toFloat()..RoutineConfig.RADIUS_MAX.toFloat(),
        )
        if (ValidationError.RADIUS_OUT_OF_RANGE in errors) {
            Text(
                text = stringResource(
                    R.string.place_edit_error_radius,
                    RoutineConfig.RADIUS_MIN,
                    RoutineConfig.RADIUS_MAX,
                ),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (limitReached) {
            Text(
                text = stringResource(R.string.place_edit_error_limit, RoutineConfig.MAX_PLACES),
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = viewModel::save, enabled = !saving) {
                Text(stringResource(R.string.place_edit_save))
            }
            OutlinedButton(onClick = onDone) {
                Text(stringResource(R.string.place_edit_back))
            }
            if (form.placeId != 0L) {
                TextButton(onClick = { showDeleteDialog = true }) {
                    Text(
                        text = stringResource(R.string.place_edit_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = { Text(stringResource(R.string.delete_dialog_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.delete_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.delete_dialog_cancel))
                }
            },
        )
    }
}
