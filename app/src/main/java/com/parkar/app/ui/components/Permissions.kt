package com.parkar.app.ui.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun Context.hasLocationPermission(): Boolean =
    hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
        hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

/** Opens this app's page in Android settings (used when a permission was permanently denied). */
fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { startActivity(intent) } catch (_: ActivityNotFoundException) { }
}

/** Opens the system location switch (used when GPS is off). */
fun Context.openLocationSettings() {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { startActivity(intent) } catch (_: ActivityNotFoundException) { openAppSettings() }
}

/** State of the location permission as seen by a screen. */
class LocationPermissionState(
    val granted: Boolean,
    /** True once the user answered the system dialog at least once (so we can show "denied" UI). */
    val askedOnce: Boolean,
    val request: () -> Unit,
)

/**
 * Location permission flow:
 * 1. asks automatically the first time the screen is shown,
 * 2. re-checks on every resume (the user may have changed it in Settings),
 * 3. exposes [LocationPermissionState.request] for a "try again" button.
 */
@Composable
fun rememberLocationPermission(): LocationPermissionState {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasLocationPermission()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.hasLocationPermission()
        askedOnce = true
    }
    val request = {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    LifecycleResumeEffect(Unit) {
        granted = context.hasLocationPermission()
        if (!granted && !askedOnce) request()
        onPauseOrDispose { }
    }
    return LocationPermissionState(granted, askedOnce, request)
}
