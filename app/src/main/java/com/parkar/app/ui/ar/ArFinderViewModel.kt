package com.parkar.app.ui.ar

import android.content.Context
import android.hardware.GeomagneticField
import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.parkar.app.BuildConfig
import com.parkar.app.ai.AiState
import com.parkar.app.ai.CarFinderAnalyzer
import com.parkar.app.ar.ArMath
import com.parkar.app.ar.ArPerformance
import com.parkar.app.ar.OutdoorArState
import com.parkar.app.ar.OutdoorNavigator
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.feedback.ProximityVibrator
import com.parkar.app.location.GeoMath
import com.parkar.app.location.HeadingSensor
import com.parkar.app.location.LocationTracker
import com.parkar.app.routing.GeoPoint
import com.parkar.app.routing.OsmRouting
import com.parkar.app.routing.RouteFollower
import com.parkar.app.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Numbers shown by the debug overlay (Settings > Show debug info). */
data class ArDebugInfo(
    val renderFps: Float = 0f,
    val trackingState: String = "-",
    val earthState: String = "-",
    val planes: Int = 0,
)

/**
 * "Find my car" in AR, outdoors (markerless): ground arrows + 3D pin + AI car highlighting.
 * The AR callbacks ([onFrame], [configureSession]) come from SceneView on the main thread.
 */
@HiltViewModel
class ArFinderViewModel @Inject constructor(
    @ApplicationContext context: Context,
    repository: ParkingRepository,
    private val locationTracker: LocationTracker,
    private val headingSensor: HeadingSensor,
    private val vibrator: ProximityVibrator,
    private val settings: AppSettings,
) : ViewModel() {

    val spot: StateFlow<ParkingSpot?> = repository.activeSpot
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val navigator = OutdoorNavigator()
    val nav: StateFlow<OutdoorArState> = navigator.state

    private val analyzer = CarFinderAnalyzer(context) { vibrator.successPattern() }
    val ai: StateFlow<AiState> = analyzer.state

    val aiEnabled = settings.aiDetectionEnabled
    val showDebug = settings.showDebug
    val vibrationEnabled = settings.vibrationEnabled
    /** Optional "Walking route (OpenStreetMap)" card when the car is far away. */
    val walkingRouteEnabled = settings.walkingRouteEnabled

    private val _debug = MutableStateFlow(ArDebugInfo())
    val debug: StateFlow<ArDebugInfo> = _debug.asStateFlow()

    private val _trackingFailure = MutableStateFlow<TrackingFailureReason?>(null)
    val trackingFailure: StateFlow<TrackingFailureReason?> = _trackingFailure.asStateFlow()

    /** False until the first AR frame: lets the screen detect "AR never starts". */
    private val _hasFrames = MutableStateFlow(false)
    val hasFrames: StateFlow<Boolean> = _hasFrames.asStateFlow()

    private val _sessionError = MutableStateFlow<String?>(null)
    val sessionError: StateFlow<String?> = _sessionError.asStateFlow()

    /** Geospatial is only used with an API key AND on a supported device. */
    private val _geospatialEnabled = MutableStateFlow(false)
    val geospatialEnabled: StateFlow<Boolean> = _geospatialEnabled.asStateFlow()

    private val _arrived = MutableStateFlow(false)
    val arrived: StateFlow<Boolean> = _arrived.asStateFlow()

    private var gps: Location? = null
    private var compassHeading: Float? = null
    private val fps = ArMath.FpsCounter()
    private var lastDebugMs = 0L
    private var jobs = emptyList<Job>()

    init {
        viewModelScope.launch {
            spot.collect { analyzer.savedPlate = it?.plate }
        }
        viewModelScope.launch {
            settings.aiDetectionEnabled.collect { enabled ->
                analyzer.enabled = enabled
                if (enabled) analyzer.start()
            }
        }
    }

    // ---------- AR session callbacks ----------

    fun configureSession(session: Session, config: Config) {
        val geoSupported = runCatching { session.isGeospatialModeSupported(Config.GeospatialMode.ENABLED) }
            .getOrDefault(false)
        val useGeo = BuildConfig.HAS_ARCORE_API_KEY && geoSupported
        config.geospatialMode = if (useGeo) Config.GeospatialMode.ENABLED else Config.GeospatialMode.DISABLED
        _geospatialEnabled.value = useGeo
        ArPerformance.applyLightweightConfig(config)
    }

    fun onFrame(session: Session, frame: Frame) {
        fps.tick()
        if (!_hasFrames.value) _hasFrames.value = true
        val car = spot.value ?: return
        navigator.update(session, frame, car.latitude, car.longitude, gps, compassHeading, steerTowardCar(car))
        // The AI only matters near the car: far away it would just burn battery and slow AR down.
        val distance = nav.value.distanceM
        if (distance == null || distance < AI_MAX_DISTANCE_M) analyzer.onFrame(frame)
        updateArrival()

        val now = System.currentTimeMillis()
        if (now - lastDebugMs > 500) {
            lastDebugMs = now
            _debug.value = ArDebugInfo(
                renderFps = fps.fps,
                trackingState = frame.camera.trackingState.name,
                earthState = nav.value.earthStatus,
                planes = session.getAllTrackables(com.google.ar.core.Plane::class.java).size,
            )
        }
    }

    // ---------- Street routing (OpenStreetMap): arrows follow the streets ----------

    enum class RouteStatus { OFF, LOADING, FOLLOWING, UNAVAILABLE }

    private val _routeStatus = MutableStateFlow(RouteStatus.OFF)
    val routeStatus: StateFlow<RouteStatus> = _routeStatus.asStateFlow()

    private var follower: RouteFollower? = null
    private var routeJob: Job? = null
    private var lastRouteRequestMs = 0L

    /**
     * Where the arrows should point now: a point ~20 m ahead on the walking route.
     * Null = point straight at the car (routing off, no route yet / offline, or the car is close).
     */
    private fun steerTowardCar(car: ParkingSpot): RouteFollower.Steer? {
        if (!settings.streetRoutingEnabled.value) {
            _routeStatus.value = RouteStatus.OFF
            return null
        }
        val here = gps ?: return null
        val position = GeoPoint(here.latitude, here.longitude)
        val straight = GeoMath.distanceMeters(here.latitude, here.longitude, car.latitude, car.longitude)
        if (straight < STRAIGHT_LINE_BELOW_M) return null // last metres: straight to the car (AR + AI take over)

        val current = follower
        if (current == null) {
            requestRoute(position, GeoPoint(car.latitude, car.longitude))
            return null
        }
        val steer = current.steer(position)
        // Took another street? Ask for a new route (at most every 15 s).
        if (steer.offRouteM > OFF_ROUTE_M) requestRoute(position, GeoPoint(car.latitude, car.longitude))
        return steer
    }

    private fun requestRoute(from: GeoPoint, to: GeoPoint) {
        val now = System.currentTimeMillis()
        if (routeJob?.isActive == true || now - lastRouteRequestMs < ROUTE_RETRY_MS) return
        lastRouteRequestMs = now
        if (follower == null) _routeStatus.value = RouteStatus.LOADING
        routeJob = viewModelScope.launch {
            val route = OsmRouting.walkingRoute(from, to)
            if (route != null) {
                follower = RouteFollower(route)
                _routeStatus.value = RouteStatus.FOLLOWING
            } else if (follower == null) {
                _routeStatus.value = RouteStatus.UNAVAILABLE // offline: straight line, retried later
            }
        }
    }

    fun onTrackingFailure(reason: TrackingFailureReason?) {
        _trackingFailure.value = reason?.takeIf { it != TrackingFailureReason.NONE }
    }

    fun onSessionFailed(e: Exception) {
        _sessionError.value = e.message ?: e.javaClass.simpleName
    }

    fun onSessionDestroyed() = navigator.release()

    // ---------- Sensors (only while the screen is visible) ----------

    fun onResume() {
        onPause()
        val list = mutableListOf<Job>()
        if (locationTracker.hasPermission() && locationTracker.isLocationEnabled()) {
            list += viewModelScope.launch {
                locationTracker.locationUpdates().catch { }.collect { gps = it }
            }
        }
        list += viewModelScope.launch {
            headingSensor.headingUpdates(upright = true).collect { reading ->
                compassHeading = toTrueNorth(reading.magneticHeadingDeg, gps)
            }
        }
        list += viewModelScope.launch {
            vibrator.runProximityLoop(
                distance = { nav.value.distanceM },
                arrived = { _arrived.value },
                enabled = { vibrationEnabled.value },
            )
        }
        jobs = list
    }

    fun onPause() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
    }

    fun setAiEnabled(enabled: Boolean) = settings.setAiDetectionEnabled(enabled)

    /** Latest GPS fix, used as the start of the walking route. */
    fun currentGps(): Location? = gps

    /** Arrived under 5 m; leave the "arrived" state only beyond 10 m (no flicker). */
    private fun updateArrival() {
        val d = nav.value.distanceM ?: return
        _arrived.value = if (_arrived.value) d < ProximityVibrator.ARRIVAL_DISTANCE_M * 2 else d < ProximityVibrator.ARRIVAL_DISTANCE_M
    }

    private fun toTrueNorth(magnetic: Float, location: Location?): Float {
        val declination = location?.let {
            GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination
        } ?: 0f
        return GeoMath.normalize(magnetic + declination)
    }

    private companion object {
        /** Run the car detector only within this distance of the car. */
        const val AI_MAX_DISTANCE_M = 80.0
        /** Closer than this, the arrows point straight at the car. */
        const val STRAIGHT_LINE_BELOW_M = 25.0
        /** Further than this from the route = the user took another way: new route. */
        const val OFF_ROUTE_M = 40.0
        const val ROUTE_RETRY_MS = 15_000L
    }

    override fun onCleared() {
        onPause()
        analyzer.close()
        navigator.release()
    }
}
