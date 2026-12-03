package com.parkar.app.routing

import android.util.Log
import com.parkar.app.location.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sqrt

data class GeoPoint(val lat: Double, val lng: Double)

/** A walking path along streets and footpaths, as a polyline of GPS points. */
class WalkingRoute(val points: List<GeoPoint>) {
    /** Distance from the start of the route to each point, in meters. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { acc ->
        for (i in 1 until points.size) {
            acc[i] = acc[i - 1] + GeoMath.distanceMeters(points[i - 1].lat, points[i - 1].lng, points[i].lat, points[i].lng)
        }
    }
    val lengthM: Double get() = cumulative.lastOrNull() ?: 0.0
}

/**
 * Free walking routes from OpenStreetMap (OSRM "foot" server run by FOSSGIS, the one used by
 * openstreetmap.org). No API key. The phone's position and the car's are sent to that server.
 */
object OsmRouting {
    private const val TAG = "OsmRouting"

    /** Returns null when offline or when the server fails: the app then points in a straight line. */
    suspend fun walkingRoute(from: GeoPoint, to: GeoPoint): WalkingRoute? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://routing.openstreetmap.de/routed-foot/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            from.lng, from.lat, to.lng, to.lat, // OSRM wants longitude first
        )
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "ParkAR-student-project")
            }
            if (connection.responseCode != 200) return@withContext null
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optString("code") != "Ok") return@withContext null
            val coords = json.getJSONArray("routes").getJSONObject(0)
                .getJSONObject("geometry").getJSONArray("coordinates")
            val points = (0 until coords.length()).map { i ->
                val c = coords.getJSONArray(i)
                GeoPoint(lat = c.getDouble(1), lng = c.getDouble(0))
            }
            if (points.size < 2) null else WalkingRoute(points)
        } catch (e: Exception) {
            Log.w(TAG, "Route request failed: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * Follows a [WalkingRoute]: finds where the user is on the path and returns a "steering point"
 * a few meters further along it. The AR arrows point at that point instead of straight at the
 * car, so they turn at street corners instead of going through buildings.
 */
class RouteFollower(val route: WalkingRoute) {

    data class Steer(
        /** Point to walk toward now (on the route, [LOOKAHEAD_M] ahead). */
        val target: GeoPoint,
        /** Walking distance left along the route. */
        val remainingM: Double,
        /** How far the user is from the route (large = took another street: ask a new route). */
        val offRouteM: Double,
    )

    fun steer(position: GeoPoint): Steer {
        // Local flat projection around the user (meters): accurate enough over a few km.
        val mPerDegLat = 110_540.0
        val mPerDegLng = 111_320.0 * cos(Math.toRadians(position.lat))
        fun x(p: GeoPoint) = (p.lng - position.lng) * mPerDegLng
        fun y(p: GeoPoint) = (p.lat - position.lat) * mPerDegLat

        // Closest point of the polyline to the user (user = origin of the projection).
        var bestDist = Double.MAX_VALUE
        var bestAlong = 0.0
        val pts = route.points
        for (i in 0 until pts.size - 1) {
            val ax = x(pts[i]); val ay = y(pts[i])
            val bx = x(pts[i + 1]); val by = y(pts[i + 1])
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else ((-ax) * dx + (-ay) * dy).div(len2).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val d = sqrt(px * px + py * py)
            if (d < bestDist) {
                bestDist = d
                bestAlong = route.cumulative[i] + t * (route.cumulative[i + 1] - route.cumulative[i])
            }
        }
        val targetAlong = (bestAlong + LOOKAHEAD_M).coerceAtMost(route.lengthM)
        return Steer(pointAt(targetAlong), (route.lengthM - bestAlong).coerceAtLeast(0.0), bestDist)
    }

    /** GPS point at a given distance along the route. */
    private fun pointAt(along: Double): GeoPoint {
        val c = route.cumulative
        val pts = route.points
        for (i in 0 until pts.size - 1) {
            if (along <= c[i + 1]) {
                val seg = c[i + 1] - c[i]
                val t = if (seg == 0.0) 0.0 else (along - c[i]) / seg
                return GeoPoint(
                    pts[i].lat + t * (pts[i + 1].lat - pts[i].lat),
                    pts[i].lng + t * (pts[i + 1].lng - pts[i].lng),
                )
            }
        }
        return pts.last()
    }

    companion object {
        /** Look this far ahead on the route: far enough to be stable, close enough to turn at corners. */
        const val LOOKAHEAD_M = 20.0
    }
}
