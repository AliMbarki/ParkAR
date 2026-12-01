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
    private val nv21: ByteArray,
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

    /** Upright bitmap for the detector (cars must not be sideways). */
    fun toUprightBitmap(): Bitmap? {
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
                val nv21 = yuv420ToNv21(image)
                val img = floatArrayOf(0f, 0f, w.toFloat(), 0f, 0f, h.toFloat())
                val view = FloatArray(6)
                frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, img, Coordinates2d.VIEW, view)
                CameraFrame(nv21, w, h, PointF(view[0], view[1]), PointF(view[2], view[3]), PointF(view[4], view[5]))
            }
        } catch (_: Exception) {
            null
        }

        /** Packs the 3 YUV_420_888 planes into one NV21 array (Y plane, then interleaved V/U). */
        private fun yuv420ToNv21(image: Image): ByteArray {
            val w = image.width
            val h = image.height
            val out = ByteArray(w * h * 3 / 2)
            val y = image.planes[0]
            val u = image.planes[1]
            val v = image.planes[2]
            // Y
            val yBuf = y.buffer
            var pos = 0
            for (row in 0 until h) {
                yBuf.position(row * y.rowStride)
                yBuf.get(out, pos, w)
                pos += w
            }
            // VU interleaved, subsampled 2x2
            val uBuf = u.buffer
            val vBuf = v.buffer
            for (row in 0 until h / 2) {
                for (col in 0 until w / 2) {
                    val uIndex = row * u.rowStride + col * u.pixelStride
                    val vIndex = row * v.rowStride + col * v.pixelStride
                    out[pos++] = vBuf.get(min(vIndex, vBuf.limit() - 1))
                    out[pos++] = uBuf.get(min(uIndex, uBuf.limit() - 1))
                }
            }
            return out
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
