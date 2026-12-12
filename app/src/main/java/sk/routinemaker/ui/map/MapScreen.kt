package sk.routinemaker.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.launch
import sk.routinemaker.R
import sk.routinemaker.RoutineConfig

/** Predvolený pohľad: Slovensko (DESIGN.md, kapitola 10). */
private val SLOVAKIA = LatLng(48.67, 19.70)
private const val SLOVAKIA_ZOOM = 7f

@Composable
fun MapScreen(
    onAddPlace: (lat: Double, lng: Double) -> Unit,
    onEditPlace: (placeId: Long) -> Unit,
    viewModel: MapViewModel = viewModel(factory = MapViewModel.Factory),
) {
    val places by viewModel.places.collectAsStateWithLifecycle()
    val canAddPlace by viewModel.canAddPlace.collectAsStateWithLifecycle()
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(SLOVAKIA, SLOVAKIA_ZOOM)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val limitMessage = stringResource(R.string.map_limit_reached, RoutineConfig.MAX_PLACES)

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            onMapLongClick = { latLng ->
                if (canAddPlace) {
                    onAddPlace(latLng.latitude, latLng.longitude)
                } else {
                    scope.launch { snackbarHostState.showSnackbar(limitMessage) }
                }
            },
        ) {
            places.forEach { item ->
                val position = LatLng(item.place.latitude, item.place.longitude)
                Marker(
                    state = rememberUpdatedMarkerState(position = position),
                    title = item.place.name,
                    onClick = {
                        onEditPlace(item.place.id)
                        true
                    },
                )
                Circle(
                    center = position,
                    radius = item.place.radiusMeters.toDouble(),
                    fillColor = Color(0x332196F3),
                    strokeColor = Color(0xFF2196F3),
                    strokeWidth = 3f,
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
