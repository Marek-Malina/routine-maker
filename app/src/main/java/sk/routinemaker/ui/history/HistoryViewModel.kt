package sk.routinemaker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.db.VisitWithPlace
import sk.routinemaker.data.repository.VisitRepository
import java.time.Clock
import java.time.LocalDate

/** História návštev (3.3): dni od najnovšieho, návštevy v dni od najnovšej. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    visits: VisitRepository,
    private val clock: Clock,
) : ViewModel() {
    private val loadedDays = MutableStateFlow(PAGE_DAYS)

    val days: StateFlow<List<Pair<LocalDate, List<VisitWithPlace>>>> = loadedDays
        .flatMapLatest { count ->
            val today = LocalDate.now(clock)
            visits.observeHistory(today.minusDays(count - 1L), today)
        }
        .map { list ->
            val zone = clock.zone
            list.groupBy { it.visit.enteredAt.atZone(zone).toLocalDate() }
                .toSortedMap(compareByDescending { it })
                .map { (date, items) -> date to items.sortedByDescending { it.visit.enteredAt } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Načíta ďalších 14 dní do minulosti. */
    fun loadOlder() {
        loadedDays.value += PAGE_DAYS
    }

    companion object {
        private const val PAGE_DAYS = 14

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                HistoryViewModel(app.container.visitRepository, app.container.clock)
            }
        }
    }
}
