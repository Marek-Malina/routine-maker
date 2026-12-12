package sk.routinemaker

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import sk.routinemaker.ui.navigation.NavGraph
import sk.routinemaker.ui.theme.RoutineMakerTheme

class MainActivity : ComponentActivity() {
    /** Posledný známy stav `trackingReady`; `null` pred prvou kontrolou. */
    private var lastTrackingReady: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            // DESIGN.md, kapitola 11: kontrola povolení pri každom ON_RESUME.
            override fun onResume(owner: LifecycleOwner) = checkPermissions()
        })
        // 4.1, 6.4: pri štarte dobehnúť vynechané dni.
        lifecycleScope.launch {
            try {
                (application as RoutineMakerApp).container.scheduleCoordinator.catchUp()
            } catch (e: Exception) {
                Log.w("MainActivity", "catchUp failed", e)
            }
        }
        setContent {
            RoutineMakerTheme {
                NavGraph()
            }
        }
    }

    private fun checkPermissions() {
        val container = (application as RoutineMakerApp).container
        val ready = container.permissionChecker.current().trackingReady
        if (lastTrackingReady == false && ready) {
            // K6.3-b: povolenie udelené, zóny sa znova zaregistrujú.
            lifecycleScope.launch { container.placeRepository.reRegisterAll() }
        }
        lastTrackingReady = ready
    }
}
