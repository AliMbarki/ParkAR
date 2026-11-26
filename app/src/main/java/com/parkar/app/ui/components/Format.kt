package com.parkar.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.parkar.app.R
import com.parkar.app.location.GeoMath
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "34 m" or "1,2 km" (decimal separator follows the phone language). */
@Composable
fun formatDistance(meters: Double): String =
    if (meters < 1000) stringResource(R.string.distance_m, meters.toInt())
    else stringResource(R.string.distance_km, meters / 1000.0)

/** Local short time, e.g. "14:32" in French, "2:32 PM" in English. */
fun formatTime(epochMs: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

/** "25 min" or "1 h 05 min". */
@Composable
fun formatDuration(totalMinutes: Long): String {
    val m = totalMinutes.coerceAtLeast(0)
    return if (m < 60) stringResource(R.string.duration_min, m)
    else stringResource(R.string.duration_h_min, m / 60, m % 60)
}

/** "nord-est" etc. for a bearing in degrees. */
@Composable
fun cardinalName(bearing: Double): String {
    val ids = intArrayOf(
        R.string.dir_n, R.string.dir_ne, R.string.dir_e, R.string.dir_se,
        R.string.dir_s, R.string.dir_sw, R.string.dir_w, R.string.dir_nw,
    )
    return stringResource(ids[GeoMath.cardinalIndex(bearing)])
}
