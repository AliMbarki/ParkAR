package com.parkar.app.ui.save

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parkar.app.R
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.location.LocationTracker
import com.parkar.app.photo.PhotoStorage
import com.parkar.app.reminder.ParkingReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Last GPS position received while the Save screen is open. */
data class GpsFix(val latitude: Double, val longitude: Double, val accuracyM: Float)

data class SaveSpotUiState(
    val hasPermission: Boolean = false,
    val preciseLocation: Boolean = true,
    val locationEnabled: Boolean = true,
    val locationError: Boolean = false,
    val fix: GpsFix? = null,
    val photoPath: String? = null,
    val plate: String = "",
    val level: String = "",
    val note: String = "",
    val paidUntil: Long? = null,
    val saving: Boolean = false,
    /** Becomes true once saved: the screen then navigates back to Home. */
    val saved: Boolean = false,
    @StringRes val errorMessage: Int? = null,
) {
    val canSave: Boolean get() = fix != null && !saving
}

@HiltViewModel
class SaveSpotViewModel @Inject constructor(
    private val repository: ParkingRepository,
    private val locationTracker: LocationTracker,
    private val photoStorage: PhotoStorage,
    private val reminderScheduler: ParkingReminderScheduler,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(SaveSpotUiState())
    val state: StateFlow<SaveSpotUiState> = _state.asStateFlow()

    private var locationJob: Job? = null

    /** Called by the screen on every resume: refresh permission / GPS state and (re)start updates. */
    fun onResume(hasPermission: Boolean) {
        val enabled = locationTracker.isLocationEnabled()
        _state.update {
            it.copy(
                hasPermission = hasPermission,
                preciseLocation = locationTracker.hasPreciseLocation(),
                locationEnabled = enabled,
                locationError = false,
            )
        }
        locationJob?.cancel()
        if (hasPermission && enabled) {
            locationJob = viewModelScope.launch {
                locationTracker.locationUpdates()
                    .catch { _state.update { it.copy(locationError = true) } }
                    .collect { loc ->
                        _state.update { it.copy(fix = GpsFix(loc.latitude, loc.longitude, loc.accuracy)) }
                    }
            }
        }
    }

    /** Stop GPS when the screen is not visible (battery). */
    fun onPause() {
        locationJob?.cancel()
        locationJob = null
    }

    // ---------- Photo (system camera app writes into a file we own) ----------

    fun createPhotoUri(): Uri {
        val file = photoStorage.newPhotoFile()
        // Saved in SavedStateHandle because the camera app may cause our process to be killed.
        savedStateHandle[KEY_PENDING_PHOTO] = file.absolutePath
        return photoStorage.uriFor(file)
    }

    fun onPhotoResult(success: Boolean) {
        val pending = savedStateHandle.get<String>(KEY_PENDING_PHOTO) ?: return
        savedStateHandle.remove<String>(KEY_PENDING_PHOTO)
        if (success && File(pending).length() > 0) {
            photoStorage.delete(_state.value.photoPath) // replace previous photo
            _state.update { it.copy(photoPath = pending) }
        } else {
            photoStorage.delete(pending)
        }
    }

    // ---------- Form fields ----------

    fun onPlateChange(value: String) = _state.update { it.copy(plate = value.take(20)) }
    fun onLevelChange(value: String) = _state.update { it.copy(level = value.take(10)) }
    fun onNoteChange(value: String) = _state.update { it.copy(note = value.take(200)) }
    fun setPaidUntil(epochMs: Long?) = _state.update { it.copy(paidUntil = epochMs) }
    fun consumeError() = _state.update { it.copy(errorMessage = null) }

    // ---------- Save ----------

    fun save() {
        val current = _state.value
        val fix = current.fix ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                repository.saveAsActive(
                    ParkingSpot(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        horizontalAccuracy = fix.accuracyM,
                        savedAt = System.currentTimeMillis(),
                        photoPath = current.photoPath,
                        note = current.note.trim().ifEmpty { null },
                        plate = current.plate.trim().uppercase().ifEmpty { null },
                        level = current.level.trim().ifEmpty { null },
                        paidUntil = current.paidUntil,
                    ),
                )
                if (current.paidUntil != null) reminderScheduler.schedule(current.paidUntil)
                else reminderScheduler.cancel()
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorMessage = R.string.error_save_failed) }
            }
        }
    }

    override fun onCleared() {
        // User left without saving: don't keep an orphan photo.
        if (!_state.value.saved) photoStorage.delete(_state.value.photoPath)
    }

    private companion object {
        const val KEY_PENDING_PHOTO = "pending_photo"
    }
}
