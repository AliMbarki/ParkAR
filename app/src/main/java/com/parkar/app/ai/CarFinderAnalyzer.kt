package com.parkar.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import com.google.ar.core.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

/** A box to draw over the camera view (screen pixels). */
data class VehicleOverlay(
    val viewBox: RectF,
    val label: String,
    val score: Float,
    val isUserCar: Boolean,
)

data class AiState(
    val status: Status = Status.OFF,
    val overlays: List<VehicleOverlay> = emptyList(),
    val userCarFound: Boolean = false,
    val inferenceMs: Long = 0,
    val ocrMs: Long = 0,
    val detectionFps: Float = 0f,
    val lastOcrText: String = "",
) {
    enum class Status { OFF, LOADING, RUNNING, MODEL_ERROR }
}

/**
 * The full AI pipeline, kept off the AR render thread:
 *
 *  AR frame ──(5 fps)──> copy YUV image ──background──> upright Bitmap
 *     ──> MediaPipe EfficientDet-Lite0: car / truck / motorcycle boxes (score > 0.5)
 *     ──> crop the lower part of each car ──> ML Kit OCR ──> digits match the saved plate?
 *     ──> boxes mapped to screen pixels (grey = other car, green = your car)
 */
class CarFinderAnalyzer(
    private val context: Context,
    /** Called once when the user's car is recognised (success vibration). */
    private val onUserCarFound: () -> Unit,
) {
    private val _state = MutableStateFlow(AiState())
    val state: StateFlow<AiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val busy = AtomicBoolean(false)
    private var lastFrameMs = 0L
    private var lastOcrMs = 0L

    private var detector: CarDetector? = null
    private var plateReader: PlateReader? = null

    /** Last box recognised as the user's car (upright-bitmap coords) and when. */
    private var matchedBox: RectF? = null
    private var matchedAtMs = 0L
    private var announced = false
    /** Boxes of the previous analysed frame, for the 2-frame confirmation. */
    private var previousBoxes: List<RectF> = emptyList()

    @Volatile var savedPlate: String? = null
    @Volatile var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) _state.value = AiState(status = AiState.Status.OFF)
        }

    /** Loads the model in the background. Failure = AI disabled with a message, never a crash. */
    fun start() {
        if (detector != null || _state.value.status == AiState.Status.LOADING) return
        _state.value = AiState(status = AiState.Status.LOADING)
        scope.launch {
            try {
                detector = MediaPipeCarDetector(context)
                plateReader = PlateReader()
                _state.value = AiState(status = AiState.Status.RUNNING)
            } catch (e: Throwable) {
                Log.e(TAG, "Cannot load the detection model", e)
                _state.value = AiState(status = AiState.Status.MODEL_ERROR)
            }
        }
    }

    /** Called on every AR frame (render thread). Cheap unless it's time to analyse a frame. */
    fun onFrame(frame: Frame) {
        if (!enabled) return
        val det = detector ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastFrameMs < FRAME_INTERVAL_MS || !busy.compareAndSet(false, true)) return
        val cameraFrame = CameraFrame.capture(frame)
        if (cameraFrame == null) {
            busy.set(false)
            return
        }
        val interval = now - lastFrameMs
        lastFrameMs = now
        scope.launch {
            try {
                analyse(cameraFrame, det, if (interval in 1..5_000) 1000f / interval else 0f)
            } catch (e: Throwable) {
                Log.w(TAG, "Frame analysis failed", e)
            } finally {
                busy.set(false)
            }
        }
    }

    private suspend fun analyse(cameraFrame: CameraFrame, det: CarDetector, fps: Float) {
        val bitmap = cameraFrame.toUprightBitmap() ?: return
        val raw = det.detect(bitmap)
        val now = SystemClock.elapsedRealtime()

        // Filter out false positives:
        // 1. tiny boxes (far away or noise) can't be checked anyway;
        // 2. a box is shown only if a box was ALSO found at the same place in the previous frame.
        //    Real cars stay put; random objects briefly mistaken for a car don't.
        val minArea = bitmap.width * bitmap.height * MIN_BOX_AREA_FRACTION
        val bigEnough = raw.vehicles.filter { it.box.width() * it.box.height() >= minArea }
        val confirmed = bigEnough.filter { v -> previousBoxes.any { CameraFrame.iou(it, v.box) > 0.3f } }
        previousBoxes = bigEnough.map { it.box }
        val result = DetectionResult(confirmed, raw.inferenceTimeMs)

        // Keep following the box already recognised as the user's car (no need to re-OCR every frame).
        val previous = matchedBox?.takeIf { now - matchedAtMs < MATCH_MEMORY_MS }
        var userCarBox: RectF? = previous?.let { prev ->
            result.vehicles.map { it.box }.maxByOrNull { CameraFrame.iou(it, prev) }?.takeIf { CameraFrame.iou(it, prev) > 0.3f }
        }

        // OCR the biggest cars (rate-limited: OCR is slower than detection).
        var ocrMs = _state.value.ocrMs
        var ocrText = _state.value.lastOcrText
        val plate = savedPlate
        val reader = plateReader
        if (userCarBox == null && plate != null && reader != null && now - lastOcrMs > OCR_INTERVAL_MS) {
            lastOcrMs = now
            val candidates = result.vehicles.sortedByDescending { it.box.width() * it.box.height() }.take(2)
            for (vehicle in candidates) {
                val crop = cropPlateArea(bitmap, vehicle.box) ?: continue
                val t0 = SystemClock.elapsedRealtime()
                val text = runCatching { reader.readText(crop) }.getOrDefault("")
                ocrMs = SystemClock.elapsedRealtime() - t0
                if (text.isNotBlank()) ocrText = text.replace('\n', ' ')
                if (PlateMatcher.matches(plate, text)) {
                    userCarBox = vehicle.box
                    break
                }
            }
        }
        if (userCarBox != null) {
            matchedBox = userCarBox
            matchedAtMs = now
            if (!announced) {
                announced = true
                onUserCarFound()
            }
        }

        val overlays = result.vehicles.map { v ->
            VehicleOverlay(cameraFrame.uprightBoxToView(v.box), v.label, v.score, isUserCar = v.box == userCarBox)
        }
        if (enabled) {
            _state.value = AiState(
                status = AiState.Status.RUNNING,
                overlays = overlays,
                userCarFound = userCarBox != null,
                inferenceMs = result.inferenceTimeMs,
                ocrMs = ocrMs,
                detectionFps = fps,
                lastOcrText = ocrText,
            )
        }
    }

    /** Plates sit in the lower part of a car: crop the bottom 55 %, a bit wider than the box. */
    private fun cropPlateArea(bitmap: Bitmap, box: RectF): Bitmap? {
        val left = max(0f, box.left).toInt()
        val right = min(bitmap.width.toFloat(), box.right).toInt()
        val top = max(0f, box.top + box.height() * 0.45f).toInt()
        val bottom = min(bitmap.height.toFloat(), box.bottom).toInt()
        if (right - left < 24 || bottom - top < 12) return null
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }

    fun close() {
        scope.cancel()
        runCatching { detector?.close() }
        runCatching { plateReader?.close() }
        detector = null
        plateReader = null
    }

    private companion object {
        const val TAG = "CarFinderAnalyzer"
        const val FRAME_INTERVAL_MS = 200L // ~5 analysed frames per second
        const val OCR_INTERVAL_MS = 600L
        const val MATCH_MEMORY_MS = 3_000L
        /** A box must cover at least 2 % of the image (a car further than ~25 m is too small to matter). */
        const val MIN_BOX_AREA_FRACTION = 0.02f
    }
}
