package sk.routinemaker.ui.onboarding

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
import sk.routinemaker.data.prefs.SettingsStore
import sk.routinemaker.system.PermissionChecker
import sk.routinemaker.system.PermissionStatus

class OnboardingViewModel(
    private val settings: SettingsStore,
    private val checker: PermissionChecker,
) : ViewModel() {
    private val _step = MutableStateFlow(0)
    val step: StateFlow<Int> = _step.asStateFlow()

    private val _permissions = MutableStateFlow(checker.current())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    fun next() {
        if (_step.value < LAST_STEP) _step.value += 1
    }

    fun refreshPermissions() {
        _permissions.value = checker.current()
    }

    /** Zapíše dokončenie; navigáciu rieši NavGraph podľa `onboardingCompleted`. */
    fun finish() {
        viewModelScope.launch { settings.setOnboardingCompleted() }
    }

    companion object {
        /** Kroky 0 – 3: úvod, poloha, poloha na pozadí, notifikácie. */
        const val LAST_STEP = 3

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RoutineMakerApp
                OnboardingViewModel(app.container.settings, app.container.permissionChecker)
            }
        }
    }
}
