package com.parkar.app.ar

import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on the ground + the direction (yaw) an arrow placed there must point to. */
data class GroundArrow(val x: Float, val y: Float, val z: Float, val yawDeg: Float)

/** A 3D position in the ARCore world (meters). */
data class WorldPoint(val x: Float, val y: Float, val z: Float)

/**
 * Small AR geometry toolbox.
 *
 * ARCore world: Y is up, the camera looks along -Z. We describe horizontal directions with a
 * **yaw in degrees, measured clockwise from -Z when seen from above** — the same convention as a
 * compass (0 = forward, 90 = right). That makes "compass bearing -> AR direction" a simple subtraction.
 */
object ArMath {

    /** Yaw (clockwise from -Z) of a horizontal vector (dx, dz). */
    fun yawOf(dx: Float, dz: Float): Float =
        normalize(Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat())

    /** Unit horizontal vector (x, z) for a yaw. Inverse of [yawOf]. */
    fun directionOf(yawDeg: Float): Pair<Float, Float> {
        val r = Math.toRadians(yawDeg.toDouble())
        return sin(r).toFloat() to -cos(r).toFloat()
    }

    /** Where the camera looks, as a yaw. */
    fun cameraYaw(cameraPose: Pose): Float {
        val z = cameraPose.zAxis // camera looks along -Z
        return yawOf(-z[0], -z[2])
    }

    /**
     * SceneView rotation for a model that points to -Z (our arrow.glb) so it points to [yawDeg].
     * SceneView angles are counter-clockwise around +Y, our yaw is clockwise -> minus sign.
     */
    fun modelRotationY(yawDeg: Float): Float = -yawDeg

    fun normalize(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    fun horizontalDistance(a: WorldPoint, b: WorldPoint): Float {
        val dx = b.x - a.x
        val dz = b.z - a.z
        return sqrt(dx * dx + dz * dz)
    }

    /**
     * Height of the ground: the lowest tracked horizontal (upward) plane below the camera.
     * Returns null when ARCore has not found the ground yet.
     */
    fun groundHeight(session: Session, cameraY: Float): Float? =
        session.getAllTrackables(Plane::class.java)
            .asSequence()
            .filter {
                it.trackingState == TrackingState.TRACKING &&
                    it.subsumedBy == null &&
                    it.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                    it.centerPose.ty() < cameraY - 0.3f
            }
            .minOfOrNull { it.centerPose.ty() }

    /**
     * Arrows on the ground in front of the user, every [spacing] meters, all pointing to [yawDeg].
     * We never draw an arrow beyond the car itself.
     */
    fun groundArrows(
        cameraPose: Pose,
        groundY: Float,
        yawDeg: Float,
        distanceToTarget: Float,
        count: Int = 3,
        spacing: Float = 1.5f,
    ): List<GroundArrow> {
        val (dx, dz) = directionOf(yawDeg)
        return (1..count).mapNotNull { i ->
            val d = 0.8f + spacing * (i - 1)
            if (d > distanceToTarget - 0.5f) return@mapNotNull null
            GroundArrow(cameraPose.tx() + dx * d, groundY + 0.02f, cameraPose.tz() + dz * d, yawDeg)
        }
    }

    /** Frames per second over a sliding one-second window (debug overlay). */
    class FpsCounter {
        private var windowStart = 0L
        private var frames = 0
        var fps = 0f
            private set

        fun tick(nowNs: Long = System.nanoTime()) {
            if (windowStart == 0L) windowStart = nowNs
            frames++
            val elapsed = nowNs - windowStart
            if (elapsed >= 1_000_000_000L) {
                fps = frames * 1e9f / elapsed
                frames = 0
                windowStart = nowNs
            }
        }
    }

    /** Readable name of the camera tracking state for the debug overlay. */
    fun trackingLabel(frame: Frame): String = frame.camera.trackingState.name
}
