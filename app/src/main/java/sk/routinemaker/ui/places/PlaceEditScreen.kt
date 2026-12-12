package sk.routinemaker.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import sk.routinemaker.data.db.ScheduleType
import java.time.DayOfWeek
import java.time.LocalTime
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
private const val DEFAULT_PICKER_HOUR = 8
private const val MAX_NUMBER_DIGITS = 4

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

        RuleSection(form = form, errors = errors, onChange = viewModel::update)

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

private val dayLabelRes = mapOf(
    DayOfWeek.MONDAY to R.string.day_short_mon,
    DayOfWeek.TUESDAY to R.string.day_short_tue,
    DayOfWeek.WEDNESDAY to R.string.day_short_wed,
    DayOfWeek.THURSDAY to R.string.day_short_thu,
    DayOfWeek.FRIDAY to R.string.day_short_fri,
    DayOfWeek.SATURDAY to R.string.day_short_sat,
    DayOfWeek.SUNDAY to R.string.day_short_sun,
)

/** Sekcia pravidla (2.1 – 2.3). Pripomienka (5.2) sa zatiaľ iba ukladá. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleSection(
    form: PlaceForm,
    errors: Set<ValidationError>,
    onChange: (PlaceForm) -> Unit,
) {
    var showTimePicker by remember { mutableStateOf(false) }

    Text(stringResource(R.string.rule_title), style = MaterialTheme.typography.titleMedium)

    // K2.1-a: čas príchodu, 24-hodinový formát, dá sa zrušiť.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = form.arriveBefore?.let { stringResource(R.string.rule_arrive_before, it.hour, it.minute) }
                ?: stringResource(R.string.rule_arrive_none),
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { showTimePicker = true }) {
            Text(stringResource(R.string.rule_arrive_set))
        }
        if (form.arriveBefore != null) {
            TextButton(onClick = { onChange(form.copy(arriveBefore = null)) }) {
                Text(stringResource(R.string.rule_arrive_clear))
            }
        }
    }

    // K2.2-a: minimálna dĺžka, voliteľná.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(
            checked = form.minDurationEnabled,
            onCheckedChange = { onChange(form.copy(minDurationEnabled = it)) },
        )
        Text(stringResource(R.string.rule_min_duration), modifier = Modifier.weight(1f))
    }
    if (form.minDurationEnabled) {
        NumberField(
            value = form.minDurationMinutes,
            label = stringResource(R.string.rule_min_duration_minutes),
            isError = ValidationError.MIN_DURATION_OUT_OF_RANGE in errors,
            error = stringResource(
                R.string.rule_error_min_duration,
                RoutineConfig.MIN_DURATION_MIN,
                RoutineConfig.MIN_DURATION_MAX,
            ),
            onValueChange = { onChange(form.copy(minDurationMinutes = it)) },
        )
    }

    // K2.3-a: plán A / B.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = form.scheduleType == ScheduleType.DAYS,
            onClick = { onChange(form.copy(scheduleType = ScheduleType.DAYS)) },
            label = { Text(stringResource(R.string.rule_plan_days)) },
        )
        FilterChip(
            selected = form.scheduleType == ScheduleType.WEEKLY_COUNT,
            onClick = { onChange(form.copy(scheduleType = ScheduleType.WEEKLY_COUNT)) },
            label = { Text(stringResource(R.string.rule_plan_weekly)) },
        )
    }
    if (form.scheduleType == ScheduleType.DAYS) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                FilterChip(
                    selected = day in form.daysOfWeek,
                    onClick = {
                        val days = if (day in form.daysOfWeek) form.daysOfWeek - day else form.daysOfWeek + day
                        onChange(form.copy(daysOfWeek = days))
                    },
                    label = { Text(stringResource(dayLabelRes.getValue(day))) },
                )
            }
        }
        if (ValidationError.NO_DAYS_SELECTED in errors) {
            Text(
                text = stringResource(R.string.rule_error_no_days),
                color = MaterialTheme.colorScheme.error,
            )
        }
    } else {
        Text(stringResource(R.string.rule_times_per_week, form.timesPerWeek))
        Slider(
            value = form.timesPerWeek.toFloat(),
            onValueChange = { onChange(form.copy(timesPerWeek = it.roundToInt())) },
            valueRange = RoutineConfig.TIMES_PER_WEEK_MIN.toFloat()..RoutineConfig.TIMES_PER_WEEK_MAX.toFloat(),
            steps = RoutineConfig.TIMES_PER_WEEK_MAX - RoutineConfig.TIMES_PER_WEEK_MIN - 1,
        )
        if (ValidationError.TIMES_PER_WEEK_OUT_OF_RANGE in errors) {
            Text(
                text = stringResource(
                    R.string.rule_error_times_per_week,
                    RoutineConfig.TIMES_PER_WEEK_MIN,
                    RoutineConfig.TIMES_PER_WEEK_MAX,
                ),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    // Pripomienka (5.2): zatiaľ sa iba ukladá.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(
            checked = form.reminderEnabled,
            onCheckedChange = { onChange(form.copy(reminderEnabled = it)) },
        )
        Text(stringResource(R.string.rule_reminder), modifier = Modifier.weight(1f))
    }
    if (form.reminderEnabled) {
        NumberField(
            value = form.reminderMinutesBefore,
            label = stringResource(R.string.rule_reminder_minutes),
            isError = ValidationError.REMINDER_OUT_OF_RANGE in errors,
            error = stringResource(
                R.string.rule_error_reminder,
                RoutineConfig.REMINDER_MIN_MINUTES,
                RoutineConfig.REMINDER_MAX_MINUTES,
            ),
            onValueChange = { onChange(form.copy(reminderMinutesBefore = it)) },
        )
    }

    if (showTimePicker) {
        val initial = form.arriveBefore ?: LocalTime.of(DEFAULT_PICKER_HOUR, 0)
        val pickerState = rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(form.copy(arriveBefore = LocalTime.of(pickerState.hour, pickerState.minute)))
                    showTimePicker = false
                }) { Text(stringResource(R.string.rule_time_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.delete_dialog_cancel))
                }
            },
        )
    }
}

/** Celé číslo; prázdne pole = 0, čo validátor odmietne ako mimo rozsahu. */
@Composable
private fun NumberField(
    value: Int,
    label: String,
    isError: Boolean,
    error: String,
    onValueChange: (Int) -> Unit,
) {
    OutlinedTextField(
        value = if (value == 0) "" else value.toString(),
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() }.take(MAX_NUMBER_DIGITS).toIntOrNull() ?: 0) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = isError,
        supportingText = { if (isError) Text(error) },
        modifier = Modifier.fillMaxWidth(),
    )
}
