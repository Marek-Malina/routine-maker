package sk.routinemaker.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Nastavenia v DataStore (DESIGN.md, kapitola 4.4). */
class SettingsStore(context: Context) {
    private val appContext = context.applicationContext

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { appContext.preferencesDataStoreFile(FILE_NAME) },
    )

    val onboardingCompleted: Flow<Boolean> =
        dataStore.data.map { it[ONBOARDING_COMPLETED] ?: false }

    suspend fun setOnboardingCompleted() {
        dataStore.edit { it[ONBOARDING_COMPLETED] = true }
    }

    suspend fun getLastFinalizedDate(): LocalDate? =
        dataStore.data.first()[LAST_FINALIZED_DATE]?.let(LocalDate::parse)

    suspend fun setLastFinalizedDate(date: LocalDate) {
        dataStore.edit { it[LAST_FINALIZED_DATE] = date.toString() }
    }

    private companion object {
        const val FILE_NAME = "settings"
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboardingCompleted")
        val LAST_FINALIZED_DATE = stringPreferencesKey("lastFinalizedDate")
    }
}
