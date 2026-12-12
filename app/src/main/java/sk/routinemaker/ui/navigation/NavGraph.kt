package sk.routinemaker.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import sk.routinemaker.R
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.ui.onboarding.OnboardingScreen
import sk.routinemaker.ui.history.HistoryScreen
import sk.routinemaker.ui.map.MapScreen
import sk.routinemaker.ui.overview.OverviewScreen
import sk.routinemaker.ui.places.PlaceEditScreen
import sk.routinemaker.ui.places.PlacesScreen

private data class BottomItem(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
)

private val bottomItems = listOf(
    BottomItem(Routes.OVERVIEW, R.string.nav_overview, Icons.Filled.Home),
    BottomItem(Routes.MAP, R.string.nav_map, Icons.Filled.Place),
    BottomItem(Routes.PLACES, R.string.nav_places, Icons.Filled.List),
    BottomItem(Routes.HISTORY, R.string.nav_history, Icons.Filled.DateRange),
)

@Composable
fun NavGraph(request: NavRequest? = null, onRequestHandled: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // K6.1-a: štartovacia trasa sa určí raz, podľa uloženého onboardingCompleted.
    val settings = (LocalContext.current.applicationContext as RoutineMakerApp).container.settings
    val completed by settings.onboardingCompleted.collectAsStateWithLifecycle(initialValue = null)
    var startRoute by remember { mutableStateOf<String?>(null) }
    if (startRoute == null) {
        completed?.let { startRoute = if (it) Routes.OVERVIEW else Routes.ONBOARDING }
    }
    LaunchedEffect(completed, currentRoute) {
        if (completed == true && currentRoute == Routes.ONBOARDING) {
            navController.navigate(Routes.OVERVIEW) {
                popUpTo(Routes.ONBOARDING) { inclusive = true }
            }
        }
    }
    val start = startRoute ?: return

    // Kliknutie na notifikáciu: Dnes (zhrnutie) alebo detail miesta (pripomienka). Pred onboardingom sa ignoruje.
    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        if (start != Routes.ONBOARDING) {
            navController.navigate(Routes.OVERVIEW) { popUpTo(Routes.OVERVIEW) { inclusive = true } }
            if (request is NavRequest.Place) navController.navigate(Routes.placeEdit(request.placeId))
        }
        onRequestHandled()
    }

    Scaffold(
        bottomBar = {
            if (currentRoute != Routes.ONBOARDING) NavigationBar {
                bottomItems.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            navController.navigate(item.route) {
                                popUpTo(Routes.OVERVIEW) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = start,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.ONBOARDING) { OnboardingScreen() }
            composable(Routes.OVERVIEW) {
                OverviewScreen(onEditPlace = { id -> navController.navigate(Routes.placeEdit(id)) })
            }
            composable(Routes.MAP) {
                MapScreen(
                    onAddPlace = { lat, lng -> navController.navigate(Routes.placeNew(lat, lng)) },
                    onEditPlace = { id -> navController.navigate(Routes.placeEdit(id)) },
                )
            }
            composable(Routes.PLACES) {
                PlacesScreen(
                    onEditPlace = { id -> navController.navigate(Routes.placeEdit(id)) },
                    onAddPlace = {
                        navController.navigate(Routes.MAP) {
                            popUpTo(Routes.OVERVIEW) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(
                route = Routes.PLACE_EDIT,
                arguments = listOf(
                    navArgument("placeId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("lat") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("lng") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { PlaceEditScreen(onDone = { navController.popBackStack() }) }
            composable(Routes.HISTORY) { HistoryScreen() }
        }
    }
}
