package com.parkar.app.ai

import android.graphics.Bitmap
import android.graphics.RectF

/** One vehicle found in an image. [box] is in the pixel coordinates of the analysed bitmap. */
data class DetectedVehicle(
    val box: RectF,
    val label: String,
    val score: Float,
)

data class DetectionResult(
    val vehicles: List<DetectedVehicle>,
    val inferenceTimeMs: Long,
)

/**
 * The AI model behind "find my car among the others". Kept as an interface so the report can
 * explain the pipeline independently of the library, and so the model can be swapped
 * (e.g. EfficientDet-Lite2, a custom YOLO) without touching the AR code.
 */
interface CarDetector : AutoCloseable {
    /** Runs object detection on an upright bitmap. Blocking: call from a background thread. */
    fun detect(bitmap: Bitmap): DetectionResult
}
