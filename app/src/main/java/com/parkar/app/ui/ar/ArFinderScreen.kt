package com.parkar.app.ui.ar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import android.widget.Toast
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.Config
import com.parkar.app.R
import com.parkar.app.ai.AiState
import com.parkar.app.ar.ArPerformance
import com.parkar.app.ar.NavMode
import com.parkar.app.ui.components.MessageCard
import com.parkar.app.ui.components.formatDistance
import com.parkar.app.ui.components.openWalkingRoute
import com.parkar.app.ui.theme.SuccessGreen
import io.github.sceneview.ar.ARCoreAvailability
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.rememberModelLoader
import kotlinx.coroutines.delay

/**
 * Outdoor "Find my car" in augmented reality (markerless tracking):
 * ARCore detects the ground, we lay arrows on it toward the car and place a 3D pin over it.
 * The AI detector outlines cars in the camera image and highlights the user's car.
 */
@Composable
fun ArFinderScreen(
    onBack: () -> Unit,
    onOpenCompass: () -> Unit,
    viewModel: ArFinderViewModel = hiltViewModel(),
) {
    val spot by viewModel.spot.collectAsStateWithLifecycle()
    val nav by viewModel.nav.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val aiEnabled by viewModel.aiEnabled.collectAsStateWithLifecycle()
    val showDebug by viewModel.showDebug.collectAsStateWithLifecycle()
    val debug by viewModel.debug.collectAsStateWithLifecycle()
    val trackingFailure by viewModel.trackingFailure.collectAsStateWithLifecycle()
    val sessionError by viewModel.sessionError.collectAsStateWithLifecycle()
    val arrived by viewModel.arrived.collectAsStateWithLifecycle()
    val geoEnabled by viewModel.geospatialEnabled.collectAsStateWithLifecycle()
    val walkingRouteEnabled by viewModel.walkingRouteEnabled.collectAsStateWithLifecycle()
    val routeStatus by viewModel.routeStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hasFrames by viewModel.hasFrames.collectAsStateWithLifecycle()
    var availability by remember { mutableStateOf<ARCoreAvailability?>(null) }
    // Safety net: no AR frame after 15 s (e.g. ARCore missing on an emulator) -> explain + offer the compass.
    var notStarting by remember { mutableStateOf(false) }
    LaunchedEffect(hasFrames) {
        notStarting = false
        if (!hasFrames) {
            delay(15_000)
            notStarting = true
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }

    // Filament engine + loader shared by all 3D models of this screen.
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val arrowModels = listOf(
        rememberModelInstance(modelLoader, "models/arrow.glb"),
        rememberModelInstance(modelLoader, "models/arrow.glb"),
        rememberModelInstance(modelLoader, "models/arrow.glb"),
    )
    val pinModel = rememberModelInstance(modelLoader, "models/pin.glb")

    Box(Modifier.fillMaxSize()) {
        ARSceneView(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            planeFindingMode = Config.PlaneFindingMode.HORIZONTAL,
            planeRenderer = true,
            sessionCameraConfig = ArPerformance::efficientCameraConfig, // 30 fps, small image: smoother
            sessionConfiguration = viewModel::configureSession,
            onSessionUpdated = viewModel::onFrame,
            onSessionFailed = viewModel::onSessionFailed,
            onTrackingFailureChanged = viewModel::onTrackingFailure,
            onARCoreAvailability = { availability = it },
        ) {
            if (!arrived) GroundArrows(nav.arrows, arrowModels)
            nav.earthAnchor?.let { AnchoredPin(it, nav.distanceM, pinModel) }
            if (nav.earthAnchor == null) nav.pinPosition?.let { WorldPin(it, nav.distanceM, pinModel) }
        }

        if (aiEnabled) VehicleBoxesOverlay(ai)

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ----- Top: back, distance, mode -----
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArBackButton(onBack)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        arrived -> ArHeadline(stringResource(R.string.find_arrived), color = Color(0xFF7CFC00))
                        nav.distanceM != null -> ArHeadline(formatDistance(nav.distanceM!!))
                        else -> ArHint(stringResource(R.string.gps_searching))
                    }
                    Spacer(Modifier.padding(2.dp))
                    ArHint(stringResource(R.string.find_mode, stringResource(modeLabel(nav.mode, geoEnabled))))
                    routeStatusText(routeStatus)?.let {
                        Spacer(Modifier.padding(2.dp))
                        ArHint(it)
                    }
                }
            }

            // ----- Problems / hints -----
            when {
                spot == null -> MessageCard(stringResource(R.string.find_no_spot))
                arProblemText(availability, notStarting) != null -> MessageCard(
                    arProblemText(availability, notStarting)!!,
                    primaryAction = stringResource(R.string.action_use_compass) to onOpenCompass,
                )
                sessionError != null -> MessageCard(
                    stringResource(R.string.ar_session_error, sessionError ?: ""),
                    primaryAction = stringResource(R.string.action_use_compass) to onOpenCompass,
                )
                trackingFailure != null -> ArHint(trackingFailureText(trackingFailure!!))
                !nav.cameraTracking -> ArHint(stringResource(R.string.ar_move_phone))
                !nav.groundFound -> ArHint(stringResource(R.string.ar_scan_ground))
            }
            aiStatusText(ai)?.let { ArHint(it) }

            // Optional (Settings): far from the car, a walking route on OpenStreetMap is easier than AR.
            val distance = nav.distanceM
            val car = spot
            if (walkingRouteEnabled && car != null && distance != null && distance > FAR_AWAY_M) {
                ArInfoCard {
                    Text(
                        stringResource(R.string.ar_far_away),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.padding(4.dp))
                    FilledTonalButton(onClick = {
                        val here = viewModel.currentGps()
                        val opened = context.openWalkingRoute(here?.latitude, here?.longitude, car.latitude, car.longitude)
                        if (!opened) Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_LONG).show()
                    }) {
                        Icon(Icons.Filled.Map, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text(stringResource(R.string.action_walking_route))
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (showDebug) {
                DebugPanel(
                    listOf(
                        "FPS AR: %.0f".format(debug.renderFps),
                        "Tracking: ${debug.trackingState} · plans: ${debug.planes}",
                        "Mode: ${nav.mode} · Earth: ${debug.earthState}",
                        "VPS: ${nav.vpsAvailable ?: "?"} · geo ±${nav.geoHorizontalAccuracyM?.let { "%.1f m".format(it) } ?: "-"}",
                        "IA: ${ai.status} · ${ai.inferenceMs} ms · %.1f img/s".format(ai.detectionFps),
                        "OCR: ${ai.ocrMs} ms · \"${ai.lastOcrText.take(24)}\"",
                        "Véhicules: ${ai.overlays.size}",
                    ),
                )
            }

            // ----- Bottom -----
            if (ai.userCarFound && aiEnabled) UserCarBanner()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenCompass, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Explore, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.action_compass_short))
                }
                FilledTonalButton(onClick = { viewModel.setAiEnabled(!aiEnabled) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.SmartToy, contentDescription = null, tint = if (aiEnabled) SuccessGreen else MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(if (aiEnabled) R.string.ai_on else R.string.ai_off))
                }
            }
        }
    }
}

/** Whether the arrows follow the streets (OpenStreetMap) or point in a straight line. */
@Composable
private fun routeStatusText(status: ArFinderViewModel.RouteStatus): String? = when (status) {
    ArFinderViewModel.RouteStatus.FOLLOWING -> stringResource(R.string.route_following)
    ArFinderViewModel.RouteStatus.LOADING -> stringResource(R.string.route_loading)
    ArFinderViewModel.RouteStatus.UNAVAILABLE -> stringResource(R.string.route_unavailable)
    ArFinderViewModel.RouteStatus.OFF -> null
}

/** Beyond this distance AR arrows are impractical: suggest the walking route (if enabled). */
private const val FAR_AWAY_M = 300.0

private fun modeLabel(mode: NavMode, geoEnabled: Boolean): Int = when (mode) {
    NavMode.GEOSPATIAL -> R.string.mode_geospatial
    NavMode.GPS_COMPASS -> R.string.mode_ar_gps
    NavMode.STARTING -> if (geoEnabled) R.string.mode_starting_geo else R.string.mode_starting
}

/** Short status line about the AI (null = nothing to say). */
@Composable
fun aiStatusText(ai: AiState): String? = when (ai.status) {
    AiState.Status.LOADING -> stringResource(R.string.ai_loading)
    AiState.Status.MODEL_ERROR -> stringResource(R.string.ai_model_error)
    else -> null
}
