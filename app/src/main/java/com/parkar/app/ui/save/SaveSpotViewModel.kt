package com.parkar.app.ui.save

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parkar.app.R
import com.parkar.app.ai.PlateReader
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.indoor.MarkerRepository
import com.parkar.app.location.LocationTracker
import com.parkar.app.photo.PhotoStorage
import com.parkar.app.reminder.ParkingReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    /** Indoor mode: pillar scanned with the camera (marker name), its parking and level. */
    val pillarId: String? = null,
    val parkingId: String? = null,
    val scanningPlate: Boolean = false,
    val saving: Boolean = false,
    /** Becomes true once saved: the screen then navigates back to Home. */
    val saved: Boolean = false,
    @StringRes val errorMessage: Int? = null,
    /** Plate text read by OCR, shown in a snackbar. */
    val plateScanResult: String? = null,
) {
    /** GPS is required outdoors; underground a scanned pillar is enough (no GPS there). */
    val canSave: Boolean get() = (fix != null || pillarId != null) && !saving
}

@HiltViewModel
class SaveSpotViewModel @Inject constructor(
    private val repository: ParkingRepository,
    private val locationTracker: LocationTracker,
    private val photoStorage: PhotoStorage,
    private val reminderScheduler: ParkingReminderScheduler,
    private val markerRepository: MarkerRepository,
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

    // ---------- Plate scan (photo of the plate -> ML Kit OCR) ----------

    private var plateReader: PlateReader? = null

    fun createPlatePhotoUri(): Uri {
        val file = photoStorage.newPhotoFile()
        savedStateHandle[KEY_PENDING_PLATE] = file.absolutePath
        return photoStorage.uriFor(file)
    }

    fun onPlatePhotoResult(success: Boolean) {
        val path = savedStateHandle.get<String>(KEY_PENDING_PLATE) ?: return
        savedStateHandle.remove<String>(KEY_PENDING_PLATE)
        if (!success) {
            photoStorage.delete(path)
            return
        }
        _state.update { it.copy(scanningPlate = true) }
        viewModelScope.launch {
            val plate = try {
                val bitmap = withContext(Dispatchers.Default) { PhotoStorage.decode(path, maxSize = 1600) }
                val reader = plateReader ?: PlateReader().also { plateReader = it }
                bitmap?.let { reader.readPlate(it) }
            } catch (e: Exception) {
                null
            } finally {
                photoStorage.delete(path) // the plate photo is only needed for OCR
            }
            _state.update {
                if (plate != null) it.copy(scanningPlate = false, plate = plate.take(20), plateScanResult = plate)
                else it.copy(scanningPlate = false, errorMessage = R.string.plate_scan_failed)
            }
        }
    }

    fun consumePlateScanResult() = _state.update { it.copy(plateScanResult = null) }

    // ---------- Indoor: pillar scanned on the Indoor screen ----------

    fun onPillarPicked(markerName: String) {
        val ready = markerRepository.state.value as? MarkerRepository.LoadState.Ready
        val pillar = ready?.layout?.pillar(markerName)
        _state.update {
            it.copy(
                pillarId = markerName,
                parkingId = ready?.layout?.parkingId,
                level = pillar?.level?.toString() ?: it.level,
            )
        }
    }

    fun clearPillar() = _state.update { it.copy(pillarId = null, parkingId = null) }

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
        if (!current.canSave) return
        val fix = current.fix
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                repository.saveAsActive(
                    ParkingSpot(
                        // Underground without GPS: 0/0 and accuracy -1 mean "no GPS position".
                        latitude = fix?.latitude ?: 0.0,
                        longitude = fix?.longitude ?: 0.0,
                        horizontalAccuracy = fix?.accuracyM ?: -1f,
                        savedAt = System.currentTimeMillis(),
                        photoPath = current.photoPath,
                        note = current.note.trim().ifEmpty { null },
                        plate = current.plate.trim().uppercase().ifEmpty { null },
                        level = current.level.trim().ifEmpty { null },
                        paidUntil = current.paidUntil,
                        pillarId = current.pillarId,
                        parkingId = current.parkingId,
                        isIndoor = current.pillarId != null,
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
        plateReader?.close()
    }

    private companion object {
        const val KEY_PENDING_PHOTO = "pending_photo"
        const val KEY_PENDING_PLATE = "pending_plate_photo"
    }
}
