package sk.routinemaker.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.repository.SummaryRepository
import sk.routinemaker.data.repository.TodayItem
import sk.routinemaker.domain.WeekCalculator
import sk.routinemaker.domain.WeekSummary
import sk.routinemaker.system.PermissionChecker
import sk.routinemaker.system.PermissionStatus
import java.time.Clock
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModel(
    private val checker: PermissionChecker,
    summaryRepository: SummaryRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _permissions = MutableStateFlow(checker.current())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _weekStart = MutableStateFlow(WeekCalculator.weekStartOf(currentDate()))
    val weekStart: StateFlow<LocalDate> = _weekStart.asStateFlow()

    /** 4.1: živý Flow, po zmene návštev alebo pravidiel aj každú minútu sa stav prepočíta. */
    val today: StateFlow<List<TodayItem>> = summaryRepository.observeToday()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** 4.2: týždeň vybraný cez [weekStart]. */
    val week: StateFlow<WeekSummary> = _weekStart
        .flatMapLatest { summaryRepository.observeWeek(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            WeekSummary(_weekStart.value, emptyList(), null),
        )

    fun refreshPermissions() {
        _permissions.value = checker.current()
    }

    fun previousWeek() {
        _weekStart.value = _weekStart.value.minusWeeks(1)
    }

    /** Do budúcnosti sa nedá posunúť za aktuálny týždeň. */
    fun nextWeek() {
        val next = _weekStart.value.plusWeeks(1)
        if (next <= WeekCalculator.weekStartOf(currentDate())) _weekStart.value = next
    }

    private fun currentDate(): LocalDate = clock.instant().atZone(clock.zone).toLocalDate()

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                OverviewViewModel(
                    app.container.permissionChecker,
                    app.container.summaryRepository,
                    app.container.clock,
                )
            }
        }
    }
}
