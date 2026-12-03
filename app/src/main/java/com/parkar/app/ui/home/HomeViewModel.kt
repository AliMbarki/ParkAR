package com.parkar.app.ui.home

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parkar.app.data.ParkingRepository
import com.parkar.app.data.ParkingSpot
import com.parkar.app.location.LocationTracker
import com.parkar.app.reminder.ParkingReminderScheduler
import com.parkar.app.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object NoSpot : HomeUiState
    data class Active(val spot: ParkingSpot) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ParkingRepository,
    private val reminderScheduler: ParkingReminderScheduler,
    private val locationTracker: LocationTracker,
    settings: AppSettings,
) : ViewModel() {

    val state: StateFlow<HomeUiState> = repository.activeSpot
        .map { spot -> if (spot == null) HomeUiState.NoSpot else HomeUiState.Active(spot) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    /** Optional "Walking route (OpenStreetMap)" button, enabled in Settings. */
    val walkingRouteEnabled: StateFlow<Boolean> = settings.walkingRouteEnabled

    /** Starting point of the walking route (null: the user picks it on the map). */
    suspend fun currentLocation(): Location? = locationTracker.lastKnownLocation()

    /** The spot stays in history; we just make it inactive and cancel its reminder. */
    fun clearSpot() {
        viewModelScope.launch {
            repository.clearActive()
            reminderScheduler.cancel()
        }
    }
}
