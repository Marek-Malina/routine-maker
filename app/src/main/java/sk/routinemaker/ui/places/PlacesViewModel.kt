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
import sk.routinemaker.domain.RuleFormatter

/** Zoznam miest: miesto + popis pravidla z [RuleFormatter.summary] (K1.3-a). */
class PlacesViewModel(repository: PlaceRepository) : ViewModel() {
    private val _places = MutableStateFlow<List<Pair<PlaceWithRule, String>>>(emptyList())
    val places: StateFlow<List<Pair<PlaceWithRule, String>>> = _places.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observePlaces().collect { list ->
                _places.value = list.map { it to RuleFormatter.summary(it.rule) }
            }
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
