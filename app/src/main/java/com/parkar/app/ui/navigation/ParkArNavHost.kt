package com.parkar.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.parkar.app.R
import com.parkar.app.ui.compass.CompassFinderScreen
import com.parkar.app.ui.components.PlaceholderScreen
import com.parkar.app.ui.home.HomeScreen
import com.parkar.app.ui.save.SaveSpotScreen
import com.parkar.app.ui.settings.SettingsScreen

/** All destinations of the app (screens from section 4 of the brief). */
object Routes {
    const val HOME = "home"
    const val SAVE_SPOT = "save_spot"
    const val COMPASS = "compass"   // week 1 safety-net finder
    const val AR_FINDER = "ar_finder" // week 2
    const val INDOOR = "indoor"     // week 3
    const val SETTINGS = "settings"
}

@Composable
fun ParkArNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onParkHere = { navController.navigate(Routes.SAVE_SPOT) },
                onFindCar = { navController.navigate(Routes.COMPASS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SAVE_SPOT) {
            SaveSpotScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onScanMarker = { navController.navigate(Routes.INDOOR) },
            )
        }
        composable(Routes.COMPASS) {
            CompassFinderScreen(
                onBack = { navController.popBackStack() },
                onOpenAr = { navController.navigate(Routes.AR_FINDER) },
            )
        }
        composable(Routes.AR_FINDER) {
            PlaceholderScreen(R.string.ar_title, R.string.coming_week2) { navController.popBackStack() }
        }
        composable(Routes.INDOOR) {
            PlaceholderScreen(R.string.indoor_title, R.string.coming_week3) { navController.popBackStack() }
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
