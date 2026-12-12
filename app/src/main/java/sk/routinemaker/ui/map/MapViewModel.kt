package sk.routinemaker.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.db.PlaceWithRule
import sk.routinemaker.data.repository.PlaceRepository

class MapViewModel(private val repository: PlaceRepository) : ViewModel() {
    private val _places = MutableStateFlow<List<PlaceWithRule>>(emptyList())
    val places: StateFlow<List<PlaceWithRule>> = _places.asStateFlow()

    private val _canAddPlace = MutableStateFlow(true)
    val canAddPlace: StateFlow<Boolean> = _canAddPlace.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observePlaces().collect {
                _places.value = it
                _canAddPlace.value = repository.canAddPlace()
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                MapViewModel(app.container.placeRepository)
            }
        }
    }
}
