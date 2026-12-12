package sk.routinemaker.data.prefs

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {
    private fun newStore() = SettingsStore(ApplicationProvider.getApplicationContext())

    @Test
    fun `K6_1_a onboarding is not completed on first launch`() = runBlocking {
        assertFalse(newStore().onboardingCompleted.first())
    }

    @Test
    fun `K6_1_a onboarding stays completed after being finished`() = runBlocking {
        val store = newStore()
        store.setOnboardingCompleted()
        assertTrue(store.onboardingCompleted.first())
    }

    @Test
    fun `lastFinalizedDate is null until set and then round trips`() = runBlocking {
        val store = newStore()
        assertNull(store.getLastFinalizedDate())
        store.setLastFinalizedDate(LocalDate.of(2026, 10, 20))
        assertEquals(LocalDate.of(2026, 10, 20), store.getLastFinalizedDate())
    }
}
