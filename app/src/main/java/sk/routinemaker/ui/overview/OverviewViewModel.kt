package sk.routinemaker.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.system.PermissionChecker
import sk.routinemaker.system.PermissionStatus

/** V kroku 4 iba stav povolení; `today`, `week` pribudnú v kroku 6. */
class OverviewViewModel(private val checker: PermissionChecker) : ViewModel() {
    private val _permissions = MutableStateFlow(checker.current())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    fun refreshPermissions() {
        _permissions.value = checker.current()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                OverviewViewModel(app.container.permissionChecker)
            }
        }
    }
}
