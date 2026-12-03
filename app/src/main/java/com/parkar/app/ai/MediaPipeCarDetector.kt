package com.parkar.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector

/**
 * On-device object detection with MediaPipe Tasks Vision and EfficientDet-Lite0
 * (trained on COCO, 80 classes; we keep only vehicles).
 *
 * The model file is app/src/main/assets/models/efficientdet_lite0.tflite (int8, ~4.6 MB).
 * Creating the detector can fail (missing file, unsupported device): the constructor then throws
 * and the caller disables the AI feature with a message instead of crashing.
 */
class MediaPipeCarDetector(context: Context) : CarDetector {

    private val detector: ObjectDetector = ObjectDetector.createFromOptions(
        context,
        ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL_PATH).build())
            .setRunningMode(RunningMode.IMAGE)
            .setMaxResults(MAX_RESULTS)
            .setScoreThreshold(MIN_SCORE)
            .setCategoryAllowlist(VEHICLE_CLASSES)
            .build(),
    )

    override fun detect(bitmap: Bitmap): DetectionResult {
        val start = SystemClock.elapsedRealtime()
        val result = detector.detect(BitmapImageBuilder(bitmap).build())
        val elapsed = SystemClock.elapsedRealtime() - start
        val vehicles = result.detections().mapNotNull { detection ->
            val best = detection.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
            DetectedVehicle(detection.boundingBox(), best.categoryName(), best.score())
        }
        return DetectionResult(vehicles, elapsed)
    }

    override fun close() = detector.close()

    companion object {
        const val MODEL_PATH = "models/efficientdet_lite0.tflite"
        private const val MAX_RESULTS = 6
        /** 0.5 let through too many random objects labelled "car": 0.6 keeps real cars only. */
        private const val MIN_SCORE = 0.6f
        /** COCO class names we care about: cars (and vans/pickups, which COCO calls "truck"). */
        private val VEHICLE_CLASSES = listOf("car", "truck")
    }
}
