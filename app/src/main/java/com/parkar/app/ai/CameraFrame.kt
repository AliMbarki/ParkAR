package com.parkar.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.YuvImage
import android.media.Image
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A copy of one ARCore camera image, taken on the render thread (fast byte copy) so the slow
 * work (YUV -> Bitmap, AI) can run on a background thread without holding ARCore's image.
 *
 * It also remembers how image pixels map to screen (view) pixels for that frame, so detection
 * boxes can be drawn exactly over the cars (superimposition).
 */
class CameraFrame private constructor(
    private val planes: List<PlaneCopy>,
    val width: Int,
    val height: Int,
    /** View position of image pixels (0,0), (width,0) and (0,height). */
    private val origin: PointF,
    private val xAxisEnd: PointF,
    private val yAxisEnd: PointF,
) {
    /** Rotation (clockwise) that makes the image upright on the portrait screen. */
    val uprightRotation: Int = run {
        val dx = xAxisEnd.x - origin.x
        val dy = xAxisEnd.y - origin.y
        // The image X axis runs along the screen... -> which way must we turn the image?
        when {
            abs(dx) >= abs(dy) && dx >= 0 -> 0
            abs(dx) >= abs(dy) -> 180
            dy >= 0 -> 90
            else -> 270
        }
    }

    /** Upright bitmap for the detector (cars must not be sideways). Call from a background thread. */
    fun toUprightBitmap(): Bitmap? {
        val nv21 = toNv21()
        val out = ByteArrayOutputStream()
        if (!YuvImage(nv21, ImageFormat.NV21, width, height, null).compressToJpeg(Rect(0, 0, width, height), 85, out)) {
            return null
        }
        val bytes = out.toByteArray()
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (uprightRotation == 0) return raw
        val matrix = Matrix().apply { postRotate(uprightRotation.toFloat()) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    /** Packs the 3 YUV_420_888 plane copies into one NV21 array (Y plane, then interleaved V/U). */
    private fun toNv21(): ByteArray {
        val out = ByteArray(width * height * 3 / 2)
        val (y, u, v) = planes
        var pos = 0
        for (row in 0 until height) {
            System.arraycopy(y.bytes, row * y.rowStride, out, pos, min(width, y.bytes.size - row * y.rowStride))
            pos += width
        }
        for (row in 0 until height / 2) {
            for (col in 0 until width / 2) {
                out[pos++] = v.bytes[min(row * v.rowStride + col * v.pixelStride, v.bytes.size - 1)]
                out[pos++] = u.bytes[min(row * u.rowStride + col * u.pixelStride, u.bytes.size - 1)]
            }
        }
        return out
    }

    /** Raw bytes of one image plane, copied so ARCore's image can be released right away. */
    private class PlaneCopy(val bytes: ByteArray, val rowStride: Int, val pixelStride: Int) {
        companion object {
            fun of(plane: Image.Plane): PlaneCopy {
                val buffer = plane.buffer
                buffer.rewind()
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                return PlaneCopy(bytes, plane.rowStride, plane.pixelStride)
            }
        }
    }

    /** Converts a box from upright-bitmap pixels to screen (view) pixels. */
    fun uprightBoxToView(box: RectF): RectF {
        val corners = listOf(
            PointF(box.left, box.top), PointF(box.right, box.top),
            PointF(box.left, box.bottom), PointF(box.right, box.bottom),
        ).map { imageToView(uprightToImage(it)) }
        return RectF(
            corners.minOf { it.x }, corners.minOf { it.y },
            corners.maxOf { it.x }, corners.maxOf { it.y },
        )
    }

    /** Undo the upright rotation: upright-bitmap pixel -> original camera image pixel. */
    private fun uprightToImage(p: PointF): PointF = when (uprightRotation) {
        90 -> PointF(p.y, height - p.x)
        180 -> PointF(width - p.x, height - p.y)
        270 -> PointF(width - p.y, p.x)
        else -> p
    }

    /** Affine map from camera image pixels to view pixels (built from 3 reference points). */
    private fun imageToView(p: PointF): PointF {
        val u = p.x / width
        val v = p.y / height
        return PointF(
            origin.x + (xAxisEnd.x - origin.x) * u + (yAxisEnd.x - origin.x) * v,
            origin.y + (xAxisEnd.y - origin.y) * u + (yAxisEnd.y - origin.y) * v,
        )
    }

    companion object {
        /**
         * Copies the current camera image. Must be called on the AR (render) thread.
         * Returns null when no image is available yet (NotYetAvailableException) or on any error.
         */
        fun capture(frame: Frame): CameraFrame? = try {
            frame.acquireCameraImage().use { image ->
                val w = image.width
                val h = image.height
                // Only a fast bulk copy here (render thread); the pixel shuffling happens later in the background.
                val planes = image.planes.map { PlaneCopy.of(it) }
                val img = floatArrayOf(0f, 0f, w.toFloat(), 0f, 0f, h.toFloat())
                val view = FloatArray(6)
                frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, img, Coordinates2d.VIEW, view)
                CameraFrame(planes, w, h, PointF(view[0], view[1]), PointF(view[2], view[3]), PointF(view[4], view[5]))
            }
        } catch (_: Exception) {
            null
        }

        /** Intersection over union of two boxes (0 = disjoint, 1 = identical). */
        fun iou(a: RectF, b: RectF): Float {
            val ix = max(0f, min(a.right, b.right) - max(a.left, b.left))
            val iy = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
            val inter = ix * iy
            val union = a.width() * a.height() + b.width() * b.height() - inter
            return if (union <= 0f) 0f else inter / union
        }
    }
}
