package com.parkar.app.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure geometry helpers (no Android dependency, easy to explain and to unit test).
 * Angles are in degrees, 0 = north, clockwise.
 */
object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Great-circle distance between two GPS points (haversine formula), in meters. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Initial bearing (direction to walk) from point 1 to point 2, in [0, 360). */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    /** Wraps any angle into [0, 360). */
    fun normalize(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0
    fun normalize(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    /** Signed smallest rotation from [from] to [to], in (-180, 180]. Rotates the arrow the short way. */
    fun shortestDelta(from: Float, to: Float): Float {
        val d = normalize(to - from)
        return if (d > 180f) d - 360f else d
    }

    /** Low-pass filter for angles (handles the 359° -> 0° wrap). alpha in (0,1]: higher = less smoothing. */
    fun smoothAngle(previous: Float?, new: Float, alpha: Float): Float =
        if (previous == null) new else normalize(previous + alpha * shortestDelta(previous, new))

    /** Index 0..7 into N, NE, E, SE, S, SW, W, NW. */
    fun cardinalIndex(bearing: Double): Int = (((normalize(bearing) + 22.5) / 45.0).toInt()) % 8
}
