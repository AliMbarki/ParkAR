package com.parkar.app.ui.compass

import android.hardware.GeomagneticField
import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.feedback.ProximityVibrator
import com.parkar.app.location.GeoMath
import com.parkar.app.location.HeadingReading
import com.parkar.app.location.HeadingSensor
import com.parkar.app.location.LocationTracker
import com.parkar.app.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CompassUiState(
    val spotLoaded: Boolean = false,
    val spot: ParkingSpot? = null,
    val hasPermission: Boolean = true,
    val locationEnabled: Boolean = true,
    val locationError: Boolean = false,
    val compassAvailable: Boolean = true,
    val needsCalibration: Boolean = false,
    val accuracyM: Float? = null,
    val distanceM: Double? = null,
    /** Direction to the car, degrees from true north. */
    val bearingDeg: Double? = null,
    /** Where the phone points, degrees from true north (null without compass). */
    val headingDeg: Float? = null,
    val arrived: Boolean = false,
    val vibrationEnabled: Boolean = true,
) {
    /** Angle to draw the arrow on screen: 0 = straight ahead, 90 = turn right. */
    val arrowRotationDeg: Float?
        get() = if (bearingDeg != null && headingDeg != null) GeoMath.normalize(bearingDeg.toFloat() - headingDeg) else null
}

/** Environment checks refreshed on each resume. */
private data class Environment(
    val hasPermission: Boolean,
    val locationEnabled: Boolean,
    val locationError: Boolean = false,
)

/**
 * 2D "Find my car" (week 1 safety net, and the GPS + compass fallback of the AR screen):
 * distance (haversine) and bearing from the current GPS fix to the car, minus the device heading.
 */
@HiltViewModel
class CompassViewModel @Inject constructor(
    repository: ParkingRepository,
    private val locationTracker: LocationTracker,
    private val headingSensor: HeadingSensor,
    private val vibrator: ProximityVibrator,
    private val settings: AppSettings,
) : ViewModel() {

    private val location = MutableStateFlow<Location?>(null)
    private val heading = MutableStateFlow<HeadingReading?>(null)
    private val environment = MutableStateFlow(Environment(hasPermission = true, locationEnabled = true))

    /** Hysteresis so "arrived" doesn't flicker when GPS jumps around the 5 m threshold. */
    private var arrivedLatched = false

    val state: StateFlow<CompassUiState> = combine(
        repository.activeSpot.map { SpotLoad(it) },
        location,
        heading,
        environment,
        settings.vibrationEnabled,
    ) { spotLoad, loc, head, env, vibration ->
        val spot = spotLoad.spot
        var distance: Double? = null
        var bearing: Double? = null
        var trueHeading: Float? = null
        if (spot != null && loc != null) {
            distance = GeoMath.distanceMeters(loc.latitude, loc.longitude, spot.latitude, spot.longitude)
            bearing = GeoMath.bearingDegrees(loc.latitude, loc.longitude, spot.latitude, spot.longitude)
            arrivedLatched = if (arrivedLatched) distance < ProximityVibrator.ARRIVAL_DISTANCE_M * 2
            else distance < ProximityVibrator.ARRIVAL_DISTANCE_M
        }
        if (head != null) {
            // The sensor gives magnetic north; GPS bearings use true north. Correct with the local declination.
            val declination = loc?.let {
                GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis())
                    .declination
            } ?: 0f
            trueHeading = GeoMath.normalize(head.magneticHeadingDeg + declination)
        }
        CompassUiState(
            spotLoaded = true,
            spot = spot,
            hasPermission = env.hasPermission,
            locationEnabled = env.locationEnabled,
            locationError = env.locationError,
            compassAvailable = headingSensor.isAvailable,
            needsCalibration = head?.needsCalibration == true,
            accuracyM = loc?.accuracy,
            distanceM = distance,
            bearingDeg = bearing,
            headingDeg = trueHeading,
            arrived = distance != null && arrivedLatched,
            vibrationEnabled = vibration,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CompassUiState())

    private var locationJob: Job? = null
    private var headingJob: Job? = null
    private var vibrationJob: Job? = null

    fun onResume(hasPermission: Boolean) {
        onPause()
        val enabled = locationTracker.isLocationEnabled()
        environment.value = Environment(hasPermission, enabled)
        if (hasPermission && enabled) {
            locationJob = viewModelScope.launch {
                locationTracker.locationUpdates()
                    .catch { environment.value = environment.value.copy(locationError = true) }
                    .collect { location.value = it }
            }
        }
        headingJob = viewModelScope.launch {
            headingSensor.headingUpdates().collect { heading.value = it }
        }
        vibrationJob = viewModelScope.launch { vibrationLoop() }
    }

    fun onPause() {
        locationJob?.cancel()
        headingJob?.cancel()
        vibrationJob?.cancel()
    }

    fun setVibrationEnabled(enabled: Boolean) = settings.setVibrationEnabled(enabled)

    /** Pulses faster as the distance shrinks; one long pulse on arrival. */
    private suspend fun vibrationLoop() {
        var arrivalPulseDone = false
        while (viewModelScope.isActive) {
            val s = state.value
            val distance = s.distanceM
            if (distance == null || !s.vibrationEnabled) {
                delay(500)
                continue
            }
            if (s.arrived) {
                if (!arrivalPulseDone) vibrator.arrivalPulse()
                arrivalPulseDone = true
                delay(1_000)
                continue
            }
            arrivalPulseDone = false
            vibrator.shortPulse()
            delay(ProximityVibrator.pulseIntervalMs(distance))
        }
    }

    /** Wrapper so we can tell "not loaded yet" apart from "no active spot". */
    private data class SpotLoad(val spot: ParkingSpot?)
}
