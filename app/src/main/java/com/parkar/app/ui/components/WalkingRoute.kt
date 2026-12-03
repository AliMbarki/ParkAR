package com.parkar.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Optional feature (Settings > Walking route): opens the walking route to the car on
 * OpenStreetMap (free, open data, no API key). Useful when you are far from the car,
 * e.g. after visiting a city on foot; AR guidance takes over for the last metres.
 *
 * The link opens openstreetmap.org (or an app that handles OSM links) with the "foot"
 * routing engine. Starting point = current position when known, else the user picks it.
 *
 * @return false when no browser or map app can open the link.
 */
fun Context.openWalkingRoute(fromLat: Double?, fromLng: Double?, toLat: Double, toLng: Double): Boolean {
    // Locale.US: always "33.589" with a dot, never "33,589" (French locale).
    val from = if (fromLat != null && fromLng != null) "%.6f,%.6f".format(Locale.US, fromLat, fromLng) else ""
    val to = "%.6f,%.6f".format(Locale.US, toLat, toLng)
    val uri = Uri.parse("https://www.openstreetmap.org/directions")
        .buildUpon()
        .appendQueryParameter("engine", "fossgis_osrm_foot")
        .appendQueryParameter("route", "$from;$to")
        .build()
    return try {
        startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
