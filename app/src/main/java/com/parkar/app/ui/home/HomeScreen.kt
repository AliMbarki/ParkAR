package com.parkar.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parkar.app.R
import com.parkar.app.data.ParkingSpot
import com.parkar.app.ui.components.BigButton
import com.parkar.app.ui.components.BigOutlinedButton
import com.parkar.app.ui.components.ParkArTopBar
import com.parkar.app.ui.components.SpotPhoto
import com.parkar.app.ui.components.formatDuration
import com.parkar.app.ui.components.formatTime
import com.parkar.app.ui.components.openWalkingRoute
import com.parkar.app.ui.theme.DangerRed
import com.parkar.app.ui.theme.WarningAmber
import android.widget.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onParkHere: () -> Unit,
    /** Opens the AR finder (outdoor) or the indoor marker finder, depending on the spot. */
    onFindCar: (isIndoor: Boolean) -> Unit,
    onOpenCompass: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val walkingRouteEnabled by viewModel.walkingRouteEnabled.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** Optional feature: walking route from here to the car on OpenStreetMap. */
    fun openRoute(spot: ParkingSpot) {
        scope.launch {
            val here = viewModel.currentLocation()
            val opened = context.openWalkingRoute(here?.latitude, here?.longitude, spot.latitude, spot.longitude)
            if (!opened) Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            ParkArTopBar(
                title = stringResource(R.string.app_name),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_settings))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            when (val s = state) {
                HomeUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                HomeUiState.NoSpot -> NoSpotContent(onParkHere)
                is HomeUiState.Active -> ActiveSpotContent(
                    spot = s.spot,
                    onFindCar = { onFindCar(s.spot.isIndoor) },
                    onOpenCompass = onOpenCompass,
                    onClear = { confirmClear = true },
                    // Only when enabled in Settings, and only for spots with a GPS position.
                    onWalkingRoute = if (walkingRouteEnabled && s.spot.horizontalAccuracy >= 0f) {
                        { openRoute(s.spot) }
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_confirm_title)) },
            text = { Text(stringResource(R.string.clear_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; viewModel.clearSpot() }) {
                    Text(stringResource(R.string.action_clear_spot))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun NoSpotContent(onParkHere: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.LocalParking,
            contentDescription = null,
            modifier = Modifier.size(120.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(16.dp))
        Text(
            stringResource(R.string.home_no_spot),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(32.dp))
        BigButton(
            text = stringResource(R.string.action_park_here),
            icon = Icons.Filled.DirectionsCar,
            onClick = onParkHere,
        )
    }
}

@Composable
private fun ActiveSpotContent(
    spot: ParkingSpot,
    onFindCar: () -> Unit,
    onOpenCompass: () -> Unit,
    onClear: () -> Unit,
    /** Null = feature off (Settings) or no GPS position saved. */
    onWalkingRoute: (() -> Unit)?,
) {
    // Re-compose every 30 s so "parked 25 min ago" and the paid timer stay fresh.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                spot.photoPath?.let { SpotPhoto(it) }
                spot.plate?.let {
                    Text(it, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                val minutesAgo = (now - spot.savedAt) / 60_000
                Text(
                    stringResource(R.string.home_parked_at, formatTime(spot.savedAt), formatDuration(minutesAgo)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                spot.level?.let {
                    Text(stringResource(R.string.home_level, it), style = MaterialTheme.typography.bodyLarge)
                }
                spot.note?.let {
                    Text(stringResource(R.string.home_note, it), style = MaterialTheme.typography.bodyLarge)
                }
                spot.pillarId?.let {
                    Text(
                        stringResource(R.string.home_pillar, it),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (spot.horizontalAccuracy >= 0f) {
                    Text(
                        stringResource(R.string.home_accuracy, spot.horizontalAccuracy.toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                spot.paidUntil?.let { PaidTimer(paidUntil = it, now = now) }
            }
        }
        BigButton(
            text = stringResource(if (spot.isIndoor) R.string.action_find_car_indoor else R.string.action_find_car),
            icon = Icons.Filled.ViewInAr,
            onClick = onFindCar,
        )
        // 2D compass: needs a GPS position, so only when one was saved.
        if (spot.horizontalAccuracy >= 0f) {
            BigOutlinedButton(
                text = stringResource(R.string.action_compass),
                icon = Icons.Filled.Navigation,
                onClick = onOpenCompass,
            )
        }
        onWalkingRoute?.let {
            BigOutlinedButton(
                text = stringResource(R.string.action_walking_route),
                icon = Icons.Filled.Map,
                onClick = it,
            )
        }
        BigOutlinedButton(
            text = stringResource(R.string.action_clear_spot),
            icon = Icons.Filled.DeleteOutline,
            onClick = onClear,
        )
    }
}

/** "Paid until 15:30 · 58 min left", amber in the last 10 minutes, red once expired. */
@Composable
private fun PaidTimer(paidUntil: Long, now: Long) {
    val remainingMin = (paidUntil - now) / 60_000
    val (text, color) = if (paidUntil > now) {
        stringResource(R.string.paid_remaining, formatTime(paidUntil), formatDuration(remainingMin)) to
            if (remainingMin < 10) WarningAmber else MaterialTheme.colorScheme.primary
    } else {
        stringResource(R.string.paid_expired, formatDuration(-remainingMin)) to DangerRed
    }
    Text(text, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
}
