package sk.routinemaker.ui.places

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

/** Krok 2: iba zoznam miest. Popis pravidla (RuleFormatter) pribudne v kroku 3. */
class PlacesViewModel(repository: PlaceRepository) : ViewModel() {
    private val _places = MutableStateFlow<List<PlaceWithRule>>(emptyList())
    val places: StateFlow<List<PlaceWithRule>> = _places.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observePlaces().collect { _places.value = it }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                PlacesViewModel(app.container.placeRepository)
            }
        }
    }
}
