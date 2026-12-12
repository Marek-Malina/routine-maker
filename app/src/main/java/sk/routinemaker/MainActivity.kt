package sk.routinemaker

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import sk.routinemaker.notifications.NotificationHelper
import sk.routinemaker.ui.navigation.NavGraph
import sk.routinemaker.ui.navigation.NavRequest
import sk.routinemaker.ui.theme.RoutineMakerTheme

class MainActivity : ComponentActivity() {
    /** Posledný známy stav `trackingReady`; `null` pred prvou kontrolou. */
    private var lastTrackingReady: Boolean? = null

    /** Posledný známy stav `exactAlarms`; `null` pred prvou kontrolou. */
    private var lastExactAlarms: Boolean? = null

    /** Požiadavka z kliknutia na notifikáciu (kapitola 9, 10); NavGraph ju spracuje a vynuluje. */
    private var navRequest by mutableStateOf<NavRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Pri obnove po otočení / zabití procesu sa pôvodný intent nespracúva znova.
        if (savedInstanceState == null) navRequest = requestFrom(intent)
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
                NavGraph(request = navRequest, onRequestHandled = { navRequest = null })
            }
        }
    }

    // launchMode singleTop: kliknutie na notifikáciu pri bežiacej aplikácii.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestFrom(intent)?.let { navRequest = it }
    }

    private fun requestFrom(intent: Intent?): NavRequest? = when (intent?.action) {
        NotificationHelper.ACTION_OPEN_TODAY -> NavRequest.Today
        NotificationHelper.ACTION_OPEN_PLACE ->
            intent.getLongExtra(NotificationHelper.EXTRA_PLACE_ID, -1L)
                .takeIf { it > 0 }?.let { NavRequest.Place(it) }
        else -> null
    }

    private fun checkPermissions() {
        val container = (application as RoutineMakerApp).container
        val status = container.permissionChecker.current()
        val ready = status.trackingReady
        if (lastTrackingReady != true && ready) {
            // K6.3-b: povolenie udelené alebo prvá kontrola po spustení; zóny sa znova zaregistrujú.
            lifecycleScope.launch { container.placeRepository.reRegisterAll() }
        }
        lastTrackingReady = ready
        if (lastExactAlarms == false && status.exactAlarms) {
            // 6.5: povolené presné alarmy, alarmy sa nastavia znova, už presne.
            lifecycleScope.launch {
                try {
                    container.scheduleCoordinator.catchUp()
                } catch (e: Exception) {
                    Log.w("MainActivity", "catchUp failed", e)
                }
            }
        }
        lastExactAlarms = status.exactAlarms
    }
}
