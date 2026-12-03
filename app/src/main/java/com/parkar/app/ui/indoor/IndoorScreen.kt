package com.parkar.app.ui.indoor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.Config
import com.parkar.app.R
import com.parkar.app.ar.ArPerformance
import com.parkar.app.indoor.MarkerRepository
import com.parkar.app.ui.ar.ArBackButton
import com.parkar.app.ui.ar.ArHeadline
import com.parkar.app.ui.ar.ArHint
import com.parkar.app.ui.ar.DebugPanel
import com.parkar.app.ui.ar.GroundArrows
import com.parkar.app.ui.ar.UserCarBanner
import com.parkar.app.ui.ar.VehicleBoxesOverlay
import com.parkar.app.ui.ar.WorldPin
import com.parkar.app.ui.ar.aiStatusText
import com.parkar.app.ui.ar.arProblemText
import com.parkar.app.ui.ar.trackingFailureText
import com.parkar.app.ui.components.BigButton
import com.parkar.app.ui.components.BigOutlinedButton
import com.parkar.app.ui.components.MessageCard
import com.parkar.app.ui.components.cardinalName
import com.parkar.app.ui.components.formatDistance
import io.github.sceneview.ar.ARCoreAvailability
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.rememberModelLoader
import kotlinx.coroutines.delay

/**
 * @param pickMode true when opened from the save screen: the user scans the pillar next to the car
 *                 and we return its marker name through [onPillarPicked].
 */
@Composable
fun IndoorScreen(
    pickMode: Boolean,
    onBack: () -> Unit,
    onPillarPicked: (String) -> Unit = {},
    viewModel: IndoorViewModel = hiltViewModel(),
) {
    LaunchedEffect(pickMode) { viewModel.pickMode = pickMode }
    val spot by viewModel.spot.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val nav by viewModel.nav.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val aiEnabled by viewModel.aiEnabled.collectAsStateWithLifecycle()
    val showDebug by viewModel.showDebug.collectAsStateWithLifecycle()
    val debug by viewModel.debug.collectAsStateWithLifecycle()
    val trackingFailure by viewModel.trackingFailure.collectAsStateWithLifecycle()
    val sessionError by viewModel.sessionError.collectAsStateWithLifecycle()
    val hasFrames by viewModel.hasFrames.collectAsStateWithLifecycle()
    var availability by remember { mutableStateOf<ARCoreAvailability?>(null) }
    var notStarting by remember { mutableStateOf(false) }
    LaunchedEffect(hasFrames) {
        notStarting = false
        if (!hasFrames) {
            delay(15_000)
            notStarting = true
        }
    }

    LifecycleResumeEffect(pickMode) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }

    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val arrowModel = rememberModelInstance(modelLoader, "models/arrow.glb")
    val pinModel = rememberModelInstance(modelLoader, "models/pin.glb")
    val layout = (markers as? MarkerRepository.LoadState.Ready)?.layout
    val carPillar = spot?.pillarId?.let { layout?.pillar(it) }
    val atCar = !pickMode && viewModel.isAtCarPillar()

    Box(Modifier.fillMaxSize()) {
        ARSceneView(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            planeFindingMode = Config.PlaneFindingMode.DISABLED, // markers only: saves battery
            planeRenderer = false,
            sessionCameraConfig = ArPerformance::efficientCameraConfig, // 30 fps, small image: smoother
            sessionConfiguration = viewModel::configureSession,
            onSessionUpdated = viewModel::onFrame,
            onSessionFailed = viewModel::onSessionFailed,
            onTrackingFailureChanged = viewModel::onTrackingFailure,
            onARCoreAvailability = { availability = it },
        ) {
            if (!pickMode && !atCar) {
                nav.arrow?.let { GroundArrows(listOf(it), listOf(arrowModel)) }
                nav.pinPosition?.let { WorldPin(it, nav.route?.distanceM, pinModel) }
            }
        }

        if (!pickMode && aiEnabled) VehicleBoxesOverlay(ai)

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArBackButton(onBack)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val route = nav.route
                    val current = nav.currentPillar
                    when {
                        pickMode && current != null ->
                            ArHeadline(stringResource(R.string.indoor_pillar_level, current.markerName, current.level))
                        pickMode -> ArHeadline(stringResource(R.string.indoor_pick_title))
                        atCar -> ArHeadline(stringResource(R.string.indoor_at_car), color = Color(0xFF7CFC00))
                        route != null && !route.sameLevel ->
                            ArHeadline(stringResource(R.string.indoor_go_to_level, route.to.level), color = Color(0xFFFFB300))
                        route != null -> ArHeadline(
                            stringResource(R.string.indoor_level_distance, route.to.level, formatDistance(route.distanceM)),
                        )
                        else -> ArHeadline(stringResource(R.string.indoor_scan_title))
                    }
                    if (!pickMode && current != null) {
                        Spacer(Modifier.padding(2.dp))
                        ArHint(stringResource(R.string.indoor_you_are_at, current.markerName, current.level))
                    }
                    if (!pickMode && route != null && route.sameLevel && !atCar && layout != null) {
                        Spacer(Modifier.padding(2.dp))
                        ArHint(
                            stringResource(
                                R.string.indoor_direction,
                                cardinalName(route.planBearingDeg + layout.northOffsetDeg),
                            ),
                        )
                    }
                }
            }

            // ----- Problems / hints -----
            when {
                arProblemText(availability, notStarting) != null ->
                    MessageCard(arProblemText(availability, notStarting)!!)
                markers is MarkerRepository.LoadState.Failed ->
                    MessageCard(stringResource(R.string.indoor_markers_error, (markers as MarkerRepository.LoadState.Failed).error))
                markers is MarkerRepository.LoadState.Loading -> ArHint(stringResource(R.string.indoor_markers_loading))
                !pickMode && spot == null -> MessageCard(stringResource(R.string.find_no_spot))
                !pickMode && carPillar == null -> MessageCard(stringResource(R.string.indoor_no_pillar_saved))
                sessionError != null -> MessageCard(stringResource(R.string.ar_session_error, sessionError ?: ""))
                trackingFailure != null -> ArHint(trackingFailureText(trackingFailure!!))
                nav.currentPillar == null -> ArHint(stringResource(R.string.indoor_scan_hint))
            }
            if (!pickMode) aiStatusText(ai)?.let { ArHint(it) }

            Spacer(Modifier.weight(1f))

            if (showDebug) {
                DebugPanel(
                    listOf(
                        "FPS AR: %.0f".format(debug.renderFps),
                        "Tracking: ${debug.trackingState} · ${debug.earthState}",
                        "Marqueur visible: ${nav.markerVisibleNow} · pilier: ${nav.currentPillar?.markerName ?: "-"}",
                        "Route: ${nav.route?.let { "%.1f m, %.0f°".format(it.distanceM, it.planBearingDeg) } ?: "-"}",
                        "IA: ${ai.status} · ${ai.inferenceMs} ms · OCR ${ai.ocrMs} ms",
                    ),
                )
            }

            if (!pickMode && ai.userCarFound && aiEnabled) UserCarBanner()

            val current = nav.currentPillar
            if (pickMode && current != null) {
                BigButton(
                    text = stringResource(R.string.indoor_use_pillar, current.markerName),
                    icon = Icons.Filled.CheckCircle,
                    onClick = { onPillarPicked(current.markerName) },
                )
            }
            if (current != null) {
                BigOutlinedButton(
                    text = stringResource(R.string.indoor_scan_another),
                    icon = Icons.Filled.Refresh,
                    onClick = viewModel::resetPillar,
                )
            }
        }
    }
}
