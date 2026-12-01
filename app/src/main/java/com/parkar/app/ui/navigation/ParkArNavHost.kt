package com.parkar.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.parkar.app.ui.ar.ArFinderScreen
import com.parkar.app.ui.compass.CompassFinderScreen
import com.parkar.app.ui.home.HomeScreen
import com.parkar.app.ui.indoor.IndoorScreen
import com.parkar.app.ui.save.SaveSpotScreen
import com.parkar.app.ui.settings.SettingsScreen

/** All destinations of the app (screens from section 4 of the brief). */
object Routes {
    const val HOME = "home"
    const val SAVE_SPOT = "save_spot"
    const val AR_FINDER = "ar_finder"      // outdoor, markerless AR
    const val INDOOR = "indoor"            // underground, marker-based AR (find the car)
    const val INDOOR_PICK = "indoor_pick"  // same screen, used by Save to scan the car's pillar
    const val COMPASS = "compass"          // 2D fallback (no AR)
    const val SETTINGS = "settings"

    /** Key used to send the scanned pillar back from INDOOR_PICK to SAVE_SPOT. */
    const val RESULT_PILLAR = "picked_pillar"
}

@Composable
fun ParkArNavHost(navController: NavHostController = rememberNavController()) {
    // AR <-> compass switches replace each other instead of piling up on the back stack.
    fun switchTo(route: String) = navController.navigate(route) {
        popUpTo(Routes.HOME)
        launchSingleTop = true
    }

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onParkHere = { navController.navigate(Routes.SAVE_SPOT) },
                onFindCar = { isIndoor -> navController.navigate(if (isIndoor) Routes.INDOOR else Routes.AR_FINDER) },
                onOpenCompass = { navController.navigate(Routes.COMPASS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SAVE_SPOT) { entry ->
            val picked by entry.savedStateHandle.getStateFlow<String?>(Routes.RESULT_PILLAR, null)
                .collectAsStateWithLifecycle()
            SaveSpotScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onScanMarker = { navController.navigate(Routes.INDOOR_PICK) },
                pickedPillar = picked,
                onPickedPillarConsumed = { entry.savedStateHandle[Routes.RESULT_PILLAR] = null },
            )
        }
        composable(Routes.AR_FINDER) {
            ArFinderScreen(
                onBack = { navController.popBackStack() },
                onOpenCompass = { switchTo(Routes.COMPASS) },
            )
        }
        composable(Routes.INDOOR) {
            IndoorScreen(pickMode = false, onBack = { navController.popBackStack() })
        }
        composable(Routes.INDOOR_PICK) {
            IndoorScreen(
                pickMode = true,
                onBack = { navController.popBackStack() },
                onPillarPicked = { name ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(Routes.RESULT_PILLAR, name)
                    navController.popBackStack()
                },
            )
        }
        composable(Routes.COMPASS) {
            CompassFinderScreen(
                onBack = { navController.popBackStack() },
                onOpenAr = { switchTo(Routes.AR_FINDER) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
