package com.parkar.app.indoor

import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * One pillar with its printed marker.
 * @param x meters to the right on the parking plan
 * @param y meters "up" on the parking plan
 * @param facingDeg direction the printed marker faces on the plan (clockwise from plan "up").
 *        For a marker lying flat on a table: the direction its BOTTOM edge points to.
 */
data class Pillar(
    val markerName: String,
    val x: Double,
    val y: Double,
    val level: Int,
    val facingDeg: Double,
)

/** Plan of one parking (loaded from assets/parkings/<id>.json). */
data class ParkingLayout(
    val parkingId: String,
    val name: String,
    /** Angle between plan "up" and true north (lets us give a compass direction). */
    val northOffsetDeg: Double,
    val markerWidthM: Float,
    val pillars: List<Pillar>,
) {
    fun pillar(markerName: String): Pillar? = pillars.firstOrNull { it.markerName == markerName }

    companion object {
        fun fromJson(json: String): ParkingLayout {
            val o = JSONObject(json)
            val arr = o.getJSONArray("pillars")
            val pillars = (0 until arr.length()).map { i ->
                val p = arr.getJSONObject(i)
                Pillar(
                    markerName = p.getString("markerName"),
                    x = p.getDouble("x"),
                    y = p.getDouble("y"),
                    level = p.getInt("level"),
                    facingDeg = p.optDouble("facingDeg", 180.0),
                )
            }
            return ParkingLayout(
                parkingId = o.getString("parkingId"),
                name = o.optString("name", o.getString("parkingId")),
                northOffsetDeg = o.optDouble("northOffsetDeg", 0.0),
                markerWidthM = o.optDouble("markerWidthM", 0.2).toFloat(),
                pillars = pillars,
            )
        }
    }
}

/** Route from the pillar the user is looking at to the car's pillar, in plan coordinates. */
data class IndoorRoute(
    val from: Pillar,
    val to: Pillar,
    val distanceM: Double,
    /** Direction to walk on the plan, clockwise from plan "up". */
    val planBearingDeg: Double,
    val sameLevel: Boolean,
) {
    companion object {
        fun between(from: Pillar, to: Pillar): IndoorRoute {
            val dx = to.x - from.x
            val dy = to.y - from.y
            val bearing = (Math.toDegrees(atan2(dx, dy)) + 360.0) % 360.0
            return IndoorRoute(from, to, sqrt(dx * dx + dy * dy), bearing, from.level == to.level)
        }
    }
}
