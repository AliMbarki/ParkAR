package com.parkar.app.settings

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** User preferences stored in SharedPreferences (built into Android, no extra library). */
@Singleton
class AppSettings @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("parkar_settings", Context.MODE_PRIVATE)

    private val _vibrationEnabled = MutableStateFlow(prefs.getBoolean(KEY_VIBRATION, true))
    val vibrationEnabled: StateFlow<Boolean> = _vibrationEnabled.asStateFlow()

    /** Run the AI car detector + plate OCR on the AR camera feed. */
    private val _aiDetectionEnabled = MutableStateFlow(prefs.getBoolean(KEY_AI, true))
    val aiDetectionEnabled: StateFlow<Boolean> = _aiDetectionEnabled.asStateFlow()

    /** Show FPS, inference time and tracking state over the AR view (useful for the presentation). */
    private val _showDebug = MutableStateFlow(prefs.getBoolean(KEY_DEBUG, false))
    val showDebug: StateFlow<Boolean> = _showDebug.asStateFlow()

    /** Optional: "Walking route (OpenStreetMap)" buttons. Off by default. */
    private val _walkingRouteEnabled = MutableStateFlow(prefs.getBoolean(KEY_WALKING_ROUTE, false))
    val walkingRouteEnabled: StateFlow<Boolean> = _walkingRouteEnabled.asStateFlow()

    fun setWalkingRouteEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WALKING_ROUTE, enabled).apply()
        _walkingRouteEnabled.value = enabled
    }

    /** AR arrows follow the streets (OpenStreetMap walking route) instead of a straight line. */
    private val _streetRoutingEnabled = MutableStateFlow(prefs.getBoolean(KEY_STREET_ROUTING, true))
    val streetRoutingEnabled: StateFlow<Boolean> = _streetRoutingEnabled.asStateFlow()

    fun setStreetRoutingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STREET_ROUTING, enabled).apply()
        _streetRoutingEnabled.value = enabled
    }

    fun setVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION, enabled).apply()
        _vibrationEnabled.value = enabled
    }

    fun setAiDetectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI, enabled).apply()
        _aiDetectionEnabled.value = enabled
    }

    fun setShowDebug(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEBUG, enabled).apply()
        _showDebug.value = enabled
    }

    private companion object {
        const val KEY_VIBRATION = "vibration_enabled"
        const val KEY_AI = "ai_detection_enabled"
        const val KEY_DEBUG = "show_debug"
        const val KEY_WALKING_ROUTE = "walking_route_enabled"
        const val KEY_STREET_ROUTING = "street_routing_enabled"
    }
}
