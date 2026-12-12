package sk.routinemaker.ui.places

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import sk.routinemaker.RoutineConfig
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.db.PlaceEntity
import sk.routinemaker.data.db.RuleEntity
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.repository.PlaceLimitReachedException
import sk.routinemaker.data.repository.PlaceRepository
import sk.routinemaker.domain.PlaceValidator
import sk.routinemaker.domain.ValidationError
import sk.routinemaker.scheduling.ScheduleCoordinator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

private val DEFAULT_DAYS = setOf(
    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
)
private const val DEFAULT_TIMES_PER_WEEK = 3

/** Všetky polia formulára. [placeId] == 0 = nové miesto. */
data class PlaceForm(
    val placeId: Long = 0,
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Int = RoutineConfig.RADIUS_DEFAULT,
    val arriveBefore: LocalTime? = null,
    val minDurationEnabled: Boolean = false,
    val minDurationMinutes: Int = RoutineConfig.MIN_DURATION_MIN,
    val scheduleType: ScheduleType = ScheduleType.DAYS,
    val daysOfWeek: Set<DayOfWeek> = DEFAULT_DAYS,
    val timesPerWeek: Int = DEFAULT_TIMES_PER_WEEK,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = RoutineConfig.REMINDER_DEFAULT_MINUTES,
    val loaded: Boolean = false,
)

class PlaceEditViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: PlaceRepository,
    private val scheduleCoordinator: ScheduleCoordinator,
) : ViewModel() {
    private val _form = MutableStateFlow(PlaceForm())
    val form: StateFlow<PlaceForm> = _form.asStateFlow()

    private val _errors = MutableStateFlow<Set<ValidationError>>(emptySet())
    val errors: StateFlow<Set<ValidationError>> = _errors.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    private val _limitReached = MutableStateFlow(false)
    val limitReached: StateFlow<Boolean> = _limitReached.asStateFlow()

    /** true počas ukladania a po úspešnom uložení; ďalšie volania [save] sa ignorujú. */
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private var existing: PlaceEntity? = null
    private var existingRule: RuleEntity? = null

    init {
        val placeId = savedStateHandle.get<Long>(ARG_PLACE_ID) ?: NO_PLACE
        if (placeId != NO_PLACE) {
            viewModelScope.launch {
                val loaded = repository.getPlace(placeId)
                if (loaded == null) {
                    _saved.value = true // miesto už neexistuje, vrátime sa späť
                } else {
                    existing = loaded.place
                    existingRule = loaded.rule
                    _form.value = PlaceForm(
                        placeId = loaded.place.id,
                        name = loaded.place.name,
                        latitude = loaded.place.latitude,
                        longitude = loaded.place.longitude,
                        radiusMeters = loaded.place.radiusMeters,
                        arriveBefore = loaded.rule.arriveBefore,
                        minDurationEnabled = loaded.rule.minDurationMinutes != null,
                        minDurationMinutes = loaded.rule.minDurationMinutes ?: RoutineConfig.MIN_DURATION_MIN,
                        scheduleType = loaded.rule.scheduleType,
                        daysOfWeek = loaded.rule.daysOfWeek,
                        timesPerWeek = loaded.rule.timesPerWeek ?: DEFAULT_TIMES_PER_WEEK,
                        reminderEnabled = loaded.rule.reminderEnabled,
                        reminderMinutesBefore = loaded.rule.reminderMinutesBefore,
                        loaded = true,
                    )
                }
            }
        } else {
            _form.value = PlaceForm(
                latitude = savedStateHandle.get<String>(ARG_LAT)?.toDoubleOrNull() ?: 0.0,
                longitude = savedStateHandle.get<String>(ARG_LNG)?.toDoubleOrNull() ?: 0.0,
                loaded = true,
            )
        }
    }

    fun update(form: PlaceForm) {
        _form.value = form
        if (_errors.value.isNotEmpty()) _errors.value = emptySet()
    }

    fun save() {
        if (_saving.value) return
        val f = _form.value
        val place = PlaceEntity(
            id = f.placeId,
            name = f.name.trim(),
            latitude = f.latitude,
            longitude = f.longitude,
            radiusMeters = f.radiusMeters,
            createdAt = existing?.createdAt ?: Instant.EPOCH, // pri novom mieste nastaví repozitár
        )
        val rule = RuleEntity(
            placeId = existingRule?.placeId ?: 0,
            arriveBefore = f.arriveBefore,
            minDurationMinutes = if (f.minDurationEnabled) f.minDurationMinutes else null,
            scheduleType = f.scheduleType,
            daysOfWeek = f.daysOfWeek,
            timesPerWeek = if (f.scheduleType == ScheduleType.WEEKLY_COUNT) f.timesPerWeek else null,
            reminderEnabled = f.reminderEnabled,
            reminderMinutesBefore = f.reminderMinutesBefore,
        )
        val errors = PlaceValidator.validate(place, rule)
        _errors.value = errors
        if (errors.isNotEmpty()) return
        _saving.value = true
        viewModelScope.launch {
            try {
                repository.savePlace(place, rule)
                try {
                    scheduleCoordinator.rescheduleToday()
                } catch (e: Exception) {
                    // Miesto je uložené, pripomienky sa dorovnajú pri najbližšom catchUp().
                    Log.w("PlaceEditViewModel", "rescheduleToday failed", e)
                }
                _saved.value = true
            } catch (e: PlaceLimitReachedException) {
                _limitReached.value = true
                _saving.value = false
            } catch (e: Exception) {
                _saving.value = false
                throw e
            }
        }
    }

    fun delete() {
        val id = _form.value.placeId
        if (id == 0L) return
        viewModelScope.launch {
            repository.deletePlace(id)
            _saved.value = true
        }
    }

    companion object {
        const val ARG_PLACE_ID = "placeId"
        const val ARG_LAT = "lat"
        const val ARG_LNG = "lng"
        const val NO_PLACE = -1L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                PlaceEditViewModel(
                    createSavedStateHandle(),
                    app.container.placeRepository,
                    app.container.scheduleCoordinator,
                )
            }
        }
    }
}
