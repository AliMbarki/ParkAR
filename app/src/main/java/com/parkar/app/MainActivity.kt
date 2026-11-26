package com.parkar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.parkar.app.ui.navigation.ParkArNavHost
import com.parkar.app.ui.theme.ParkArTheme
import dagger.hilt.android.AndroidEntryPoint

/** Single activity: every screen is a Compose destination in [ParkArNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ParkArTheme {
                ParkArNavHost()
            }
        }
    }
}
