package com.parkar.app.indoor

import com.google.ar.core.Anchor
import com.google.ar.core.AugmentedImage
import com.google.ar.core.Frame
import com.google.ar.core.TrackingState
import com.parkar.app.ar.ArMath
import com.parkar.app.ar.GroundArrow
import com.parkar.app.ar.WorldPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class IndoorArState(
    val cameraTracking: Boolean = false,
    /** Pillar whose marker is currently seen (or was seen last). */
    val currentPillar: Pillar? = null,
    val markerVisibleNow: Boolean = false,
    val route: IndoorRoute? = null,
    /** Arrow anchored on the marker, pointing to the car's pillar (null if wrong level). */
    val arrow: GroundArrow? = null,
    /** Car pillar position in the AR world (pin), when on the same level and not too far. */
    val pinPosition: WorldPoint? = null,
)

/**
 * Marker-based indoor navigation (ARCore Augmented Images).
 *
 * When a pillar marker is tracked we know exactly which pillar the user stands at. The parking
 * layout gives the vector from this pillar to the car's pillar. To draw it in AR we need to know
 * how the marker is oriented in the AR world: the marker's pose gives its facing direction, and
 * the layout tells which way that marker faces on the plan. The difference rotates the plan
 * vector into the AR world.
 */
class IndoorNavigator {

    private val _state = MutableStateFlow(IndoorArState())
    val state: StateFlow<IndoorArState> = _state.asStateFlow()

    private var anchor: Anchor? = null
    private var anchoredMarker: String? = null
    private var lastEmitNs = 0L

    /**
     * @param carPillarName marker of the car's pillar, or null in "pick a pillar" mode (save screen).
     */
    fun update(frame: Frame, layout: ParkingLayout, carPillarName: String?) {
        if (frame.camera.trackingState != TrackingState.TRACKING) {
            emit(_state.value.copy(cameraTracking = false, markerVisibleNow = false))
            return
        }

        // Newest fully-tracked marker this frame (FULL_TRACKING = really in view, not extrapolated).
        val seen = frame.getUpdatedTrackables(AugmentedImage::class.java).firstOrNull {
            it.trackingState == TrackingState.TRACKING &&
                it.trackingMethod == AugmentedImage.TrackingMethod.FULL_TRACKING &&
                layout.pillar(it.name) != null
        }
        if (seen != null && seen.name != anchoredMarker) {
            // New pillar: anchor on the marker so the arrow stays glued to it.
            runCatching { anchor?.detach() } // may throw if the session is already closed
            anchor = seen.createAnchor(seen.centerPose)
            anchoredMarker = seen.name
        }

        val currentAnchor = anchor
        val pillar = anchoredMarker?.let { layout.pillar(it) }
        if (currentAnchor == null || pillar == null || currentAnchor.trackingState != TrackingState.TRACKING) {
            emit(IndoorArState(cameraTracking = true, currentPillar = pillar, markerVisibleNow = seen != null))
            return
        }

        val carPillar = carPillarName?.let { layout.pillar(it) }
        if (carPillar == null) {
            emit(IndoorArState(cameraTracking = true, currentPillar = pillar, markerVisibleNow = seen != null))
            return
        }
        val route = IndoorRoute.between(pillar, carPillar)
        if (!route.sameLevel) {
            emit(IndoorArState(true, pillar, seen != null, route, arrow = null, pinPosition = null))
            return
        }

        // --- Marker orientation in the AR world ---
        val pose = currentAnchor.pose
        val normal = pose.yAxis // out of the printed image
        val isOnWall = abs(normal[1]) < 0.7f
        // Wall marker: it faces where its normal points. Flat marker: use the direction of its bottom edge (+Z).
        val ref = if (isOnWall) normal else pose.zAxis
        val markerYaw = ArMath.yawOf(ref[0], ref[2])

        // Plan direction -> AR direction: rotate by the difference between the two "facing" angles.
        val yaw = ArMath.normalize(markerYaw + (route.planBearingDeg - pillar.facingDeg).toFloat())
        val (dx, dz) = ArMath.directionOf(yaw)

        // Arrow just in front of the marker (wall) or on top of it (table).
        val out = if (isOnWall) 0.25f else 0.0f
        val arrow = GroundArrow(
            x = pose.tx() + normal[0] * out,
            y = pose.ty() + if (isOnWall) -0.25f else 0.03f,
            z = pose.tz() + normal[2] * out,
            yawDeg = yaw,
        )
        val d = route.distanceM.toFloat()
        val floorY = if (isOnWall) pose.ty() - 1.2f else pose.ty()
        val pin = if (d in 1f..40f) WorldPoint(pose.tx() + dx * d, floorY, pose.tz() + dz * d) else null

        emit(IndoorArState(true, pillar, seen != null, route, arrow, pin))
    }

    /** Forget the current pillar (e.g. the user wants to scan another one). */
    fun reset() {
        runCatching { anchor?.detach() } // may throw if the session is already closed
        anchor = null
        anchoredMarker = null
        _state.value = IndoorArState()
    }

    private fun emit(newState: IndoorArState) {
        val now = System.nanoTime()
        if (now - lastEmitNs < 50_000_000L && newState.currentPillar == _state.value.currentPillar) return
        lastEmitNs = now
        _state.value = newState
    }

    fun release() = reset()
}
