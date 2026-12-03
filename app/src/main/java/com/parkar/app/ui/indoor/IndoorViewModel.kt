package com.parkar.app.ui.indoor

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.parkar.app.ai.AiState
import com.parkar.app.ai.CarFinderAnalyzer
import com.parkar.app.ar.ArMath
import com.parkar.app.ar.ArPerformance
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.feedback.ProximityVibrator
import com.parkar.app.indoor.IndoorArState
import com.parkar.app.indoor.IndoorNavigator
import com.parkar.app.indoor.MarkerRepository
import com.parkar.app.settings.AppSettings
import com.parkar.app.ui.ar.ArDebugInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Indoor finder (marker-based tracking with ARCore Augmented Images).
 * Same screen in two modes: FIND (guide to the car's pillar) and PICK (save screen: which pillar am I at?).
 */
@HiltViewModel
class IndoorViewModel @Inject constructor(
    @ApplicationContext context: Context,
    repository: ParkingRepository,
    private val markerRepository: MarkerRepository,
    private val vibrator: ProximityVibrator,
    private val settings: AppSettings,
) : ViewModel() {

    val spot: StateFlow<ParkingSpot?> = repository.activeSpot
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val markers: StateFlow<MarkerRepository.LoadState> = markerRepository.state

    private val navigator = IndoorNavigator()
    val nav: StateFlow<IndoorArState> = navigator.state

    private val analyzer = CarFinderAnalyzer(context) { vibrator.successPattern() }
    val ai: StateFlow<AiState> = analyzer.state
    val aiEnabled = settings.aiDetectionEnabled
    val showDebug = settings.showDebug

    private val _debug = MutableStateFlow(ArDebugInfo())
    val debug: StateFlow<ArDebugInfo> = _debug.asStateFlow()
    private val _trackingFailure = MutableStateFlow<TrackingFailureReason?>(null)
    val trackingFailure: StateFlow<TrackingFailureReason?> = _trackingFailure.asStateFlow()
    /** False until the first AR frame: lets the screen detect "AR never starts". */
    private val _hasFrames = MutableStateFlow(false)
    val hasFrames: StateFlow<Boolean> = _hasFrames.asStateFlow()

    private val _sessionError = MutableStateFlow<String?>(null)
    val sessionError: StateFlow<String?> = _sessionError.asStateFlow()

    /** True once ARCore has accepted our marker database. */
    private var databaseApplied = false
    private val fps = ArMath.FpsCounter()
    private var lastDebugMs = 0L
    private var vibrationJob: Job? = null

    /** FIND mode only: in PICK mode the AI and the route are not needed. */
    var pickMode: Boolean = false

    init {
        viewModelScope.launch { spot.collect { analyzer.savedPlate = it?.plate } }
        viewModelScope.launch {
            settings.aiDetectionEnabled.collect { enabled ->
                analyzer.enabled = enabled && !pickMode
                if (enabled && !pickMode) analyzer.start()
            }
        }
    }

    // ---------- AR session ----------

    fun configureSession(session: Session, config: Config) {
        val db = markerRepository.buildDatabase(session)
        if (db != null) {
            config.augmentedImageDatabase = db
            databaseApplied = true
        }
        config.focusMode = Config.FocusMode.AUTO // sharp markers at short distance
        ArPerformance.applyLightweightConfig(config)
    }

    fun onFrame(session: Session, frame: Frame) {
        fps.tick()
        if (!_hasFrames.value) _hasFrames.value = true
        // Markers were still loading when the session started: apply the database now.
        if (!databaseApplied) applyDatabaseLater(session)

        val layout = (markers.value as? MarkerRepository.LoadState.Ready)?.layout ?: return
        val carPillar = if (pickMode) null else spot.value?.pillarId
        navigator.update(frame, layout, carPillar)
        if (!pickMode) analyzer.onFrame(frame)

        val now = System.currentTimeMillis()
        if (now - lastDebugMs > 500) {
            lastDebugMs = now
            _debug.value = ArDebugInfo(
                renderFps = fps.fps,
                trackingState = frame.camera.trackingState.name,
                earthState = if (databaseApplied) "markers OK" else "markers…",
            )
        }
    }

    private fun applyDatabaseLater(session: Session) {
        val db = markerRepository.buildDatabase(session) ?: return
        try {
            val config = session.config
            config.augmentedImageDatabase = db
            session.configure(config)
            databaseApplied = true
        } catch (e: Exception) {
            Log.e("IndoorViewModel", "Cannot apply marker database", e)
            _sessionError.value = e.message
            databaseApplied = true // don't retry every frame
        }
    }

    fun onTrackingFailure(reason: TrackingFailureReason?) {
        _trackingFailure.value = reason?.takeIf { it != TrackingFailureReason.NONE }
    }

    fun onSessionFailed(e: Exception) {
        _sessionError.value = e.message ?: e.javaClass.simpleName
    }

    /** "Scan another pillar". */
    fun resetPillar() = navigator.reset()

    // ---------- Vibration while visible ----------

    fun onResume() {
        onPause()
        if (pickMode) return
        vibrationJob = viewModelScope.launch {
            vibrator.runProximityLoop(
                distance = { nav.value.route?.takeIf { it.sameLevel }?.distanceM },
                arrived = { isAtCarPillar() },
                enabled = { settings.vibrationEnabled.value },
            )
        }
    }

    fun onPause() {
        vibrationJob?.cancel()
        vibrationJob = null
    }

    fun isAtCarPillar(): Boolean = nav.value.route?.let { it.sameLevel && it.distanceM < 3.0 } == true

    override fun onCleared() {
        onPause()
        analyzer.close()
        navigator.release()
    }
}
