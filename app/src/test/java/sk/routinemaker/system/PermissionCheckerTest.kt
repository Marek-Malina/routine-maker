package sk.routinemaker.system

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionCheckerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val checker = PermissionChecker(app)

    private fun setLocationEnabled(enabled: Boolean) {
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(lm).setLocationEnabled(enabled)
    }

    @Test
    fun `K6_3_a nothing granted means tracking is not ready`() {
        setLocationEnabled(true)
        val status = checker.current()
        assertFalse(status.fineLocation)
        assertFalse(status.backgroundLocation)
        assertFalse(status.trackingReady)
    }

    @Test
    fun `K6_3_a missing background permission means tracking is not ready`() {
        setLocationEnabled(true)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val status = checker.current()
        assertTrue(status.fineLocation)
        assertFalse(status.backgroundLocation)
        assertFalse(status.trackingReady)
    }

    @Test
    fun `K6_3_a phone location switched off means tracking is not ready`() {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
        setLocationEnabled(false)
        val status = checker.current()
        assertFalse(status.locationEnabled)
        assertFalse(status.trackingReady)
    }

    @Test
    fun `K6_3_b all granted and location on means tracking is ready`() {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
        setLocationEnabled(true)
        assertTrue(checker.current().trackingReady)
    }

    @Test
    fun `K6_2_a notifications permission is reported separately`() {
        assertFalse(checker.current().notifications)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(checker.current().notifications)
    }
}
