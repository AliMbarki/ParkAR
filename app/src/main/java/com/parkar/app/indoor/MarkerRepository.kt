package com.parkar.app.indoor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Session
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads the parking layout (assets/parkings/demo-mall.json) and the pillar marker images
 * (assets/markers, one PNG per pillar) once, in the background, when the app starts.
 * The ARCore AugmentedImageDatabase is then built from these bitmaps when an AR session starts.
 */
@Singleton
class MarkerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    sealed interface LoadState {
        data object Loading : LoadState
        data class Ready(val layout: ParkingLayout, val markers: Map<String, Bitmap>) : LoadState
        data class Failed(val error: String) : LoadState
    }

    private val _state = MutableStateFlow<LoadState>(LoadState.Loading)
    val state: StateFlow<LoadState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Called from Application.onCreate (runs in the background). */
    fun preload() {
        if (_state.value !is LoadState.Loading) return
        scope.launch {
            _state.value = try {
                val json = context.assets.open(LAYOUT_FILE).bufferedReader().use { it.readText() }
                val layout = ParkingLayout.fromJson(json)
                val markers = layout.pillars.associate { pillar ->
                    val bitmap = context.assets.open("markers/${pillar.markerName}.png").use { BitmapFactory.decodeStream(it) }
                        ?: error("Cannot decode marker ${pillar.markerName}")
                    pillar.markerName to bitmap
                }
                LoadState.Ready(layout, markers)
            } catch (e: Exception) {
                Log.e(TAG, "Marker loading failed", e)
                LoadState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /**
     * Builds the ARCore Augmented Images database. Each image is registered with its real printed
     * width, which lets ARCore estimate its pose immediately and more accurately.
     * Returns null if the markers are not loaded yet.
     */
    fun buildDatabase(session: Session): AugmentedImageDatabase? {
        val ready = _state.value as? LoadState.Ready ?: return null
        val db = AugmentedImageDatabase(session)
        ready.markers.forEach { (name, bitmap) ->
            try {
                db.addImage(name, bitmap, ready.layout.markerWidthM)
            } catch (e: Exception) {
                // ImageInsufficientQualityException: the image has too few feature points.
                Log.w(TAG, "Marker $name rejected by ARCore", e)
            }
        }
        return db
    }

    private companion object {
        const val TAG = "MarkerRepository"
        const val LAYOUT_FILE = "parkings/demo-mall.json"
    }
}
