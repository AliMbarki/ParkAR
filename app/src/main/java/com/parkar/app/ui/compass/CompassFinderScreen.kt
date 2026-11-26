package com.parkar.app.ui.compass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExploreOff
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parkar.app.R
import com.parkar.app.location.GeoMath
import com.parkar.app.ui.components.BigOutlinedButton
import com.parkar.app.ui.components.MessageCard
import com.parkar.app.ui.components.ParkArTopBar
import com.parkar.app.ui.components.cardinalName
import com.parkar.app.ui.components.formatDistance
import com.parkar.app.ui.components.openAppSettings
import com.parkar.app.ui.components.openLocationSettings
import com.parkar.app.ui.components.rememberLocationPermission
import com.parkar.app.ui.theme.SuccessGreen

@Composable
fun CompassFinderScreen(
    onBack: () -> Unit,
    onOpenAr: () -> Unit,
    viewModel: CompassViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLocationPermission()
    LifecycleResumeEffect(permission.granted) {
        viewModel.onResume(permission.granted)
        onPauseOrDispose { viewModel.onPause() }
    }

    Scaffold(topBar = { ParkArTopBar(stringResource(R.string.find_title), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                !state.spotLoaded -> CircularProgressIndicator()
                state.spot == null -> MessageCard(stringResource(R.string.find_no_spot))
                !permission.granted -> MessageCard(
                    message = stringResource(R.string.location_denied),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_allow) to permission.request,
                    secondaryAction = stringResource(R.string.action_open_settings) to { context.openAppSettings() },
                )
                !state.locationEnabled -> MessageCard(
                    message = stringResource(R.string.location_disabled),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_enable_location) to { context.openLocationSettings() },
                )
                state.locationError -> MessageCard(
                    message = stringResource(R.string.location_error),
                    icon = Icons.Filled.LocationOff,
                    primaryAction = stringResource(R.string.action_retry) to { viewModel.onResume(permission.granted) },
                )
                state.distanceM == null -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.gps_searching), style = MaterialTheme.typography.titleMedium)
                }
                else -> GuidanceContent(state)
            }

            // Mode indicator (week 2 will add "AR + Geospatial" and "AR + GPS").
            Text(
                stringResource(R.string.find_mode, stringResource(R.string.mode_gps_compass)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.settings_vibration), style = MaterialTheme.typography.titleMedium)
                Switch(checked = state.vibrationEnabled, onCheckedChange = viewModel::setVibrationEnabled)
            }

            BigOutlinedButton(
                text = stringResource(R.string.action_open_ar),
                icon = Icons.Filled.ViewInAr,
                onClick = onOpenAr,
            )
        }
    }
}

@Composable
private fun GuidanceContent(state: CompassUiState) {
    val distance = state.distanceM ?: return
    val distanceText = formatDistance(distance)

    if (state.arrived) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = SuccessGreen,
            modifier = Modifier.size(160.dp),
        )
        Text(
            stringResource(R.string.find_arrived),
            style = MaterialTheme.typography.headlineMedium,
            color = SuccessGreen,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    } else {
        val rotation = state.arrowRotationDeg
        if (rotation != null) {
            GuidanceArrow(rotationDeg = rotation, description = stringResource(R.string.cd_arrow, distanceText))
        } else {
            // No compass on this phone: give an absolute direction instead of an arrow.
            Icon(Icons.Filled.ExploreOff, contentDescription = null, modifier = Modifier.size(80.dp))
            val bearing = state.bearingDeg ?: 0.0
            Text(
                stringResource(R.string.find_no_compass, cardinalName(bearing), bearing.toInt()),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }

    Text(distanceText, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
    state.accuracyM?.let {
        Text(stringResource(R.string.find_gps_accuracy, it.toInt()), style = MaterialTheme.typography.bodyLarge)
    }
    if (state.needsCalibration) {
        Text(
            stringResource(R.string.find_calibrate),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.size(8.dp))
}

/**
 * Big arrow drawn with Canvas. The rotation is animated along the shortest path,
 * so going from 350° to 10° turns 20° instead of spinning 340° backwards.
 */
@Composable
private fun GuidanceArrow(rotationDeg: Float, description: String) {
    val animated = remember { Animatable(rotationDeg) }
    LaunchedEffect(rotationDeg) {
        val target = animated.value + GeoMath.shortestDelta(animated.value, rotationDeg)
        animated.animateTo(target, tween(durationMillis = 200))
    }
    val arrowColor = MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outline

    Canvas(
        modifier = Modifier
            .size(260.dp)
            .semantics { contentDescription = description },
    ) {
        val r = size.minDimension / 2
        drawCircle(ringColor, radius = r - 4.dp.toPx(), style = Stroke(width = 3.dp.toPx()))
        rotate(animated.value) {
            val cx = center.x
            val cy = center.y
            val arrow = Path().apply {
                moveTo(cx, cy - r * 0.85f)                // tip
                lineTo(cx + r * 0.45f, cy + r * 0.05f)
                lineTo(cx + r * 0.16f, cy + r * 0.05f)
                lineTo(cx + r * 0.16f, cy + r * 0.65f)
                lineTo(cx - r * 0.16f, cy + r * 0.65f)
                lineTo(cx - r * 0.16f, cy + r * 0.05f)
                lineTo(cx - r * 0.45f, cy + r * 0.05f)
                close()
            }
            drawPath(arrow, arrowColor)
            drawCircle(ringColor, radius = 4.dp.toPx(), center = Offset(cx, cy - r * 0.92f))
        }
    }
}
