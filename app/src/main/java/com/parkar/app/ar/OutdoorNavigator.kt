package com.parkar.app.ar

import android.location.Location
import com.google.ar.core.Anchor
import com.google.ar.core.Earth
import com.google.ar.core.Frame
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.VpsAvailability
import com.parkar.app.location.GeoMath
import com.parkar.app.routing.RouteFollower
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which technique currently computes the direction to the car (shown on screen). */
enum class NavMode {
    /** Waiting for AR tracking / GPS / compass. */
    STARTING,
    /** ARCore Geospatial API (VPS): Earth anchor at the car, centimeter-level heading. */
    GEOSPATIAL,
    /** Fallback: GPS distance/bearing + compass heading, mapped into the AR world. */
    GPS_COMPASS,
}

/** Everything the AR screen needs to draw, recomputed every frame. */
data class OutdoorArState(
    val mode: NavMode = NavMode.STARTING,
    val cameraTracking: Boolean = false,
    val groundFound: Boolean = false,
    val distanceM: Double? = null,
    val arrows: List<GroundArrow> = emptyList(),
    /** Geospatial mode: anchor created at the car's GPS coordinates. */
    val earthAnchor: Anchor? = null,
    /** Fallback mode: estimated car position in the AR world (only when close enough). */
    val pinPosition: WorldPoint? = null,
    val vpsAvailable: Boolean? = null,
    val earthStatus: String = "-",
    val geoHorizontalAccuracyM: Double? = null,
    /** True when the arrows follow the OpenStreetMap walking route (not a straight line). */
    val followingRoute: Boolean = false,
)

/**
 * Markerless outdoor navigation logic. Called on every AR frame from the render thread, so it
 * must stay fast: no allocation-heavy work, no I/O.
 *
 * 1. If the Geospatial API is tracking well (VPS), we create an Earth anchor at the car's
 *    latitude/longitude and compute the direction from ARCore's own world coordinates.
 * 2. Otherwise we fall back to GPS + compass: bearing to the car minus the phone heading gives
 *    the direction relative to where the camera looks; we turn it into an AR world direction.
 * In both cases arrows are laid on the detected ground plane in front of the user.
 */
class OutdoorNavigator {

    private val _state = MutableStateFlow(OutdoorArState())
    val state: StateFlow<OutdoorArState> = _state.asStateFlow()

    private var earthAnchor: Anchor? = null
    private var vpsAvailable: Boolean? = null
    private var vpsRequested = false

    /** Smoothed difference between the compass heading and the AR camera yaw (fallback mode). */
    private var compassToWorldOffset: Float? = null
    private var lastEmitNs = 0L

    fun update(
        session: Session,
        frame: Frame,
        carLat: Double,
        carLng: Double,
        gps: Location?,
        /** Heading of the camera direction, degrees from true north (null = no compass). */
        compassHeading: Float?,
        /**
         * Street routing (OpenStreetMap): the point to walk toward now, on the walking route.
         * Null = no route (setting off, offline, or close to the car): point straight at the car.
         */
        steer: RouteFollower.Steer? = null,
    ) {
        // Where the arrows point: the next point on the walking route, or the car itself.
        val targetLat = steer?.target?.lat ?: carLat
        val targetLng = steer?.target?.lng ?: carLng
        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) {
            emit(_state.value.copy(cameraTracking = false, arrows = emptyList()))
            return
        }
        val camPose = camera.displayOrientedPose
        val camYaw = ArMath.cameraYaw(camPose)
        val ground = ArMath.groundHeight(session, camPose.ty())
        val groundY = ground ?: (camPose.ty() - 1.4f) // average phone height when no plane yet

        // Ask once whether Google has VPS coverage here (Street View based localisation).
        val earth: Earth? = session.earth
        if (earth != null && !vpsRequested && gps != null) {
            vpsRequested = true
            session.checkVpsAvailabilityAsync(gps.latitude, gps.longitude) { availability ->
                vpsAvailable = availability == VpsAvailability.AVAILABLE
            }
        }

        // ---------- 1. Geospatial (VPS) ----------
        val geoPose = if (earth != null && earth.trackingState == TrackingState.TRACKING) earth.cameraGeospatialPose else null
        val geospatialGood = geoPose != null &&
            vpsAvailable != false &&
            geoPose.horizontalAccuracy < GEO_MAX_HORIZONTAL_ERROR_M &&
            geoPose.orientationYawAccuracy < GEO_MAX_YAW_ERROR_DEG

        if (earth != null && geoPose != null && geospatialGood) {
            val carAltitude = geoPose.altitude - PHONE_HEIGHT_M
            if (earthAnchor == null) {
                earthAnchor = earth.createAnchor(carLat, carLng, carAltitude, 0f, 0f, 0f, 1f)
            }
            // Target position in AR world coordinates, straight from ARCore.
            val targetPose = earth.getPose(targetLat, targetLng, carAltitude, 0f, 0f, 0f, 1f)
            val yaw = ArMath.yawOf(targetPose.tx() - camPose.tx(), targetPose.tz() - camPose.tz())
            val distance = steer?.remainingM
                ?: GeoMath.distanceMeters(geoPose.latitude, geoPose.longitude, carLat, carLng)
            emit(
                OutdoorArState(
                    mode = NavMode.GEOSPATIAL,
                    cameraTracking = true,
                    groundFound = ground != null,
                    distanceM = distance,
                    arrows = ArMath.groundArrows(camPose, groundY, yaw, distance.toFloat()),
                    earthAnchor = earthAnchor,
                    vpsAvailable = vpsAvailable,
                    earthStatus = "${earth.earthState.name} / ${earth.trackingState.name}",
                    geoHorizontalAccuracyM = geoPose.horizontalAccuracy,
                    followingRoute = steer != null,
                ),
            )
            return
        }

        // ---------- 2. Fallback: GPS + compass ----------
        if (gps == null || compassHeading == null) {
            emit(
                _state.value.copy(
                    mode = NavMode.STARTING,
                    cameraTracking = true,
                    groundFound = ground != null,
                    arrows = emptyList(),
                    earthStatus = earth?.let { "${it.earthState.name} / ${it.trackingState.name}" } ?: "OFF",
                ),
            )
            return
        }
        // The compass says where the camera looks in the real world; ARCore says where it looks in
        // the AR world. Their difference converts any real bearing into an AR yaw. We smooth it a
        // lot: ARCore's yaw is stable, the compass is noisy.
        val rawOffset = compassHeading - camYaw
        compassToWorldOffset = GeoMath.smoothAngle(compassToWorldOffset, ArMath.normalize(rawOffset), 0.05f)
        val offset = compassToWorldOffset!!
        val bearing = GeoMath.bearingDegrees(gps.latitude, gps.longitude, targetLat, targetLng).toFloat()
        val yaw = ArMath.normalize(bearing - offset)
        val straightToCar = GeoMath.distanceMeters(gps.latitude, gps.longitude, carLat, carLng)
        val distance = steer?.remainingM ?: straightToCar

        // Show the pin over the estimated car position once it is close enough to be visible.
        val pin = if (straightToCar < PIN_MAX_DISTANCE_M) {
            val carYaw = ArMath.normalize(GeoMath.bearingDegrees(gps.latitude, gps.longitude, carLat, carLng).toFloat() - offset)
            val (dx, dz) = ArMath.directionOf(carYaw)
            WorldPoint(camPose.tx() + dx * straightToCar.toFloat(), groundY, camPose.tz() + dz * straightToCar.toFloat())
        } else {
            null
        }
        emit(
            OutdoorArState(
                mode = NavMode.GPS_COMPASS,
                cameraTracking = true,
                groundFound = ground != null,
                distanceM = distance,
                arrows = ArMath.groundArrows(camPose, groundY, yaw, distance.toFloat()),
                pinPosition = pin,
                vpsAvailable = vpsAvailable,
                earthStatus = earth?.let { "${it.earthState.name} / ${it.trackingState.name}" } ?: "OFF",
                geoHorizontalAccuracyM = geoPose?.horizontalAccuracy,
                followingRoute = steer != null,
            ),
        )
    }

    /** Limit Compose updates to ~20 per second: smooth enough, and cheap. */
    private fun emit(newState: OutdoorArState) {
        val now = System.nanoTime()
        if (now - lastEmitNs < 50_000_000L && newState.mode == _state.value.mode) return
        lastEmitNs = now
        _state.value = newState
    }

    /** Release ARCore resources (called when the session is destroyed). */
    fun release() {
        runCatching { earthAnchor?.detach() } // may throw if the session is already closed
        earthAnchor = null
        vpsRequested = false
        compassToWorldOffset = null
        _state.value = OutdoorArState()
    }

    private companion object {
        const val GEO_MAX_HORIZONTAL_ERROR_M = 10.0
        const val GEO_MAX_YAW_ERROR_DEG = 15.0
        const val PHONE_HEIGHT_M = 1.4
        const val PIN_MAX_DISTANCE_M = 40.0
    }
}
