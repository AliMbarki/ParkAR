package com.parkar.app.ui.ar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.ar.core.Anchor
import com.google.ar.core.TrackingFailureReason
import com.parkar.app.R
import com.parkar.app.ai.AiState
import com.parkar.app.ar.ArMath
import com.parkar.app.ar.GroundArrow
import com.parkar.app.ar.WorldPoint
import io.github.sceneview.model.ModelInstance
import com.parkar.app.ui.theme.SuccessGreen
import io.github.sceneview.ar.ARCoreAvailability
import io.github.sceneview.ar.ARSceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale

// ------------------------------------------------------------------------------------------
// 3D content (superimposition): arrows on the ground and a pin over the car.
// ------------------------------------------------------------------------------------------

/** One arrow model per arrow position (a model instance can only be in the scene once). */
@Composable
fun ARSceneScope.GroundArrows(arrows: List<GroundArrow>, instances: List<ModelInstance?>) {
    arrows.forEachIndexed { i, arrow ->
        val instance = instances.getOrNull(i) ?: return@forEachIndexed
        ModelNode(
            modelInstance = instance,
            position = Position(arrow.x, arrow.y, arrow.z),
            rotation = Rotation(0f, ArMath.modelRotationY(arrow.yawDeg), 0f),
            scale = Scale(1f),
        )
    }
}

/** Pin standing at a world position. It grows with distance so it stays visible far away. */
@Composable
fun ARSceneScope.WorldPin(position: WorldPoint, distanceM: Double?, instance: ModelInstance?) {
    val model = instance ?: return
    ModelNode(
        modelInstance = model,
        position = Position(position.x, position.y, position.z),
        scale = Scale(pinScale(distanceM)),
    )
}

/** Pin attached to an ARCore anchor (Geospatial Earth anchor). */
@Composable
fun ARSceneScope.AnchoredPin(anchor: Anchor, distanceM: Double?, instance: ModelInstance?) {
    val model = instance ?: return
    AnchorNode(anchor = anchor) {
        ModelNode(modelInstance = model, scale = Scale(pinScale(distanceM)))
    }
}

private fun pinScale(distanceM: Double?): Float = ((distanceM ?: 5.0) / 6.0).toFloat().coerceIn(1f, 8f)

// ------------------------------------------------------------------------------------------
// 2D overlays drawn on top of the camera view.
// ------------------------------------------------------------------------------------------

/** AI result: light outline over every detected vehicle, green + label on the user's car. */
@Composable
fun VehicleBoxesOverlay(ai: AiState, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val yourCar = stringResource(R.string.ai_your_car)
    Canvas(modifier.fillMaxSize()) {
        ai.overlays.forEach { o ->
            val color = if (o.isUserCar) SuccessGreen else Color(0xCCDDDDDD)
            val stroke = if (o.isUserCar) 6.dp.toPx() else 2.dp.toPx()
            drawRect(
                color = color,
                topLeft = Offset(o.viewBox.left, o.viewBox.top),
                size = Size(o.viewBox.width(), o.viewBox.height()),
                style = Stroke(width = stroke),
            )
            val label = if (o.isUserCar) yourCar else "${o.label} ${(o.score * 100).toInt()}%"
            val text = measurer.measure(
                label,
                TextStyle(
                    color = if (o.isUserCar) Color.White else Color.Black,
                    fontSize = if (o.isUserCar) 18.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            val y = (o.viewBox.top - text.size.height - 4.dp.toPx()).coerceAtLeast(0f)
            drawRect(color, Offset(o.viewBox.left, y), Size(text.size.width + 12.dp.toPx(), text.size.height.toFloat()))
            drawText(text, topLeft = Offset(o.viewBox.left + 6.dp.toPx(), y))
        }
    }
}

/** Semi-transparent dark card for readable text over any camera image. */
@Composable
fun ArInfoCard(
    modifier: Modifier = Modifier,
    background: Color = Color(0xCC000000),
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .background(background, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
fun ArBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onClick = onBack, modifier = modifier.size(52.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
    }
}

/** Big white text with a dark card behind it. */
@Composable
fun ArHeadline(text: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    ArInfoCard(modifier) {
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun ArHint(text: String, modifier: Modifier = Modifier) {
    ArInfoCard(modifier) {
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** Debug overlay: one line per measurement (FPS, inference time, tracking state...). */
@Composable
fun DebugPanel(lines: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Color(0xAA000000), RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        lines.forEach { Text(it, color = Color(0xFF7CFC00), fontSize = 12.sp) }
    }
}

/** "This is your car!" banner. */
@Composable
fun UserCarBanner(modifier: Modifier = Modifier) {
    ArInfoCard(modifier.fillMaxWidth(), background = SuccessGreen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ai_this_is_your_car),
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Message when AR cannot run: SceneView reports why ([availability]), or nothing arrives at all
 * ([notStarting], after a timeout). Null = no problem.
 */
@Composable
fun arProblemText(availability: ARCoreAvailability?, notStarting: Boolean): String? = when (availability) {
    ARCoreAvailability.Unsupported -> stringResource(R.string.ar_unsupported)
    ARCoreAvailability.NotInstalled -> stringResource(R.string.ar_not_installed)
    ARCoreAvailability.NeedsUpdate -> stringResource(R.string.ar_needs_update)
    ARCoreAvailability.CheckFailed -> stringResource(R.string.ar_check_failed)
    ARCoreAvailability.SessionFailed -> stringResource(R.string.ar_session_failed)
    null -> if (notStarting) stringResource(R.string.ar_not_starting) else null
}

/** Human message for an ARCore tracking problem. */
@Composable
fun trackingFailureText(reason: TrackingFailureReason): String = stringResource(
    when (reason) {
        TrackingFailureReason.INSUFFICIENT_LIGHT -> R.string.ar_track_light
        TrackingFailureReason.EXCESSIVE_MOTION -> R.string.ar_track_motion
        TrackingFailureReason.INSUFFICIENT_FEATURES -> R.string.ar_track_features
        TrackingFailureReason.CAMERA_UNAVAILABLE -> R.string.ar_track_camera
        else -> R.string.ar_track_generic
    },
)
